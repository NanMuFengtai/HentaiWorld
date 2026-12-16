package com.hippo.ehviewer.nhentai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * nhentai token 落盘迁移的纯逻辑测试。
 *
 * 真加密依赖 AndroidKeyStore（JVM 单测里不可用），这里用「前后缀」假加密验证：
 * 1. 旧版明文键被加密替换、明文被清空；
 * 2. 新格式只读密文，能还原原 token；
 * 3. 密钥库故障（加密返回 null）时不丢明文旧键，下次还能重试；
 * 4. 退出登录把四项一起清掉；
 * 5. 密文解不开（换机 / 清过密钥库）时不会把无意义的密文当 token 用。
 */
class NhentaiTokenVaultTest {

    private val encrypt: (String, String) -> String? = { alias, plain -> "enc:$alias:$plain" }
    private val decrypt: (String, String) -> String? = { alias, encoded ->
        val prefix = "enc:$alias:"
        if (encoded.startsWith(prefix)) encoded.removePrefix(prefix) else null
    }

    private fun vault(
        stored: NhentaiTokenVault.Stored,
        enc: (String, String) -> String? = encrypt,
        dec: (String, String) -> String? = decrypt,
    ): Pair<NhentaiTokenVault, () -> NhentaiTokenVault.Stored> {
        var disk = stored
        val vault = NhentaiTokenVault(
            read = { disk },
            write = { disk = it },
            encrypt = enc,
            decrypt = dec,
        )
        return vault to { disk }
    }

    @Test
    fun legacyPlaintextIsEncryptedAndCleared() {
        val (vault, disk) = vault(
            NhentaiTokenVault.Stored(legacyAccess = "acc-plain", legacyRefresh = "ref-plain", username = "alice"),
        )

        vault.ensureLoaded()

        assertEquals("acc-plain", vault.accessToken)
        assertEquals("ref-plain", vault.refreshToken)
        assertEquals("alice", vault.username)

        val saved = disk()
        assertEquals("", saved.legacyAccess)
        assertEquals("", saved.legacyRefresh)
        assertTrue(saved.accessCipher.startsWith("enc:"))
        assertTrue(saved.refreshCipher.startsWith("enc:"))
        assertEquals("alice", saved.username)

        // 下一次冷启动只拿密文也能还原出一样的 token
        val (second, secondDisk) = vault(saved)
        second.ensureLoaded()
        assertEquals("acc-plain", second.accessToken)
        assertEquals("ref-plain", second.refreshToken)
        assertEquals("alice", second.username)
        assertEquals(saved, secondDisk())
    }

    @Test
    fun freshInstallSaveWritesCiphersOnlyThenColdLoadRestores() {
        // 全新安装：盘上什么 token 键都没有，直接走新写入路径
        val (vault, disk) = vault(NhentaiTokenVault.Stored())

        vault.save("acc-new", "ref-new", "carol")

        val saved = disk()
        assertEquals("旧版明文键不该被写入", "", saved.legacyAccess)
        assertEquals("旧版明文键不该被写入", "", saved.legacyRefresh)
        assertEquals("enc:${NhentaiTokenVault.ALIAS_ACCESS}:acc-new", saved.accessCipher)
        assertEquals("enc:${NhentaiTokenVault.ALIAS_REFRESH}:ref-new", saved.refreshCipher)
        assertEquals("carol", saved.username)

        // 冷启动只读密文：解出同样的 token，且没有旧明文可迁、不该写盘
        var writes = 0
        val cold = NhentaiTokenVault(
            read = { saved },
            write = { writes++ },
            encrypt = encrypt,
            decrypt = decrypt,
        )
        cold.ensureLoaded()
        assertEquals("acc-new", cold.accessToken)
        assertEquals("ref-new", cold.refreshToken)
        assertEquals("carol", cold.username)
        assertEquals("全新路径读取不该再写盘", 0, writes)
    }

    @Test
    fun saveBeforeLoadKeepsExistingUsernameAndDropsPlaintext() {
        // 没先 ensureLoaded 就直接 save（如冷启动后立刻走刷新）：旧明文要被清掉、用户名沿用盘上值
        val (vault, disk) = vault(
            NhentaiTokenVault.Stored(legacyAccess = "old-acc", legacyRefresh = "old-ref", username = "dave"),
        )

        vault.save("new-acc", "new-ref", null)

        val saved = disk()
        assertEquals("", saved.legacyAccess)
        assertEquals("", saved.legacyRefresh)
        assertEquals("enc:${NhentaiTokenVault.ALIAS_ACCESS}:new-acc", saved.accessCipher)
        assertEquals("enc:${NhentaiTokenVault.ALIAS_REFRESH}:new-ref", saved.refreshCipher)
        assertEquals("dave", saved.username)
    }

