package com.hippo.ehviewer.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogPolicyTest {
    @Test
    fun `开关判定只有 ready 且 enabled 才写日志`() {
        assertTrue(LogPolicy.active(ready = true, enabled = true))
        assertFalse(LogPolicy.active(ready = false, enabled = true))
        assertFalse(LogPolicy.active(ready = true, enabled = false))
        assertFalse(LogPolicy.active(ready = false, enabled = false))
    }

    @Test
    fun `搜索词摘要只给长度和短哈希不回显原文`() {
        val query = "secret 中文 搜索词"
        val first = LogPolicy.digest(query)
        val second = LogPolicy.digest(query)
        assertTrue(first.startsWith("len=${query.length},sha="))
        assertEquals(first, second)
        assertNotEquals(first, LogPolicy.digest("another query"))
        assertFalse(first.contains("secret"))
        assertFalse(first.contains("搜索词"))
        assertFalse(LogPolicy.digest("").contains("secret"))
    }

    @Test
    fun `URL 只留来源去掉路径查询凭据和片段`() {
        assertEquals(
            "https://example.com:8443",
            LogPolicy.originOf("https://user:pass@example.com:8443/dav/a?token=secret#frag"),
        )
        assertEquals(
            "content://com.android.externalstorage.documents",
            LogPolicy.originOf("content://com.android.externalstorage.documents/tree/primary%3Asecret"),
        )
        assertEquals("(none)", LogPolicy.originOf(""))
        assertEquals("(none)", LogPolicy.originOf("   "))
        val invalid = LogPolicy.originOf("https://bad host/path?token=secret")
        assertFalse(invalid.contains("secret"))
        assertFalse(invalid.contains("bad host"))
    }

    @Test
    fun `日志脱敏不保留完整 URL 的查询搜索词路径 token 和 cookie`() {
        val raw = "https://exhentai.org/g/123456/token-secret-abc/?f_search=secret%20query&Cookie=ipb_member_id%3D42#top"
        val safe = LogPolicy.originOf(raw)
        assertEquals("https://exhentai.org", safe)
        listOf("token-secret-abc", "secret", "f_search", "Cookie", "ipb_member_id", "/g/").forEach {
            assertFalse("脱敏后仍包含敏感片段 $it：$safe", safe.contains(it))
        }
        val relative = LogPolicy.originOf("/g/123?token=secret")
        assertFalse(relative.contains("secret"))
        assertFalse(relative.contains("/g/"))
    }

    @Test
    fun `Logcat 与外部崩溃文件都受日志总开关和崩溃二级开关约束`() {
        assertTrue(LogPolicy.logcatAllowed(logEnabled = true, saveCrashLog = true))
        assertFalse(LogPolicy.logcatAllowed(logEnabled = true, saveCrashLog = false))
        assertFalse(LogPolicy.logcatAllowed(logEnabled = false, saveCrashLog = true))
        assertFalse(LogPolicy.logcatAllowed(logEnabled = false, saveCrashLog = false))
        assertTrue(LogPolicy.externalCrashAllowed(logEnabled = true, saveCrashLog = true))
        assertFalse(LogPolicy.externalCrashAllowed(logEnabled = true, saveCrashLog = false))
        assertFalse(LogPolicy.externalCrashAllowed(logEnabled = false, saveCrashLog = true))
        assertFalse(LogPolicy.externalCrashAllowed(logEnabled = false, saveCrashLog = false))
    }
}
