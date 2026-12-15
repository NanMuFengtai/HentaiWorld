package com.hippo.ehviewer.nhentai

import com.ehviewer.core.preferences.edit
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.util.SecretBox
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * nhentai 登录态。
 *
 * 登录在 WebView 里完成（站点用 Cloudflare Turnstile 做验证码，走不了纯接口登录），
 * 成功后从 WebView 的 Cookie 里取出 `access_token` / `refresh_token` 存起来。
 *
 * 之后所有需要鉴权的请求带 `Authorization: User <access_token>`。
 * access_token 寿命很短，过期后（401）用 refresh_token 换新的；refresh 也过期就要求重新登录。
 *
 * **落盘**：token 只写 AndroidKeyStore AES-GCM 密文（[NhentaiTokenVault]），旧版的明文键
 * 在首次读取时迁移并清空；内存里才保留明文供请求使用。
 */
object NhentaiSession {
    private val refreshLock = Mutex()

    private val vault = NhentaiTokenVault(
        read = {
            NhentaiTokenVault.Stored(
                legacyAccess = Settings.nhentaiAccessToken.value,
                legacyRefresh = Settings.nhentaiRefreshToken.value,
                accessCipher = Settings.nhentaiAccessTokenCipher.value,
                refreshCipher = Settings.nhentaiRefreshTokenCipher.value,
                username = Settings.nhentaiUsername.value,
            )
        },
        write = { stored ->
            Settings.edit { p ->
                p[Settings.nhentaiAccessToken] = stored.legacyAccess
                p[Settings.nhentaiRefreshToken] = stored.legacyRefresh
                p[Settings.nhentaiAccessTokenCipher] = stored.accessCipher
                p[Settings.nhentaiRefreshTokenCipher] = stored.refreshCipher
                p[Settings.nhentaiUsername] = stored.username
            }
        },
        encrypt = SecretBox::encrypt,
        decrypt = SecretBox::decrypt,
    )

    val isSignedIn: Boolean
        get() = accessToken().isNotBlank()

    val username: String
        get() {
            vault.ensureLoaded()
            return vault.username
        }

    /** 请求头里要带的 access_token；未登录返回空串。 */
    fun accessToken(): String {
        vault.ensureLoaded()
        return vault.accessToken
    }

    fun save(accessToken: String, refreshToken: String, name: String?) {
        vault.save(accessToken, refreshToken, name)
    }

    fun signOut() {
        vault.signOut()
    }

    /**
     * 用 refresh_token 换新的 access_token。
     * 失败说明 refresh 也过期了，直接清空登录态并返回 null。
     */
    suspend fun refresh(): String? = refreshLock.withLock {
        vault.ensureLoaded()
        val refreshToken = vault.refreshToken
        if (refreshToken.isBlank()) return@withLock null
        val result = runCatching { NhentaiApi.refresh(refreshToken) }
        val pair = result.getOrNull()
        if (pair == null) {
            signOut()
            return@withLock null
        }
        save(pair.access_token, pair.refresh_token, pair.user?.username)
        pair.access_token
    }
}
