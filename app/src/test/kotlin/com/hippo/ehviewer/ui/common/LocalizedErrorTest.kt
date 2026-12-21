package com.hippo.ehviewer.ui.common

import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizedErrorTest {

    @Test
    fun `hitomi 本地化错误映射到正确类别并保留原人话`() {
        val notFound = localizedErrorNoticeMessage("内容不存在或已删除")
        assertEquals(ErrorKind.NOT_FOUND, notFound.classification.kind)
        assertEquals("内容不存在或已删除", notFound.titleText)
        assertTrue(ErrorAction.SWITCH_SOURCE in notFound.classification.actions)

        val rate = localizedErrorNoticeMessage("请求太频繁，稍后重试")
        assertEquals(ErrorKind.RATE_LIMITED, rate.classification.kind)
        assertEquals("请求太频繁，稍后重试", rate.titleText)

        val auth = localizedErrorNoticeMessage("需要登录（hitomi 没有账号体系）")
        assertEquals(ErrorKind.AUTH_EXPIRED, auth.classification.kind)
        assertEquals("需要登录（hitomi 没有账号体系）", auth.titleText)

        val parse = localizedErrorNoticeMessage("解析失败，hitomi 可能改版了")
        assertEquals(ErrorKind.PARSE_FAILED, parse.classification.kind)
        assertEquals("解析失败，hitomi 可能改版了", parse.titleText)
    }

    @Test
    fun `代理与站点拦截提示不丢具体原因`() {
        val hitomi = localizedErrorNoticeMessage("网络连接失败，hitomi 需要代理或 VPN")
        assertEquals(ErrorKind.OFFLINE, hitomi.classification.kind)
        assertEquals("网络连接失败，hitomi 需要代理或 VPN", hitomi.titleText)

        val cloudflare = localizedErrorNoticeMessage("被 Cloudflare 拦了（HTTP 403），检查代理/VPN")
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, cloudflare.classification.kind)
        assertEquals("被 Cloudflare 拦了（HTTP 403），检查代理/VPN", cloudflare.titleText)

        val wnacg = localizedErrorNoticeMessage("被站点拦了（HTTP 503），试试换镜像域名或开代理")
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, wnacg.classification.kind)
        assertEquals("被站点拦了（HTTP 503），试试换镜像域名或开代理", wnacg.titleText)
    }

    @Test
    fun `哔咔特殊原因与设备时间提示仍可见`() {
        val network = localizedErrorNoticeMessage("连不上哔咔，检查网络或代理")
        assertEquals(ErrorKind.OFFLINE, network.classification.kind)
        assertEquals("连不上哔咔，检查网络或代理", network.titleText)

        val forbidden = localizedErrorNoticeMessage("被哔咔拒绝了（403），可能需要代理")
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, forbidden.classification.kind)
        assertEquals("被哔咔拒绝了（403），可能需要代理", forbidden.titleText)

        val clock = localizedErrorNoticeMessage("设备时间与哔咔服务器差太多，先校准系统时间")
        assertEquals(ErrorKind.UNKNOWN, clock.classification.kind)
        assertEquals("设备时间与哔咔服务器差太多，先校准系统时间", clock.titleText)

        val expired = localizedErrorNoticeMessage("哔咔登录已失效，请重新登录")
        assertEquals(ErrorKind.AUTH_EXPIRED, expired.classification.kind)
        assertEquals("哔咔登录已失效，请重新登录", expired.titleText)
    }

    @Test
    fun `搜索超时和英文技术错误分别处理`() {
        val hitomiTimeout = localizedErrorNoticeMessage("hitomi 超时（8s），其它源照常")
        assertEquals(ErrorKind.TIMEOUT, hitomiTimeout.classification.kind)
        assertEquals("hitomi 超时（8s），其它源照常", hitomiTimeout.titleText)

        val jmTimeout = localizedErrorNoticeMessage("禁漫超时（8s），其它源照常")
        assertEquals(ErrorKind.TIMEOUT, jmTimeout.classification.kind)
        assertEquals("禁漫超时（8s），其它源照常", jmTimeout.titleText)

        val technical = localizedErrorNoticeMessage("java.net.UnknownHostException: e-hentai.org")
        assertEquals(ErrorKind.OFFLINE, technical.classification.kind)
        assertNull(technical.titleText)
        assertTrue(technical.classification.technicalDetail!!.contains("UnknownHostException"))
    }

    @Test
    fun `未识别的任意异常文本不会被当成主文案`() {
        val raw = "SQLiteException: database is locked"
        val result = localizedErrorNoticeMessage(raw)
        assertEquals(ErrorKind.UNKNOWN, result.classification.kind)
        assertNull(result.titleText)
        assertEquals(raw, result.classification.technicalDetail)

        val chineseException = "数据库连接失败"
        val other = localizedErrorNoticeMessage(chineseException)
        assertEquals(ErrorKind.UNKNOWN, other.classification.kind)
        assertNull(other.titleText)
    }

    @Test
    fun `禁漫与统一页的已知中文错误保留`() {
        val jm = localizedErrorNoticeMessage("禁漫接口不可用")
        assertEquals(ErrorKind.UNKNOWN, jm.classification.kind)
        assertEquals("禁漫接口不可用", jm.titleText)

        val empty = localizedErrorNoticeMessage("禁漫接口返回空数据")
        assertEquals(ErrorKind.PARSE_FAILED, empty.classification.kind)
        assertEquals("禁漫接口返回空数据", empty.titleText)

        val unified = localizedErrorNoticeMessage("读取历史失败")
        assertEquals(ErrorKind.UNKNOWN, unified.classification.kind)
        assertEquals("读取历史失败", unified.titleText)
    }

    @Test
    fun `服务器状态文案保留并映射可识别状态`() {
        val server = localizedErrorNoticeMessage("服务器返回 HTTP 503")
        assertEquals(ErrorKind.UNKNOWN, server.classification.kind)
        assertEquals("服务器返回 HTTP 503", server.titleText)

        val rate = localizedErrorNoticeMessage("服务器返回 HTTP 429")
        assertEquals(ErrorKind.RATE_LIMITED, rate.classification.kind)
        assertEquals("服务器返回 HTTP 429", rate.titleText)
    }

    @Test
    fun `图片上下文保留本地化原因并沿用图片错误动作`() {
        val image = localizedErrorNoticeMessage("连不上哔咔，检查网络或代理", ErrorContext.IMAGE)
        assertEquals(ErrorKind.IMAGE_LOAD_FAILED, image.classification.kind)
        assertEquals("连不上哔咔，检查网络或代理", image.titleText)
        assertEquals(
            listOf(ErrorAction.RETRY_CURRENT_PAGE, ErrorAction.NEXT_PAGE),
            image.classification.actions,
        )
    }

    @Test
    fun `hitomi 不支持的语言与哔咔登录提示保留原句`() {
        val hitomiLanguage = localizedErrorNoticeMessage("hitomi 不支持的语言代码「chine」")
        assertEquals(ErrorKind.UNKNOWN, hitomiLanguage.classification.kind)
        assertEquals("hitomi 不支持的语言代码「chine」", hitomiLanguage.titleText)

        val picacgLogin = localizedErrorNoticeMessage("哔咔需要登录后才能浏览，先去设置里登录账号")
        assertEquals(ErrorKind.AUTH_EXPIRED, picacgLogin.classification.kind)
        assertEquals("哔咔需要登录后才能浏览，先去设置里登录账号", picacgLogin.titleText)

        val picacgPassword = localizedErrorNoticeMessage("哔咔账号或密码不正确")
        assertEquals(ErrorKind.AUTH_EXPIRED, picacgPassword.classification.kind)
        assertEquals("哔咔账号或密码不正确", picacgPassword.titleText)
    }

    @Test
    fun `绅士漫画无图与验证码提示保留可操作原句`() {
        val noImage = localizedErrorNoticeMessage("没有解析到图片，wnacg 可能改版了")
        assertEquals(ErrorKind.PARSE_FAILED, noImage.classification.kind)
        assertEquals("没有解析到图片，wnacg 可能改版了", noImage.titleText)

        val collectionNoImage = localizedErrorNoticeMessage("合集章节 3 没有解析到图片，wnacg 可能改版了")
        assertEquals(ErrorKind.PARSE_FAILED, collectionNoImage.classification.kind)
        assertEquals("合集章节 3 没有解析到图片，wnacg 可能改版了", collectionNoImage.titleText)

        val captcha = localizedErrorNoticeMessage("wnacg 要求输入验证码，请用浏览器打开站点过一次验证")
        assertEquals(ErrorKind.UNKNOWN, captcha.classification.kind)
        assertEquals("wnacg 要求输入验证码，请用浏览器打开站点过一次验证", captcha.titleText)
    }

    @Test
    fun `本地化主文案已自带说明时不再叠加映射原因`() {
        val auth = localizedErrorNoticeMessage("需要登录（hitomi 没有账号体系）")
        assertNotNull(auth.titleText)
        assertNull(errorNoticeReasonRes(auth.classification, auth.titleText))

        val network = localizedErrorNoticeMessage("连不上哔咔，检查网络或代理")
        assertNotNull(errorNoticeReasonRes(network.classification, null))
        assertNotNull(errorNoticeReasonRes(network.classification, "   "))
        assertNull(errorNoticeReasonRes(network.classification, network.titleText))
    }

    @Test
    fun `登录表单失败保留已知人话主文案，原始文本仍在可折叠详情`() {
        val wrongPassword = loginErrorNoticeMessage("账号或密码错误")
        assertEquals("账号或密码错误", wrongPassword.titleText)
        assertEquals(ErrorKind.AUTH_EXPIRED, wrongPassword.classification.kind)
        assertEquals("账号或密码错误", wrongPassword.classification.technicalDetail)
        // 已知人话已是主文案，不再叠加分类原因，也不会显示成「登录已过期」。
        assertNull(errorNoticeReasonRes(wrongPassword.classification, wrongPassword.titleText))

        val picacgWrongPassword = loginErrorNoticeMessage("哔咔账号或密码不正确")
        assertEquals("哔咔账号或密码不正确", picacgWrongPassword.titleText)
        assertEquals(ErrorKind.AUTH_EXPIRED, picacgWrongPassword.classification.kind)
        assertEquals("哔咔账号或密码不正确", picacgWrongPassword.classification.technicalDetail)

        val clockSkew = loginErrorNoticeMessage("设备时间与哔咔服务器差太多，先校准系统时间")
        assertEquals("设备时间与哔咔服务器差太多，先校准系统时间", clockSkew.titleText)
        assertEquals(ErrorKind.UNKNOWN, clockSkew.classification.kind)
        assertEquals("设备时间与哔咔服务器差太多，先校准系统时间", clockSkew.classification.technicalDetail)
        assertNull(errorNoticeReasonRes(clockSkew.classification, clockSkew.titleText))

        val offline = loginErrorNoticeMessage("连不上哔咔，检查网络或代理")
        assertEquals("连不上哔咔，检查网络或代理", offline.titleText)
        assertEquals(ErrorKind.OFFLINE, offline.classification.kind)
        assertEquals(R.string.error_offline_title, offline.classification.titleRes)
        assertEquals(R.string.error_check_network, offline.classification.reasonRes)
        assertEquals("连不上哔咔，检查网络或代理", offline.classification.technicalDetail)

        val parse = loginErrorNoticeMessage("禁漫接口返回空数据")
        assertEquals("禁漫接口返回空数据", parse.titleText)
        assertEquals(ErrorKind.PARSE_FAILED, parse.classification.kind)
        assertEquals(R.string.error_parse_title, parse.classification.titleRes)
        assertEquals(R.string.error_parse_reason, parse.classification.reasonRes)
        assertEquals("禁漫接口返回空数据", parse.classification.technicalDetail)

        // 未识别的技术文本：主文案回退分类标题 + 建议，原文仅在折叠详情。
        val timeout = loginErrorNoticeMessage("java.net.SocketTimeoutException: read timed out")
        assertNull(timeout.titleText)
        assertEquals(ErrorKind.TIMEOUT, timeout.classification.kind)
        assertEquals(R.string.error_timeout_title, timeout.classification.titleRes)
        assertEquals(R.string.error_check_network, timeout.classification.reasonRes)
        assertEquals("java.net.SocketTimeoutException: read timed out", timeout.classification.technicalDetail)

        val unknown = loginErrorNoticeMessage("HTTP 418")
        assertNull(unknown.titleText)
        assertEquals(ErrorKind.UNKNOWN, unknown.classification.kind)
        assertEquals(R.string.error_unknown_title, unknown.classification.titleRes)
        assertEquals("HTTP 418", unknown.classification.technicalDetail)

        // 空白原文兜底成「登录失败」，作为主文案并保留可展开详情。
        val blank = loginErrorNoticeMessage("   ")
        assertEquals("登录失败", blank.titleText)
        assertEquals(ErrorKind.AUTH_EXPIRED, blank.classification.kind)
        assertEquals("登录失败", blank.classification.technicalDetail)
    }

    @Test
    fun `E站封禁文本分类为限流并带等待秒数`() {
        val raw = "This IP address has been temporarily banned due to an excessive request rate. " +
            "The ban expires in 1 hour and 30 minutes"
        val result = localizedErrorNoticeMessage(raw)
        assertEquals(ErrorKind.RATE_LIMITED, result.classification.kind)
        assertEquals(5_400L, result.classification.retryAfterSeconds)
        assertNull(result.titleText)
        assertEquals(raw, result.classification.technicalDetail)
    }
}