    @Test
    fun savingBlankTokensClearsCiphers() {
        val (vault, disk) = vault(
            NhentaiTokenVault.Stored(
                accessCipher = "enc:${NhentaiTokenVault.ALIAS_ACCESS}:a1",
                refreshCipher = "enc:${NhentaiTokenVault.ALIAS_REFRESH}:r1",
                username = "bob",
            ),
        )
        vault.ensureLoaded()

        vault.save("", "", null)

        val saved = disk()
        assertEquals("", saved.accessCipher)
        assertEquals("", saved.refreshCipher)
        assertEquals("bob", saved.username)
    }

    @Test
    fun cipherOnlySessionLoadsWithoutTouchingDisk() {
        val stored = NhentaiTokenVault.Stored(
            accessCipher = "enc:${NhentaiTokenVault.ALIAS_ACCESS}:a1",
            refreshCipher = "enc:${NhentaiTokenVault.ALIAS_REFRESH}:r1",
            username = "bob",
        )
        var writes = 0
        val vault = NhentaiTokenVault(
            read = { stored },
            write = { writes++ },
            encrypt = encrypt,
            decrypt = decrypt,
        )

        vault.ensureLoaded()

        assertEquals("a1", vault.accessToken)
        assertEquals("r1", vault.refreshToken)
        assertEquals("bob", vault.username)
        assertEquals("密文已存在时不该反复写盘", 0, writes)
    }

    @Test
    fun failedEncryptionKeepsLegacyPlaintextForRetry() {
        val failingEncrypt: (String, String) -> String? = { _, _ -> null }
        val (vault, disk) = vault(
            NhentaiTokenVault.Stored(legacyAccess = "acc-plain", legacyRefresh = "ref-plain"),
            enc = failingEncrypt,
        )

        vault.ensureLoaded()

        // 内存里照样能用，盘上保留旧键，下一次有机会再迁
        assertEquals("acc-plain", vault.accessToken)
        assertEquals("ref-plain", vault.refreshToken)
        val saved = disk()
        assertEquals("acc-plain", saved.legacyAccess)
        assertEquals("ref-plain", saved.legacyRefresh)
        assertEquals("", saved.accessCipher)
        assertEquals("", saved.refreshCipher)
    }

    @Test
    fun saveWritesCipherOnlyAndClearsLegacy() {
        val (vault, disk) = vault(
            NhentaiTokenVault.Stored(legacyAccess = "old-acc", legacyRefresh = "old-ref", username = "alice"),
        )

        vault.save("new-acc", "new-ref", "alice")

        val saved = disk()
        assertEquals("", saved.legacyAccess)
        assertEquals("", saved.legacyRefresh)
        assertEquals("enc:${NhentaiTokenVault.ALIAS_ACCESS}:new-acc", saved.accessCipher)
        assertEquals("enc:${NhentaiTokenVault.ALIAS_REFRESH}:new-ref", saved.refreshCipher)
        assertEquals("alice", saved.username)

        // name 传 null（刷新接口没给用户名）时保留原用户名
        vault.save("acc2", "ref2", null)
        assertEquals("alice", disk().username)
    }

    @Test
    fun signOutClearsTokensAndUsername() {
        val (vault, disk) = vault(
            NhentaiTokenVault.Stored(
                accessCipher = "enc:${NhentaiTokenVault.ALIAS_ACCESS}:a1",
                refreshCipher = "enc:${NhentaiTokenVault.ALIAS_REFRESH}:r1",
                username = "bob",
            ),
        )
        vault.ensureLoaded()

        vault.signOut()

        assertEquals("", vault.accessToken)
        assertEquals("", vault.refreshToken)
        assertEquals("", vault.username)
        assertEquals(NhentaiTokenVault.Stored(), disk())
    }

    @Test
    fun undecryptableCipherDoesNotCountAsToken() {
        // 换机 / 清过密钥库：密文还在但解不开，且没有旧版明文
        val stored = NhentaiTokenVault.Stored(
            accessCipher = "garbage-not-from-this-key",
            refreshCipher = "garbage-not-from-this-key",
            username = "bob",
        )
        val (vault, _) = vault(stored)

        vault.ensureLoaded()

        assertEquals("", vault.accessToken)
        assertEquals("", vault.refreshToken)
    }

    @Test
    fun legacyPlaintextWinsWhenCipherCannotBeDecrypted() {
        // 例如旧版本导出文件里带回来的明文 + 解不开的旧密文：仍以明文为准并迁移成新密文
        val stored = NhentaiTokenVault.Stored(
            legacyAccess = "acc-plain",
            accessCipher = "garbage",
        )
        val (vault, disk) = vault(stored)

        vault.ensureLoaded()

        assertEquals("acc-plain", vault.accessToken)
        val saved = disk()
        assertEquals("", saved.legacyAccess)
        assertEquals("enc:${NhentaiTokenVault.ALIAS_ACCESS}:acc-plain", saved.accessCipher)
        assertEquals("", saved.refreshCipher)
    }
}
