package com.hippo.ehviewer.nhentai

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.util.SecretBox
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 真机 / 模拟器上验 nhentai token 的 AndroidKeyStore 迁移（JVM 单测碰不到真密钥库）。
 *
 * 模拟旧版本：往 DataStore 写明文 `nhentai_access_token` / `nhentai_refresh_token`；
 * 第一次调 [NhentaiSession.accessToken] 应触发迁移：
 * - 明文键被清空；
 * - 两个 `*_cipher` 写入、不是空串，且用同一把密钥能解回原 token；
 * - 用户名保留。
 * 跑完退出登录，把测试数据清干净。
 */
@RunWith(AndroidJUnit4::class)
class NhentaiSessionDeviceTest {

    private suspend fun await(timeoutMs: Long = 5000, condition: suspend () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(50)
        }
        return condition()
    }

    @Test
    fun legacyPlaintextTokenIsMigratedToKeyStoreCipher() {
        runBlocking {
            Settings.withMutableSnapshot {
                it[Settings.nhentaiAccessTokenCipher] = ""
                it[Settings.nhentaiRefreshTokenCipher] = ""
                it[Settings.nhentaiAccessToken] = "legacy-access-token"
                it[Settings.nhentaiRefreshToken] = "legacy-refresh-token"
                it[Settings.nhentaiUsername] = "legacy-user"
            }

            // 第一次读：内存里拿到明文，同时触发异步的加密迁移
            assertEquals("legacy-access-token", NhentaiSession.accessToken())
            assertEquals("legacy-user", NhentaiSession.username)

            val migrated = await {
                val snap = Settings.snapshot()
                snap[Settings.nhentaiAccessTokenCipher].isNotBlank() &&
                    snap[Settings.nhentaiAccessTokenCipher].isNotEmpty()
            }
            assertTrue("等待迁移写盘超时", migrated)

            val snap = Settings.snapshot()
            val accessCipher = snap[Settings.nhentaiAccessTokenCipher]
            val refreshCipher = snap[Settings.nhentaiRefreshTokenCipher]
            assertEquals("旧明文 access 键必须清空", "", snap[Settings.nhentaiAccessToken])
            assertEquals("旧明文 refresh 键必须清空", "", snap[Settings.nhentaiRefreshToken])
            assertEquals("legacy-user", snap[Settings.nhentaiUsername])
            assertTrue(accessCipher != "legacy-access-token" && refreshCipher != "legacy-refresh-token")

            // 冷读：拿盘上的密文用 AndroidKeyStore 里同一把密钥解回来
            assertEquals(
                "legacy-access-token",
                SecretBox.decrypt(NhentaiTokenVault.ALIAS_ACCESS, accessCipher),
            )
            assertEquals(
                "legacy-refresh-token",
                SecretBox.decrypt(NhentaiTokenVault.ALIAS_REFRESH, refreshCipher),
            )

            // 清掉测试会话
            NhentaiSession.signOut()
            assertTrue(
                await {
                    val after = Settings.snapshot()
                    after[Settings.nhentaiAccessTokenCipher].isEmpty() &&
                        after[Settings.nhentaiRefreshTokenCipher].isEmpty() &&
                        after[Settings.nhentaiUsername].isEmpty()
                },
            )
        }
    }
}
