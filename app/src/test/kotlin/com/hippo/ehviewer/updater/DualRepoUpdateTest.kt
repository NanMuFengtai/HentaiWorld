package com.hippo.ehviewer.updater

import com.hippo.ehviewer.update.GITHUB_RATE_LIMIT_MESSAGE
import com.hippo.ehviewer.update.Updater
import com.hippo.ehviewer.update.isRateLimitFailure
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import tachiyomi.data.release.GitHubAssets
import tachiyomi.data.release.GithubRelease
import tachiyomi.data.release.requirePublicApk

/**
 * 过渡期双源更新：HentaiWorld（新，优先）与 ehviewer-pro-apk（旧）同时检查，
 * 选版本更高者、同版本优先新仓；单仓失败回退另一仓，两仓都失败才报错。
 */
class DualRepoUpdateTest {
    private val newRepo = Updater.DEFAULT_REPO
    private val legacyRepo = Updater.LEGACY_REPO

    private fun release(tag: String, repo: String, buildTime: Long = 1_800_000_000L) = Updater.Release(
        buildTime = buildTime,
        tag = tag,
        title = "$repo@$tag",
        notes = "",
        apkUrl = "https://github.com/$repo/releases/download/$tag/app.apk",
        apkSize = 1024,
        sha256 = null,
    )

    private fun outcome(repo: String, tag: String) = Updater.RepoOutcome(repo, release(tag, repo))

    private fun failed(repo: String, error: Throwable = IOException("GitHub 500")) = Updater.RepoOutcome(repo, failure = error)

    @Test
    fun sameVersionPrefersHentaiWorldRegardlessOfOrder() {
        val picked = Updater.selectRelease(
            listOf(outcome(legacyRepo, "v1.0.233"), outcome(newRepo, "v1.0.233")),
        )
        assertEquals("$newRepo@v1.0.233", picked?.title)

        val reversed = Updater.selectRelease(
            listOf(outcome(newRepo, "v1.0.233"), outcome(legacyRepo, "v1.0.233")),
        )
        assertEquals("$newRepo@v1.0.233", reversed?.title)
    }

    @Test
    fun higherVersionFromNewRepoWins() {
        val picked = Updater.selectRelease(
            listOf(outcome(legacyRepo, "v1.0.233"), outcome(newRepo, "v1.0.234")),
        )
        assertEquals("$newRepo@v1.0.234", picked?.title)
    }

    @Test
    fun higherVersionFromLegacyRepoWins() {
        val picked = Updater.selectRelease(
            listOf(outcome(newRepo, "v1.0.233"), outcome(legacyRepo, "v1.0.234")),
        )
        assertEquals("$legacyRepo@v1.0.234", picked?.title)
    }

    @Test
    fun unparsableTagsFallBackToBuildTime() {
        val legacy = Updater.RepoOutcome(legacyRepo, release("build-1800000100", legacyRepo, buildTime = 1_800_000_100L))
        val new = Updater.RepoOutcome(newRepo, release("build-1800000200", newRepo, buildTime = 1_800_000_200L))
        assertEquals("$newRepo@build-1800000200", Updater.selectRelease(listOf(legacy, new))?.title)
    }

    @Test
    fun missingReleaseOr404FallsBackToOtherRepo() {
        val picked = Updater.selectRelease(
            listOf(Updater.RepoOutcome(newRepo, release = null), outcome(legacyRepo, "v1.0.232")),
        )
        assertEquals("$legacyRepo@v1.0.232", picked?.title)

        val pickedOtherDirection = Updater.selectRelease(
            listOf(Updater.RepoOutcome(legacyRepo, release = null), outcome(newRepo, "v1.0.232")),
        )
        assertEquals("$newRepo@v1.0.232", pickedOtherDirection?.title)
    }

    @Test
    fun singleRepoFailureUsesTheOtherRepo() {
        val picked = Updater.selectRelease(
            listOf(failed(newRepo), outcome(legacyRepo, "v1.0.232")),
        )
        assertEquals("$legacyRepo@v1.0.232", picked?.title)

        val pickedOtherDirection = Updater.selectRelease(
            listOf(failed(legacyRepo), outcome(newRepo, "v1.0.232")),
        )
        assertEquals("$newRepo@v1.0.232", pickedOtherDirection?.title)
    }

    @Test
    fun bothReposFailingThrows() {
        assertThrows(IOException::class.java) {
            Updater.selectRelease(listOf(failed(newRepo), failed(legacyRepo)))
        }
    }

