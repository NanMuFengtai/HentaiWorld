package com.hippo.ehviewer.updater

import com.hippo.ehviewer.BuildConfig
import com.hippo.ehviewer.EhApplication.Companion.ktorClient
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.client.executeSafely
import com.hippo.ehviewer.client.parseAs
import com.hippo.ehviewer.error.HttpRateLimitException
import com.hippo.ehviewer.spider.timeoutBySpeed
import com.hippo.ehviewer.update.GITHUB_RATE_LIMIT_MESSAGE
import com.hippo.ehviewer.update.Updater
import com.hippo.ehviewer.update.gitHubRateLimitException
import com.hippo.ehviewer.update.isRateLimitFailure
import com.hippo.ehviewer.util.AppConfig
import com.hippo.ehviewer.util.bodyAsUtf8Text
import com.hippo.ehviewer.util.copyTo
import com.hippo.ehviewer.util.ensureSuccess
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.accept
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpStatement
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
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
        val now = Clock.System.now().epochSeconds
        val last = Settings.lastUpdateTime
        val interval = Settings.updateIntervalDays.value
        if (!shouldCheckForUpdate(now, last, Settings.lastUpdateAttemptTime, interval, forceCheck)) {
            return null
        }
        // 先记尝试时间（失败也留痕，30 分钟内不再自动重试）；lastUpdateTime 只在成功后写。
        Settings.lastUpdateAttemptTime = now
        val result = try {
            if (Settings.useCIUpdateChannel.value) {
                val runs = ghStatement("$API_URL/actions/workflows/ci.yml/runs?branch=main&event=push&status=success&per_page=100").executeGitHubParseAs<GithubWorkflowRuns>()
                findSnapshotUpdate(BuildConfig.COMMIT_SHA, BuildConfig.REPO_NAME, runs.runs, AppConfig::matchVariant, { id ->
                    ghStatement("$API_URL/actions/runs/$id/artifacts?per_page=100").executeGitHubParseAs<GithubArtifacts>()
                }) { from, to ->
                    ghStatement("$API_URL/compare/$from...$to").executeGitHubParseAs<GithubCommitComparison>()
                }
            } else {
                checkStableRelease()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            throw translateRateLimit(t)
        }
        Settings.lastUpdateTime = now
        return result
    }

    /**
     * 稳定通道：新仓优先，新仓正常拿到发布就短路；失败/404/无发布才回退旧仓。
     * 新仓有发布但版本不比当前新时也算「正常拿到发布」，不再查旧仓。
     */
    private suspend fun checkStableRelease(): Release? = coroutineScope {
        val curVersion = BuildConfig.RAW_VERSION_NAME
        val outcomes = mutableListOf<StableRepoOutcome>()
        for (repo in Updater.TRANSITION_REPOS) {
            val outcome = try {
                val releases = ghStatement(releasesUrl(repo)).executeGitHubParseAs<List<GithubRelease>>()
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
            outcomes += outcome
            if (outcome.failure == null && outcome.release != null) break
        }
        val picked = selectStableUpdate(curVersion, outcomes) ?: return@coroutineScope null
        val release = picked.release ?: return@coroutineScope null
        val link = picked.downloadLink ?: return@coroutineScope null
        Release(
            release.version.removePrefix("v"),
            release.info.orEmpty(),
            link,
        )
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

internal const val UPDATE_FAILURE_BACKOFF_SECONDS = 30L * 60

/**
 * 自动检查是否该跑（纯函数，便于单测）：
 * - 手动 forceCheck 永远放行（失败后也能马上手动重试）；
 * - intervalDays <= 0 关闭自动检查；
 * - 距上次成功超过周期才查；上次尝试失败（attempt > success）后 30 分钟内不自动重试，
 *   避免网络坏/限流时每次启动都打接口。
 */
internal fun shouldCheckForUpdate(
    nowSeconds: Long,
    lastSuccessSeconds: Long,
    lastAttemptSeconds: Long,
    intervalDays: Int,
    forceCheck: Boolean = false,
): Boolean {
    if (forceCheck) return true
    if (intervalDays <= 0) return false
    val due = nowSeconds > lastSuccessSeconds + intervalDays.toLong() * 24 * 60 * 60
    if (!due) return false
    val failedRecently = lastAttemptSeconds > lastSuccessSeconds &&
        nowSeconds - lastAttemptSeconds in 0 until UPDATE_FAILURE_BACKOFF_SECONDS
    return !failedRecently
}

private fun translateRateLimit(t: Throwable): Throwable = when {
    t is HttpRateLimitException -> t
    isRateLimitFailure(t) -> HttpRateLimitException(
        retryAfterSeconds = null,
        message = GITHUB_RATE_LIMIT_MESSAGE,
    ).apply { initCause(t) }
    else -> t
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
 * 第一个仓失败后回退仓也没给出更新时不返回 null（成功），而是抛前面的失败；
 * 多仓失败时若有 403 限流错误，优先抛出限流文案，避免被另一个网络错误盖掉。
 */
internal fun selectStableUpdate(
    currentVersion: String,
    outcomes: List<StableRepoOutcome>,
    preferredRepo: String = Updater.DEFAULT_REPO,
): StableRepoOutcome? {
    if (outcomes.isNotEmpty() && outcomes.all { it.failure != null }) {
        throw outcomes.firstOrNull { isRateLimitFailure(it.failure!!) }?.failure ?: outcomes.first().failure!!
    }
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
    // 第一个仓（新仓）失败时，回退仓也没给出更新不能当成功：把前面的失败抛回去，
    // 否则 UI 会显示「已是最新」、还记成功时间跳过后续自动重试。
    if (best == null) {
        val first = outcomes.firstOrNull()
        if (first?.failure != null) {
            throw outcomes.mapNotNull { it.failure }.firstOrNull(::isRateLimitFailure) ?: first.failure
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

/**
 * GitHub 更新检查的响应解析：403/429 在 `ensureSuccess` 之前读取限流头，
 * 把可解析的等待秒数带进 [HttpRateLimitException]；其它状态保持原行为。
 */
private suspend inline fun <reified T> HttpStatement.executeGitHubParseAs(): T = executeSafely { response ->
    gitHubRateLimitException(
        status = response.status.value,
        retryAfter = response.headers["Retry-After"],
        rateLimitReset = response.headers["X-RateLimit-Reset"],
        nowEpochSeconds = Clock.System.now().epochSeconds,
    )?.let { throw it }
    response.status.ensureSuccess()
    response.bodyAsUtf8Text().parseAs<T>()
}

data class Release(
    val version: String,
    val changelog: String,
    val downloadLink: String,
    val delivery: UpdateDelivery = UpdateDelivery.IN_APP,
)

enum class UpdateDelivery { IN_APP, BROWSER }
