package com.hippo.ehviewer.nhentai

/**
 * nhentai 的 access_token / refresh_token 的落盘格式与一次性迁移。
 *
 * 以前两个 token 明文写在 DataStore（`preferences_pb`）里，还能被「导出配置」原样带走。
 * 现在只写密文（AndroidKeyStore AES-GCM，和禁漫 cookie 同一套 [com.hippo.ehviewer.util.SecretBox]）；
 * 旧版本留下的明文键只在升级后第一次读取时出现，读到就加密写回并把明文键清空。
 *
 * 做成独立类而不是直接读 Settings，是为了单测能注入假加密与内存存储：
 * 真 AES-GCM 依赖 AndroidKeyStore，JVM 单测里跑不了。
 */
internal class NhentaiTokenVault(
    private val read: () -> Stored,
    private val write: (Stored) -> Unit,
    private val encrypt: (String, String) -> String?,
    private val decrypt: (String, String) -> String?,
) {
    /** 盘上的原始值。`legacy*` 是旧版明文键，只读不写（迁移失败时除外）。 */
    data class Stored(
        val legacyAccess: String = "",
        val legacyRefresh: String = "",
        val accessCipher: String = "",
        val refreshCipher: String = "",
        val username: String = "",
    )

    private val lock = Any()

    @Volatile
    private var loaded = false

    @Volatile
    var accessToken: String = ""
        private set

    @Volatile
    var refreshToken: String = ""
        private set

    @Volatile
    var username: String = ""
        private set

    fun ensureLoaded() {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val stored = read()
            val plainAccess = stored.accessCipher.takeIf { it.isNotBlank() }
                ?.let { decrypt(ALIAS_ACCESS, it) }
                .orEmpty()
            val plainRefresh = stored.refreshCipher.takeIf { it.isNotBlank() }
                ?.let { decrypt(ALIAS_REFRESH, it) }
                .orEmpty()
            accessToken = plainAccess.ifBlank { stored.legacyAccess }
            refreshToken = plainRefresh.ifBlank { stored.legacyRefresh }
            username = stored.username
            loaded = true
            if (stored.legacyAccess.isNotBlank() || stored.legacyRefresh.isNotBlank()) {
                migrate(stored, plainAccess, plainRefresh)
            }
        }
    }

    /**
     * 把旧版明文键换成密文键。加密失败（密钥库异常）就保留那一条明文旧键，
     * 下次再迁；宁可晚一轮，也不把用户唯一一份会话弄丢。
     */
    private fun migrate(stored: Stored, plainAccess: String, plainRefresh: String) {
        val newAccessCipher = when {
            plainAccess.isNotBlank() -> stored.accessCipher
            stored.legacyAccess.isNotBlank() -> encrypt(ALIAS_ACCESS, stored.legacyAccess).orEmpty()
            else -> ""
        }
        val newRefreshCipher = when {
            plainRefresh.isNotBlank() -> stored.refreshCipher
            stored.legacyRefresh.isNotBlank() -> encrypt(ALIAS_REFRESH, stored.legacyRefresh).orEmpty()
            else -> ""
        }
        val keepLegacyAccess = stored.legacyAccess.takeIf { newAccessCipher.isBlank() }.orEmpty()
        val keepLegacyRefresh = stored.legacyRefresh.takeIf { newRefreshCipher.isBlank() }.orEmpty()
        write(
            Stored(
                legacyAccess = keepLegacyAccess,
                legacyRefresh = keepLegacyRefresh,
                accessCipher = newAccessCipher,
                refreshCipher = newRefreshCipher,
                username = stored.username,
            ),
        )
    }

    fun save(access: String, refresh: String, name: String?) {
        synchronized(lock) {
            val oldUsername = if (loaded) username else read().username
            val accessCipher = if (access.isBlank()) "" else encrypt(ALIAS_ACCESS, access).orEmpty()
            val refreshCipher = if (refresh.isBlank()) "" else encrypt(ALIAS_REFRESH, refresh).orEmpty()
            accessToken = access
            refreshToken = refresh
            username = name ?: oldUsername
            loaded = true
            write(
                Stored(
                    accessCipher = accessCipher,
                    refreshCipher = refreshCipher,
                    username = username,
                ),
            )
        }
    }

    fun signOut() {
        synchronized(lock) {
            accessToken = ""
            refreshToken = ""
            username = ""
            loaded = true
            write(Stored())
        }
    }

    companion object {
        const val ALIAS_ACCESS = "ehviewer.nhentai.access"
        const val ALIAS_REFRESH = "ehviewer.nhentai.refresh"
    }
}
