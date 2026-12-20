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
}
