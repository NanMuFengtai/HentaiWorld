package com.hippo.ehviewer.updater

import com.hippo.ehviewer.BuildConfig
import com.hippo.ehviewer.EhApplication.Companion.ktorClient
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.client.executeAndParseAs
import com.hippo.ehviewer.spider.timeoutBySpeed
import com.hippo.ehviewer.update.Updater
import com.hippo.ehviewer.util.AppConfig
import com.hippo.ehviewer.util.copyTo
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.accept
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okio.Path
import tachiyomi.data.release.GithubArtifacts
import tachiyomi.data.release.GithubCommitComparison
import tachiyomi.data.release.GithubRelease
import tachiyomi.data.release.GithubWorkflowRuns
import tachiyomi.data.release.requirePublicApk

private const val API_URL = "https://api.github.com/repos/${BuildConfig.REPO_NAME}"

private fun releasesUrl(repo: String) = "https://api.github.com/repos/$repo/releases?per_page=30"

object AppUpdater {
    suspend fun checkForUpdate(forceCheck: Boolean = false): Release? {
        val now = Clock.System.now()
        val last = Instant.fromEpochSeconds(Settings.lastUpdateTime)
        val interval = Settings.updateIntervalDays.value
        if (forceCheck || interval != 0 && now > last + interval.days) {
            Settings.lastUpdateTime = now.epochSeconds
            if (Settings.useCIUpdateChannel.value) {
                val runs = ghStatement("$API_URL/actions/workflows/ci.yml/runs?branch=main&event=push&status=success&per_page=100").executeAndParseAs<GithubWorkflowRuns>()
                return findSnapshotUpdate(BuildConfig.COMMIT_SHA, BuildConfig.REPO_NAME, runs.runs, AppConfig::matchVariant, { id ->
                    ghStatement("$API_URL/actions/runs/$id/artifacts?per_page=100").executeAndParseAs<GithubArtifacts>()
                }) { from, to ->
                    ghStatement("$API_URL/compare/$from...$to").executeAndParseAs<GithubCommitComparison>()
                }
            } else {
                return coroutineScope {
                    val curVersion = BuildConfig.RAW_VERSION_NAME
                    val outcomes = Updater.TRANSITION_REPOS.map { repo ->
                        async {
                            try {
                                val releases = ghStatement(releasesUrl(repo)).executeAndParseAs<List<GithubRelease>>()
                                val picked = pickStableRelease(releases)
                                if (picked == null) {
                                    StableRepoOutcome(repo)
                                } else {
                                    StableRepoOutcome(repo, picked, picked.getDownloadLink(repo))
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (t: Throwable) {
                                StableRepoOutcome(repo, failure = t)
                            }
                        }
                    }.awaitAll()
                    val picked = selectStableUpdate(curVersion, outcomes) ?: return@coroutineScope null
                    val release = picked.release ?: return@coroutineScope null
                    val link = picked.downloadLink ?: return@coroutineScope null
                    Release(
                        release.version.removePrefix("v"),
                        release.info.orEmpty(),
                        link,
                    )
                }
            }
        }
        return null
    }

    suspend fun downloadUpdate(url: String, path: Path) {
        requirePublicApk(url, Updater.TRANSITION_REPOS)
        timeoutBySpeed(
            url,
            {
                ghStatement(url) {
                    accept(ContentType.Application.OctetStream)
                    it()
                }
            },
            { _, _, _ -> },
            { response ->
                response.bodyAsChannel().copyTo(path)
            },
        )
    }
}

private val stableVersionPattern = Regex("""(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)""")

internal fun isNewerStableRelease(currentVersion: String, latestVersion: String): Boolean {
    fun parts(value: String): List<Long>? {
        if (!stableVersionPattern.matches(value)) return null
        return value.split('.').map { it.toLongOrNull() ?: return null }
    }
    val current = parts(currentVersion.removeSuffix("-SNAPSHOT")) ?: return false
    val latest = parts(latestVersion) ?: return false
    for (index in 0..2) {
        if (latest[index] != current[index]) return latest[index] > current[index]
    }
    return currentVersion.endsWith("-SNAPSHOT")
}

private fun stableVersionOf(release: GithubRelease): String? = release.version.removePrefix("v").takeIf { stableVersionPattern.matches(it) }

private fun compareStableVersions(a: String, b: String): Int {
    val va = a.split('.').map { it.toLong() }
    val vb = b.split('.').map { it.toLong() }
    for (i in 0..2) if (va[i] != vb[i]) return va[i].compareTo(vb[i])
    return 0
}

/** 一个仓库的稳定通道结果：该仓最新正式版；下载链接在拉取阶段就按该仓校验好。 */
internal data class StableRepoOutcome(
    val repo: String,
    val release: GithubRelease? = null,
    val downloadLink: String? = null,
    val failure: Throwable? = null,
)

/** 单仓候选：跳过草稿/预发布，只认 `vX.Y.Z` 或 `X.Y.Z`，取版本号最高者。 */
internal fun pickStableRelease(releases: List<GithubRelease>): GithubRelease? {
    var best: GithubRelease? = null
    var bestVersion: String? = null
    for (release in releases) {
        if (release.draft || release.prerelease) continue
        val version = stableVersionOf(release) ?: continue
        if (best == null || compareStableVersions(version, bestVersion!!) > 0) {
            best = release
            bestVersion = version
        }
    }
    return best
}

/**
 * 双源稳定通道的纯选择：只考虑比当前版本新的候选；版本高者胜，同版本优先
 * [preferredRepo]（HentaiWorld）；单仓失败/无发布跳过，全部仓库失败才抛错。
 */
internal fun selectStableUpdate(
    currentVersion: String,
    outcomes: List<StableRepoOutcome>,
    preferredRepo: String = Updater.DEFAULT_REPO,
): StableRepoOutcome? {
    if (outcomes.isNotEmpty() && outcomes.all { it.failure != null }) throw outcomes.first().failure!!
    var best: StableRepoOutcome? = null
    var bestVersion: String? = null
    for (outcome in outcomes) {
        val release = outcome.release ?: continue
        if (outcome.downloadLink == null) continue
        val version = stableVersionOf(release) ?: continue
        if (!isNewerStableRelease(currentVersion, version)) continue
        val current = bestVersion
        val cmp = if (current == null) 1 else compareStableVersions(version, current)
        if (cmp > 0 || (cmp == 0 && outcome.repo == preferredRepo && best?.repo != preferredRepo)) {
            best = outcome
            bestVersion = version
        }
    }
    return best
}

private suspend inline fun ghStatement(
    url: String,
    builder: HttpRequestBuilder.() -> Unit = {},
) = ktorClient.prepareGet(url) {
    apply(builder)
}

data class Release(
    val version: String,
    val changelog: String,
    val downloadLink: String,
    val delivery: UpdateDelivery = UpdateDelivery.IN_APP,
)

enum class UpdateDelivery { IN_APP, BROWSER }
