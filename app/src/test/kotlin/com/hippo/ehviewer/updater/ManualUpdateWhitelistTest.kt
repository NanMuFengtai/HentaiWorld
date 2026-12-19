package com.hippo.ehviewer.updater

import com.hippo.ehviewer.update.Updater
import org.junit.Assert.assertThrows
import org.junit.Test

/** 手动检查更新下载前的白名单：与当前更新源设置保持同一仓库集合。 */
class ManualUpdateWhitelistTest {
    private val newRepo = Updater.DEFAULT_REPO
    private val legacyRepo = Updater.LEGACY_REPO

    private fun apkUrl(repo: String, tag: String = "v1.0.342"): String {
        val version = tag.removePrefix("v")
        return "https://github.com/$repo/releases/download/$tag/HentaiWorld-$version-10342.apk"
    }

    @Test
    fun defaultNewAndLegacySettingsAllowBothOfficialRepos() {
        for (setting in listOf(
            newRepo,
            legacyRepo,
            "  https://github.com/$newRepo/  ",
            "  https://github.com/$legacyRepo/  ",
        )) {
            for (repo in listOf(newRepo, legacyRepo)) {
                Updater.requireManualUpdateUrl(apkUrl(repo), setting)
            }
        }
    }

    @Test
    fun customSourceAllowsOnlyItsOwnRepo() {
        val url = apkUrl("someone/custom")
        Updater.requireManualUpdateUrl(url, "someone/custom")
        Updater.requireManualUpdateUrl(url, "  https://github.com/someone/custom/  ")
        assertThrows(IllegalArgumentException::class.java) {
            Updater.requireManualUpdateUrl(apkUrl(newRepo), "someone/custom")
        }
        assertThrows(IllegalArgumentException::class.java) {
            Updater.requireManualUpdateUrl(url, newRepo)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Updater.requireManualUpdateUrl(apkUrl(legacyRepo), "someone/custom")
        }
    }

    @Test
    fun rejectsWrongHostSchemeQueryFragmentOrPathTraversal() {
        val valid = apkUrl(newRepo)
        for (url in listOf(
            valid.replace("https:", "http:"),
            valid.replace("github.com", "github.com.evil.test"),
            valid.replace("github.com/", "github.com@evil.test/"),
            valid.replace("/$newRepo/", "/other/repo/"),
            "$valid?token=secret",
            "$valid#fragment",
            valid.replace("/releases/", "/x/../releases/"),
            "https://api.github.com/repos/$newRepo/releases/assets/1",
        )) {
            assertThrows(url, IllegalArgumentException::class.java) {
                Updater.requireManualUpdateUrl(url, newRepo)
            }
        }
    }
}
