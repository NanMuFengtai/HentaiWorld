package com.hippo.ehviewer.updater

import com.hippo.ehviewer.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 自更新安全闸：缺摘要拒装、同版不再反复提示、包名/签名/版本核验。
 */
class UpdaterSecurityTest {

    private val sha = "d458be3f66dceae92bbcb37ce4d0eeccff2c8d0e8ca0d0228f6ade3a82464bdf"

    private fun release(tag: String = "v1.0.177", buildTime: Long = 1_800_000_000L, sha256: String? = sha) = Updater.Release(
        buildTime = buildTime,
        tag = tag,
        title = tag,
        notes = "",
        apkUrl = "https://example.invalid/app.apk",
        apkSize = 1024,
        sha256 = sha256,
    )

    @Test
    fun releaseBodyWithoutShaLineHasNoDigest() {
        // 1.0.176 发布说明的真实写法：只有 Markdown 里的哈希片段，没有独立 SHA256: 行
        val body = """
            - 通用包：`HentaiWorld-1.0.176-10176.apk`
            - sha256（universal）：`$sha`
            - arm64 包 sha256：`06a70c02b4cb85989ab7d5bdd77e19cb2ce83b7fcce826ff7ce5da82ee05f8f9`
        """.trimIndent()
        assertNull(Updater.parseSha256(body))
    }

    @Test
    fun shaLineIsParsedCaseInsensitively() {
        assertEquals(sha, Updater.parseSha256("SHA256: ${sha.uppercase()}"))
        assertEquals(sha, Updater.parseSha256("  sha256 : $sha  "))
    }

    @Test
    fun missingDigestRefusesInstall() {
        assertFalse(
            Updater.checkIntegrity(
                fileSize = 1024,
                expectedSize = 1024,
                expectedSha256 = null,
                actualSha256 = { error("缺摘要时不该再算哈希") },
            ),
        )
    }

    @Test
    fun sizeOrDigestMismatchRefusesInstall() {
        // 大小不符
        assertFalse(Updater.checkIntegrity(1024, 1023, sha) { sha })
        // 发布没给大小
        assertFalse(Updater.checkIntegrity(1024, 0, sha) { sha })
        // 空文件
        assertFalse(Updater.checkIntegrity(0, 0, sha) { sha })
        // 摘要格式不合法
        assertFalse(Updater.checkIntegrity(1024, 1024, "not-a-sha") { "not-a-sha" })
        // 内容被改
        assertFalse(Updater.checkIntegrity(1024, 1024, sha) { sha.reversed() })
        // 全部一致才放行
        assertTrue(Updater.checkIntegrity(1024, 1024, sha.uppercase()) { sha })
    }

    @Test
    fun sameVersionIsNeverNewer() {
        assertFalse(Updater.isNewer(release("v1.0.176"), "1.0.176", 1_700_000_000L))
        assertFalse(Updater.isNewer(release("v1.0.176"), "1.0.176-SNAPSHOT", 1_700_000_000L))
        assertFalse(Updater.isNewer(release("v1.0.175"), "1.0.176", 1_700_000_000L))
        assertTrue(Updater.isNewer(release("v1.0.177"), "1.0.176", 1_800_000_000L))
        assertTrue(Updater.isNewer(release("v1.0.177"), "1.0.176-SNAPSHOT", 1_800_000_000L))
    }

    @Test
    fun buildTimeComesFromTagThenBodyThenPublishedAt() {
        assertEquals(1_700_000_000L, Updater.parseBuildTime("build-1700000000", "", "2026-12-15T14:51:47Z"))
        assertEquals(
            1_700_000_123L,
            Updater.parseBuildTime("v1.0.176", "BUILD_TIME: 1700000123", "2026-12-15T14:51:47Z"),
        )
        // 老式 tag 且发布说明没写 BUILD_TIME：退回发布时间（不会再拿它和版本号混着比）
        assertEquals(
            1_797_346_307L,
            Updater.parseBuildTime("v1.0.176", "no machine line", "2026-12-15T14:51:47Z"),
        )
    }

    @Test
    fun sameVersionWithNewerPublishedAtStillNotNewer() {
        // 12-15 场景：tag 是 v1.0.176，发布时间晚于本包构建时间，旧逻辑会判「有新版本」
        val same = release(tag = "v1.0.176", buildTime = 1_797_346_307L)
        assertFalse(Updater.isNewer(same, "1.0.176", 1_797_300_000L))
    }

    @Test
    fun legacyBuildTagFallsBackToBuildTime() {
        assertTrue(Updater.isNewer(release("build-1800000000", buildTime = 1_800_000_000L), "1.0.176", 1_700_000_000L))
        assertFalse(Updater.isNewer(release("build-1600000000", buildTime = 1_600_000_000L), "1.0.176", 1_700_000_000L))
    }

    @Test
    fun apkIdentityMustMatchPackageVersionAndSigner() {
        val current = Updater.ApkIdentity("com.nmft.hentaiworld.app", 10176, setOf("certA"))
        // 正常升级
        assertEquals(
            Updater.IdentityCheck.Ok,
            Updater.checkApkIdentity(current.copy(versionCode = 10177), current),
        )
        // 包名不符
        assertEquals(
            Updater.IdentityCheck.PackageMismatch,
            Updater.checkApkIdentity(current.copy(packageName = "com.other", versionCode = 10177), current),
        )
        // 解析不出 APK 信息
        assertEquals(Updater.IdentityCheck.PackageMismatch, Updater.checkApkIdentity(null, current))
        // 同版 / 降级
        assertEquals(Updater.IdentityCheck.VersionNotNewer, Updater.checkApkIdentity(current.copy(), current))
        assertEquals(
            Updater.IdentityCheck.VersionNotNewer,
            Updater.checkApkIdentity(current.copy(versionCode = 10175), current),
        )
        // 签名不符
        assertEquals(
            Updater.IdentityCheck.SignerMismatch,
            Updater.checkApkIdentity(current.copy(versionCode = 10177, signerDigests = setOf("certB")), current),
        )
        // 没签名的包
        assertEquals(
            Updater.IdentityCheck.SignerMismatch,
            Updater.checkApkIdentity(current.copy(versionCode = 10177, signerDigests = emptySet()), current),
        )
    }
}