    @Test
    fun noNewerReleaseDoesNotPromptUpdate() {
        val picked = Updater.selectRelease(
            listOf(outcome(legacyRepo, "v1.0.232"), outcome(newRepo, "v1.0.232")),
        )
        assertEquals("$newRepo@v1.0.232", picked?.title)
        assertFalse(Updater.isNewer(picked!!, "1.0.232", 1_800_000_000L))
    }

    @Test
    fun settingsDefaultNewOrLegacyValueChecksBothReposButCustomChecksOnlyItself() {
        assertEquals(listOf(newRepo, legacyRepo), Updater.reposForSetting(newRepo))
        assertEquals(listOf(newRepo, legacyRepo), Updater.reposForSetting(legacyRepo))
        assertEquals(listOf(newRepo, legacyRepo), Updater.reposForSetting("  https://github.com/$legacyRepo/  "))
        assertEquals(listOf("someone/custom"), Updater.reposForSetting("someone/custom"))
    }

    private fun tagAsset(repo: String, tag: String): GitHubAssets {
        val name = "HentaiWorld-${tag.removePrefix("v")}-10233.apk"
        return GitHubAssets("https://github.com/$repo/releases/download/$tag/$name", name)
    }

    private fun stable(repo: String, tag: String, draft: Boolean = false, prerelease: Boolean = false) = GithubRelease(
        version = tag,
        info = "notes",
        releaseLink = "https://github.com/$repo/releases/tag/$tag",
        assets = listOf(tagAsset(repo, tag)),
        draft = draft,
        prerelease = prerelease,
    )

    private fun stableOutcome(repo: String, tag: String): StableRepoOutcome {
        val item = stable(repo, tag)
        return StableRepoOutcome(repo, item, item.getDownloadLink(repo) { true })
    }

    @Test
    fun stableChannelSameVersionPrefersHentaiWorld() {
        val picked = selectStableUpdate(
            "1.0.232",
            listOf(stableOutcome(legacyRepo, "v1.0.233"), stableOutcome(newRepo, "v1.0.233")),
        )
        assertEquals(newRepo, picked?.repo)
        assertEquals("v1.0.233", picked?.release?.version)
    }

    @Test
    fun stableChannelPicksHigherVersionInEitherDirection() {
        val newer = selectStableUpdate(
            "1.0.232",
            listOf(stableOutcome(legacyRepo, "v1.0.233"), stableOutcome(newRepo, "v1.0.234")),
        )
        assertEquals(newRepo, newer?.repo)

        val legacyHigher = selectStableUpdate(
            "1.0.232",
            listOf(stableOutcome(newRepo, "v1.0.233"), stableOutcome(legacyRepo, "v1.0.234")),
        )
        assertEquals(legacyRepo, legacyHigher?.repo)
    }

    @Test
    fun stableChannelFallsBackWhenOneRepoFailsOrHasNoRelease() {
        val newFailed = selectStableUpdate(
            "1.0.232",
            listOf(
                StableRepoOutcome(newRepo, failure = IOException("GitHub 500")),
                stableOutcome(legacyRepo, "v1.0.233"),
            ),
        )
        assertEquals(legacyRepo, newFailed?.repo)

        val legacyEmpty = selectStableUpdate(
            "1.0.232",
            listOf(
                stableOutcome(newRepo, "v1.0.233"),
                StableRepoOutcome(legacyRepo),
            ),
        )
        assertEquals(newRepo, legacyEmpty?.repo)
    }

    @Test
    fun stableChannelThrowsOnlyWhenBothReposFail() {
        assertThrows(IOException::class.java) {
            selectStableUpdate(
                "1.0.232",
                listOf(
                    StableRepoOutcome(newRepo, failure = IOException("new")),
                    StableRepoOutcome(legacyRepo, failure = IOException("legacy")),
                ),
            )
        }
    }

    @Test
    fun stableChannelNoNewerVersionReturnsNull() {
        assertNull(
            selectStableUpdate(
                "1.0.233",
                listOf(stableOutcome(newRepo, "v1.0.233"), stableOutcome(legacyRepo, "v1.0.232")),
            ),
        )
    }

