package com.hippo.ehviewer.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地址规范化与「这不像 WebDAV 端点」。
 *
 * 每条规则都对应一种真实服务端行为：用户把浏览器地址栏那一串复制进来，服务端回 405/404，
 * 而只显示「连接失败」的话没人知道该改哪里。
 */
class DavAddressTest {
    @Test
    fun addsHttpsWhenSchemeMissing() {
        assertEquals("https://dav.example.com/dav", DavAddress.normalize("dav.example.com/dav"))
    }

    @Test
    fun keepsExplicitScheme() {
        assertEquals("http://192.168.1.10:5005", DavAddress.normalize("http://192.168.1.10:5005"))
        assertEquals("https://dav.jianguoyun.com/dav", DavAddress.normalize("https://dav.jianguoyun.com/dav/"))
    }

    @Test
    fun trimsWhitespaceAndTrailingSlash() {
        assertEquals("https://example.com/remote.php/dav/files/u", DavAddress.normalize("  https://example.com/remote.php/dav/files/u/  "))
    }

    @Test
    fun emptyStaysEmpty() {
        assertEquals("", DavAddress.normalize("   "))
    }

    @Test
    fun nextcloudWebEntryIsRejected() {
        val hint = DavAddress.looksLikeWebPage("https://cloud.example.com/apps/files")
        assertNotNull("网页入口要拦下来", hint)
    }

    @Test
    fun nextcloudDavEndpointIsAccepted() {
        assertNull(
            "remote.php/dav 是正确端点，不能误伤",
            DavAddress.looksLikeWebPage("https://cloud.example.com/remote.php/dav/files/用户名"),
        )
    }

    @Test
    fun loginPageIsRejected() {
        assertNotNull(DavAddress.looksLikeWebPage("https://dav.jianguoyun.com/index.php"))
    }

    @Test
    fun htmlFileIsRejected() {
        assertNotNull(DavAddress.looksLikeWebPage("https://example.com/help.html"))
    }

    @Test
    fun plainDavPathPasses() {
        assertNull(DavAddress.looksLikeWebPage("http://192.168.1.10:8080/dav"))
        assertNull(DavAddress.looksLikeWebPage("http://example.com:5005/"))
    }

    @Test
    fun everyExampleIsHttps() {
        // 正式包禁明文（base-config cleartextTrafficPermitted=false），示例里出现一条 http
        // 就等于让用户照抄着往墙上撞——1.0.108 上就这么撞过，报的是平台原文。
        DavAddress.examples.forEach { (name, example) ->
            assertTrue("示例必须是 https：$name -> $example", example.startsWith("https://"))
        }
    }

    @Test
    fun wizardSaysHttpsOnly() {
        val note = DavAddress.HTTPS_ONLY_NOTE
        assertTrue(note, note.contains("https"))
        assertTrue("要说清是安全策略：$note", note.contains("安全策略") || note.contains("明文"))
        // 得给出路，不能只说「不行」
        assertTrue("要告诉用户怎么办：$note", note.contains("启用") || note.contains("服务端"))
    }

    @Test
    fun validateRejectsEmptyAndGarbage() {
        assertNotNull(DavAddress.validateForStep(""))
        assertNotNull(DavAddress.validateForStep("https://"))
        assertNull(DavAddress.validateForStep("example.com/dav"))
    }
}