    @Test
    fun stableChannelNewRepoFailureIsNotMaskedByLegacyNoUpdate() {
        val firstError = IOException("Client request invalid: 403 Forbidden")
        val error = assertThrows(IOException::class.java) {
            selectStableUpdate(
                "1.0.232",
                listOf(
                    StableRepoOutcome(newRepo, failure = firstError),
                    stableOutcome(legacyRepo, "v1.0.232"),
                ),
            )
        }
        assertSame(firstError, error)

        // 回退仓确实给出更新时照常返回
        val updated = selectStableUpdate(
            "1.0.232",
            listOf(
                StableRepoOutcome(newRepo, failure = IOException("new down")),
                stableOutcome(legacyRepo, "v1.0.233"),
            ),
        )
        assertEquals(legacyRepo, updated?.repo)

        // 第一个仓正常应答且无更新，才是真正的成功无更新
        assertNull(
            selectStableUpdate(
                "1.0.232",
                listOf(stableOutcome(newRepo, "v1.0.232"), stableOutcome(legacyRepo, "v1.0.232")),
            ),
        )
    }

    @Test
    fun sequentialStableFallbackNoUpdateIsNotMasked() {
        val firstError = IOException("Client request invalid: 403 Forbidden")
        val error = assertThrows(IOException::class.java) {
            Updater.selectLatestFromOutcomes(
                listOf(
                    Updater.RepoOutcome(newRepo, failure = firstError),
                    Updater.RepoOutcome(legacyRepo, release = null),
                ),
            )
        }
        assertSame(firstError, error)

        // 第一个仓正常 404/无发布即无更新成功；旧仓失败不把它改写成失败
        assertNull(
            Updater.selectLatestFromOutcomes(
                listOf(
                    Updater.RepoOutcome(newRepo, release = null),
                    Updater.RepoOutcome(legacyRepo, failure = IOException("old down")),
                ),
            ),
        )
        // 新仓失败、旧仓给出发布照常回退
        val fallback = Updater.selectLatestFromOutcomes(
            listOf(
                Updater.RepoOutcome(newRepo, failure = IOException("new down")),
                outcome(legacyRepo, "v1.0.232"),
            ),
        )
        assertEquals("$legacyRepo@v1.0.232", fallback?.title)
        // 两仓都失败时限流优先
        val limited = assertThrows(IOException::class.java) {
            Updater.selectLatestFromOutcomes(
                listOf(
                    Updater.RepoOutcome(newRepo, failure = IOException("connection reset")),
                    Updater.RepoOutcome(legacyRepo, failure = IOException(GITHUB_RATE_LIMIT_MESSAGE)),
                ),
            )
        }
        assertTrue(isRateLimitFailure(limited))
    }

    @Test
    fun stablePickSkipsDraftAndPrereleaseAndPicksHighestVersion() {
        val releases = listOf(
            stable(newRepo, "v1.0.230"),
            stable(newRepo, "v1.0.234", draft = true),
            stable(newRepo, "v1.0.233", prerelease = true),
            stable(newRepo, "v1.0.231"),
        )
        assertEquals("v1.0.231", pickStableRelease(releases)?.version)
    }

    @Test
    fun downloadUrlAcceptsBothTransitionReposAndRejectsEverythingElse() {
        val validNew = "https://github.com/$newRepo/releases/download/v1.0.233/HentaiWorld-1.0.233-10233.apk"
        val validLegacy = "https://github.com/$legacyRepo/releases/download/v1.0.233/HentaiWorld-1.0.233-10233.apk"
        requirePublicApk(validNew, Updater.TRANSITION_REPOS)
        requirePublicApk(validLegacy, Updater.TRANSITION_REPOS)

        val rejected = listOf(
            validNew.replace(newRepo, "someone/other"),
            validNew.replace("https:", "http:"),
            validNew.replace("github.com", "github.com.evil.test"),
            validNew.replace("github.com/", "github.com@evil.test/"),
            validNew.replace("/releases/download/", "/actions/artifacts/"),
            "$validNew?token=secret",
            "$validNew#fragment",
        )
        for (url in rejected) {
            assertThrows(IllegalArgumentException::class.java) {
                requirePublicApk(url, Updater.TRANSITION_REPOS)
            }
        }
        // 单仓严格校验不放宽：旧仓链接不能冒充新仓。
        assertThrows(IllegalArgumentException::class.java) {
            requirePublicApk(validLegacy, newRepo)
        }
        // 从各自仓库的 Release 取出的链接都在白名单内。
        val newLink = stable(newRepo, "v1.0.233").getDownloadLink(newRepo) { true }
        val legacyLink = stable(legacyRepo, "v1.0.233").getDownloadLink(legacyRepo) { true }
        requirePublicApk(newLink, Updater.TRANSITION_REPOS)
        requirePublicApk(legacyLink, Updater.TRANSITION_REPOS)
        // 第三仓库明确拒绝。
        assertThrows(IllegalArgumentException::class.java) {
            requirePublicApk(newLink.replace(newRepo, "third/repo"), Updater.TRANSITION_REPOS)
        }
    }
}
