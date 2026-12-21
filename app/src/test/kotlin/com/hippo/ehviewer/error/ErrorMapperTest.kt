package com.hippo.ehviewer.error

import com.ehviewer.core.i18n.R
import com.ehviewer.core.source.SourceException
import com.hippo.ehviewer.client.exception.IpBannedException
import com.hippo.ehviewer.update.GITHUB_RATE_LIMIT_MESSAGE
import com.hippo.ehviewer.update.gitHubDownloadFailure
import com.hippo.ehviewer.update.gitHubRateLimitException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.EOFException
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.file.AccessDeniedException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** #30 错误分类/文案层：12 类 + 未知兜底、嵌套 cause、HTTP 状态、技术详情原文、普通文本不误判。 */
class ErrorMapperTest {

    @Test
    fun allKindsHaveHumanTitleReasonAndActions() {
        val cases = listOf(
            ErrorMapper.classify(UnknownHostException("api.example.com")) to ErrorKind.OFFLINE,
            ErrorMapper.classify(IOException("net::ERR_PROXY_CONNECTION_FAILED, ErrorCode=11")) to ErrorKind.PROXY_FAILURE,
            ErrorMapper.classify(SocketTimeoutException("timed out")) to ErrorKind.TIMEOUT,
            ErrorMapper.classify(SSLHandshakeException("connection closed")) to ErrorKind.CONNECTION_INTERRUPTED,
            ErrorMapper.classify(SourceException.Http(403, "https://example.com/a")) to ErrorKind.SOURCE_FORBIDDEN,
            ErrorMapper.classify(SourceException.Unauthorized()) to ErrorKind.AUTH_EXPIRED,
            ErrorMapper.classify(SourceException.Parse("bad html")) to ErrorKind.PARSE_FAILED,
            ErrorMapper.classify(IOException("cannot decode image"), ErrorContext.IMAGE) to ErrorKind.IMAGE_LOAD_FAILED,
            ErrorMapper.classify(SourceException.NotFound("gallery 1")) to ErrorKind.NOT_FOUND,
            ErrorMapper.classify(SourceException.RateLimited()) to ErrorKind.RATE_LIMITED,
            ErrorMapper.forKind(ErrorKind.DOWNLOAD_DIR_UNAVAILABLE) to ErrorKind.DOWNLOAD_DIR_UNAVAILABLE,
            ErrorMapper.classify(FileNotFoundException("/storage/emulated/0/Download/x/1.jpg")) to ErrorKind.LOCAL_FILE_MISSING,
            ErrorMapper.classify(IllegalStateException("boom")) to ErrorKind.UNKNOWN,
        )
        for ((result, expected) in cases) {
            assertEquals(expected, result.kind)
            assertTrue("$expected 必须有主文案", result.titleRes != 0)
            if (expected == ErrorKind.UNKNOWN) {
                assertNull("$expected 不应重复标题作为原因", result.reasonRes)
            } else {
                assertTrue("$expected 必须有原因/建议", result.reasonRes != 0)
            }
            assertTrue("$expected 必须有操作", result.actions.isNotEmpty())
        }
    }

    @Test
    fun tlsConnectionClosedIsConnectionInterruptedWithActionableReason() {
        val handshake = SSLHandshakeException("connection closed")
        val general = ErrorMapper.classify(handshake)
        assertEquals(ErrorKind.CONNECTION_INTERRUPTED, general.kind)
        assertEquals(R.string.error_connection_interrupted_title, general.titleRes)
        assertEquals(R.string.error_connection_interrupted_reason, general.reasonRes)
        assertEquals(listOf(ErrorAction.RETRY), general.actions)

        val update = ErrorMapper.classify(handshake, ErrorContext.UPDATE)
        assertEquals(ErrorKind.CONNECTION_INTERRUPTED, update.kind)
        assertEquals(R.string.error_connection_interrupted_title, update.titleRes)
        assertEquals(R.string.error_update_connection_reason, update.reasonRes)
        assertEquals(listOf(ErrorAction.RETRY), update.actions)

        val reset = ErrorMapper.classify(SSLException("Connection reset"))
        assertEquals(ErrorKind.CONNECTION_INTERRUPTED, reset.kind)
        val brokenPipe = ErrorMapper.classify(SSLException("Broken pipe"))
        assertEquals(ErrorKind.CONNECTION_INTERRUPTED, brokenPipe.kind)
        val eofCause = ErrorMapper.classify(IOException("wrapper", SSLException("Read error", EOFException())))
        assertEquals(ErrorKind.CONNECTION_INTERRUPTED, eofCause.kind)
        val wrapped = ErrorMapper.classify(IOException("unexpected end of stream", SSLHandshakeException("connection closed")))
        assertEquals(ErrorKind.CONNECTION_INTERRUPTED, wrapped.kind)
        val throughProxy = ErrorMapper.classify(
            IOException("Failed to connect to proxy 127.0.0.1:7890", SSLHandshakeException("connection closed")),
        )
        assertEquals(ErrorKind.PROXY_FAILURE, throughProxy.kind)

        val fromMessage = ErrorMapper.classifyMessage("javax.net.ssl.SSLHandshakeException: connection closed")
        assertEquals(ErrorKind.CONNECTION_INTERRUPTED, fromMessage.kind)
        assertEquals(
            R.string.error_update_connection_reason,
            ErrorMapper.classifyMessage("javax.net.ssl.SSLHandshakeException: connection closed", ErrorContext.UPDATE).reasonRes,
        )
    }

    @Test
    fun tlsCertificateFailuresAreNotConnectionInterrupted() {
        val trustAnchor = SSLHandshakeException(
            "java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.",
        )
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classify(trustAnchor).kind)
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classify(trustAnchor, ErrorContext.UPDATE).kind)

        val certCause = SSLHandshakeException("connection closed").apply {
            initCause(CertificateException("bad certificate"))
        }
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classify(certCause).kind)

        val peerUnverified = SSLHandshakeException("Hostname api.github.com not verified").apply {
            initCause(SSLPeerUnverifiedException("Hostname api.github.com not verified"))
        }
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classify(peerUnverified).kind)
        assertEquals(
            ErrorKind.UNKNOWN,
            ErrorMapper.classifyMessage(
                "javax.net.ssl.SSLHandshakeException: java.security.cert.CertPathValidatorException: " +
                    "Trust anchor for certification path not found.",
            ).kind,
        )
    }

    @Test
    fun unknownHasNoDuplicatedReasonLine() {
        val unknown = ErrorMapper.classify(IllegalStateException("boom"))
        assertEquals(ErrorKind.UNKNOWN, unknown.kind)
        assertEquals(R.string.error_unknown_title, unknown.titleRes)
        assertNull(unknown.reasonRes)
        assertNull(ErrorMapper.classifyHttp(500).reasonRes)
    }

    @Test
    fun offlineActionsAddViewDownloadsOnlyWhenRequested() {
        val plain = ErrorMapper.classify(UnknownHostException("host"))
        assertEquals(listOf(ErrorAction.RETRY), plain.actions)
        assertEquals(R.string.error_offline_title, plain.titleRes)
        assertEquals(R.string.error_check_network, plain.reasonRes)

        val withDownloads = ErrorMapper.classify(UnknownHostException("host"), hasOfflineDownloads = true)
        assertEquals(listOf(ErrorAction.RETRY, ErrorAction.VIEW_DOWNLOADS), withDownloads.actions)
    }

    @Test
    fun nestedCauseClassifiesSpecificLeafInsteadOfGenericWrapper() {
        val offline = IOException("wrapper", IllegalStateException("outer", UnknownHostException("host")))
        assertEquals(ErrorKind.OFFLINE, ErrorMapper.classify(offline).kind)

        val proxy = IOException("wrapper", IOException("Exception in CronetUrlRequest: net::ERR_PROXY_CONNECTION_FAILED"))
        assertEquals(ErrorKind.PROXY_FAILURE, ErrorMapper.classify(proxy).kind)

        val timeout = IOException("wrapper", HttpRequestTimeoutException("https://example.com", 5_000))
        assertEquals(ErrorKind.TIMEOUT, ErrorMapper.classify(timeout).kind)
    }

    @Test
    fun httpStatusesMapToExpectedKinds() {
        assertEquals(ErrorKind.AUTH_EXPIRED, ErrorMapper.classifyHttp(401).kind)
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, ErrorMapper.classifyHttp(403).kind)
        assertEquals(ErrorKind.NOT_FOUND, ErrorMapper.classifyHttp(404).kind)
        assertEquals(ErrorKind.RATE_LIMITED, ErrorMapper.classifyHttp(429).kind)
        assertEquals(R.string.error_rate_limit_title, ErrorMapper.classifyHttp(429).titleRes)
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classifyHttp(500).kind)
    }

    @Test
    fun updateRateLimitHasUpdateSpecificWording() {
        val update = ErrorMapper.classify(IOException(GITHUB_RATE_LIMIT_MESSAGE), ErrorContext.UPDATE)
        assertEquals(ErrorKind.RATE_LIMITED, update.kind)
        assertEquals(R.string.error_update_rate_limit_title, update.titleRes)
        assertEquals(listOf(ErrorAction.RETRY_LATER), update.actions)

        val ktor403 = ErrorMapper.classifyMessage("Client request invalid: 403 Forbidden", ErrorContext.UPDATE)
        assertEquals(ErrorKind.RATE_LIMITED, ktor403.kind)
        assertEquals(R.string.error_update_rate_limit_title, ktor403.titleRes)

        val general403 = ErrorMapper.classifyMessage("Client request invalid: 403 Forbidden")
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, general403.kind)
        assertEquals(R.string.error_forbidden_title, general403.titleRes)
    }

    @Test
    fun strictMessagesCoverHttpAndCronetButDoNotMisclassifyOrdinaryNumbers() {
        assertEquals(ErrorKind.AUTH_EXPIRED, ErrorMapper.classifyMessage("HTTP 401 Unauthorized").kind)
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, ErrorMapper.classifyMessage("HTTP 403 Forbidden").kind)
        assertEquals(ErrorKind.NOT_FOUND, ErrorMapper.classifyMessage("HTTP 404 Not Found").kind)
        assertEquals(ErrorKind.RATE_LIMITED, ErrorMapper.classifyMessage("HTTP 429 Too Many Requests").kind)
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, ErrorMapper.classifyMessage("403 Forbidden").kind)
        assertEquals(ErrorKind.RATE_LIMITED, ErrorMapper.classifyMessage("429 Too Many Requests").kind)
        assertEquals(
            ErrorKind.RATE_LIMITED,
            ErrorMapper.classifyMessage("403 Forbidden", ErrorContext.UPDATE).kind,
        )
        assertEquals(
            R.string.error_update_rate_limit_title,
            ErrorMapper.classifyMessage("403 Forbidden", ErrorContext.UPDATE).titleRes,
        )
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, ErrorMapper.classifyMessage("status code: 403").kind)
        assertEquals(ErrorKind.RATE_LIMITED, ErrorMapper.classifyMessage("API rate limits exceeded").kind)
        assertEquals(ErrorKind.RATE_LIMITED, ErrorMapper.classifyMessage("API rate-limit reached").kind)
        assertEquals(ErrorKind.RATE_LIMITED, ErrorMapper.classify(IOException("429 Too Many Requests")).kind)
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, ErrorMapper.classify(IOException("403 Forbidden")).kind)
        assertEquals(
            ErrorKind.OFFLINE,
            ErrorMapper.classifyMessage("Exception in CronetUrlRequest: net::ERR_INTERNET_DISCONNECTED, ErrorCode=2").kind,
        )
        assertEquals(
            ErrorKind.PROXY_FAILURE,
            ErrorMapper.classifyMessage("Exception in CronetUrlRequest: net::ERR_PROXY_CONNECTION_FAILED, ErrorCode=11").kind,
        )
        assertEquals(ErrorKind.OFFLINE, ErrorMapper.classifyMessage("java.net.UnknownHostException: e-hentai.org").kind)
        assertEquals(ErrorKind.TIMEOUT, ErrorMapper.classifyMessage("java.net.SocketTimeoutException: timeout").kind)

        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classifyMessage("下载列表里有 403 个条目").kind)
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classifyMessage("The code sample 429 is in chapter 12").kind)
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classifyMessage("The story has 401 pages and 403 comments").kind)
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classifyMessage("403 items in the list").kind)
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classifyMessage("429 galleries were skipped").kind)
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classifyMessage("").kind)
        assertEquals(ErrorKind.UNKNOWN, ErrorMapper.classifyMessage(null).kind)
    }

    @Test
    fun technicalDetailKeepsRawTextAndNeverBecomesTitle() {
        val raw = "Exception in CronetUrlRequest: net::ERR_PROXY_CONNECTION_FAILED, ErrorCode=11, http://127.0.0.1:7890"
        val fromMessage = ErrorMapper.classifyMessage(raw)
        assertEquals(ErrorKind.PROXY_FAILURE, fromMessage.kind)
        assertEquals(raw, fromMessage.technicalDetail)
        assertEquals(R.string.error_proxy_title, fromMessage.titleRes)

        val exception = IOException("Exception in CronetUrlRequest: net::ERR_INTERNET_DISCONNECTED, ErrorCode=2")
        val fromThrowable = ErrorMapper.classify(exception)
        val detail = fromThrowable.technicalDetail
        assertNotNull(detail)
        assertTrue(detail.orEmpty().contains("net::ERR_INTERNET_DISCONNECTED"))
        assertTrue(detail.orEmpty().contains("IOException"))
        assertEquals(R.string.error_offline_title, fromThrowable.titleRes)

        val httpDetail = "GET https://example.com/api -> 403 (secret-token)"
        val fromHttp = ErrorMapper.classifyHttp(403, technicalDetail = httpDetail)
        assertEquals(httpDetail, fromHttp.technicalDetail)
        assertEquals(ErrorKind.SOURCE_FORBIDDEN, fromHttp.kind)

        assertNull(ErrorMapper.classify(null).technicalDetail)
    }

    @Test
    fun specificContextsCoverImageAndDownloadDirectory() {
        val image = ErrorMapper.classify(IOException("decode failed"), ErrorContext.IMAGE, technicalDetail = "raw decode data")
        assertEquals(ErrorKind.IMAGE_LOAD_FAILED, image.kind)
        assertEquals(R.string.error_image_title, image.titleRes)
        assertEquals(listOf(ErrorAction.RETRY_CURRENT_PAGE, ErrorAction.NEXT_PAGE), image.actions)
        assertEquals("raw decode data", image.technicalDetail)

        val denied = ErrorMapper.classify(AccessDeniedException("/storage/Download"), ErrorContext.DOWNLOAD)
        assertEquals(ErrorKind.DOWNLOAD_DIR_UNAVAILABLE, denied.kind)
        assertEquals(listOf(ErrorAction.RESELECT_DOWNLOAD_DIR), denied.actions)
    }

    @Test
    fun downloadContextMapsPermissionDeniedFileNotFoundToDownloadDirUnavailable() {
        val eacces = FileNotFoundException(
            "/storage/emulated/0/Download/foo.jpg: open failed: EACCES (Permission denied)",
        )
        val download = ErrorMapper.classify(eacces, ErrorContext.DOWNLOAD)
        assertEquals(ErrorKind.DOWNLOAD_DIR_UNAVAILABLE, download.kind)
        assertEquals(R.string.error_download_dir_title, download.titleRes)
        assertEquals(listOf(ErrorAction.RESELECT_DOWNLOAD_DIR), download.actions)

        // 同一异常在非下载上下文仍表示文件缺失；普通文件缺失（无权限标记）不受影响。
        assertEquals(ErrorKind.LOCAL_FILE_MISSING, ErrorMapper.classify(eacces).kind)
        assertEquals(
            ErrorKind.LOCAL_FILE_MISSING,
            ErrorMapper.classify(FileNotFoundException("/storage/emulated/0/Download/foo.jpg"), ErrorContext.DOWNLOAD).kind,
        )

        val messagePath = "java.io.FileNotFoundException: /storage/emulated/0/Download/foo.jpg: " +
            "open failed: EACCES (Permission denied)"
        assertEquals(
            ErrorKind.DOWNLOAD_DIR_UNAVAILABLE,
            ErrorMapper.classifyMessage(messagePath, ErrorContext.DOWNLOAD).kind,
        )
        assertEquals(ErrorKind.LOCAL_FILE_MISSING, ErrorMapper.classifyMessage(messagePath).kind)
        assertEquals(
            ErrorKind.DOWNLOAD_DIR_UNAVAILABLE,
            ErrorMapper.classifyMessage(
                "java.io.FileNotFoundException: /storage/emulated/0/Download/foo.jpg: open failed: Permission denied",
                ErrorContext.DOWNLOAD,
            ).kind,
        )
    }

    @Test
    fun authParseNotFoundAndLocalFileActionsMatchDesignTable() {
        assertEquals(listOf(ErrorAction.LOGIN), ErrorMapper.classifyHttp(401).actions)
        assertEquals(listOf(ErrorAction.RETRY, ErrorAction.BACK), ErrorMapper.classify(SourceException.Parse("x")).actions)
        assertEquals(
            listOf(ErrorAction.SWITCH_SOURCE, ErrorAction.BACK),
            ErrorMapper.classifyHttp(404).actions,
        )
        assertEquals(listOf(ErrorAction.REDOWNLOAD), ErrorMapper.classify(FileNotFoundException("x")).actions)
    }

    @Test
    fun actionLabelsPointToNonZeroResources() {
        for (action in ErrorAction.entries) {
            assertTrue("${action.name} 缺动作文案", action.labelRes != 0)
        }
        assertEquals(R.string.action_retry, ErrorAction.RETRY.labelRes)
        assertEquals(R.string.error_action_reload, ErrorAction.RELOAD.labelRes)
        assertEquals(R.string.error_action_login, ErrorAction.LOGIN.labelRes)
    }

    @Test
    fun connectExceptionIsProxyOnlyWhenMessagePointsAtProxy() {
        assertEquals(ErrorKind.OFFLINE, ErrorMapper.classify(ConnectException("Connection refused")).kind)
        assertEquals(
            ErrorKind.PROXY_FAILURE,
            ErrorMapper.classify(ConnectException("Failed to connect to proxy 127.0.0.1:7890")).kind,
        )
    }

    @Test
    fun rateLimitedCarriesRetrySecondsFromExceptionChain() {
        val direct = ErrorMapper.classify(SourceException.RateLimited(120))
        assertEquals(ErrorKind.RATE_LIMITED, direct.kind)
        assertEquals(120L, direct.retryAfterSeconds)
        assertNull(ErrorMapper.classify(SourceException.RateLimited()).retryAfterSeconds)
        assertEquals(0L, ErrorMapper.classify(SourceException.RateLimited(0)).retryAfterSeconds)

        val wrapped = ErrorMapper.classify(IOException("wrapper", SourceException.RateLimited(90)))
        assertEquals(ErrorKind.RATE_LIMITED, wrapped.kind)
        assertEquals(90L, wrapped.retryAfterSeconds)

        val provider = ErrorMapper.classify(HttpRateLimitException(33L, "HTTP 429"))
        assertEquals(ErrorKind.RATE_LIMITED, provider.kind)
        assertEquals(33L, provider.retryAfterSeconds)
    }

    @Test
    fun updateDownloadRateLimitKeepsHeaderSecondsThroughErrorMapper() {
        val now = 1_700_000_000L
        val withHeader = ErrorMapper.classify(
            gitHubDownloadFailure(429, "6", null, now),
            ErrorContext.UPDATE,
        )
        assertEquals(ErrorKind.RATE_LIMITED, withHeader.kind)
        assertEquals(6L, withHeader.retryAfterSeconds)
        assertEquals(R.string.error_update_rate_limit_title, withHeader.titleRes)
        assertEquals(listOf(ErrorAction.RETRY_LATER), withHeader.actions)

        val noHeader = ErrorMapper.classify(
            gitHubDownloadFailure(403, null, null, now),
            ErrorContext.UPDATE,
        )
        assertEquals(ErrorKind.RATE_LIMITED, noHeader.kind)
        assertNull(noHeader.retryAfterSeconds)

        val server = ErrorMapper.classify(
            gitHubDownloadFailure(500, "6", null, now),
            ErrorContext.UPDATE,
        )
        assertTrue(server.kind != ErrorKind.RATE_LIMITED)
        assertNull(server.retryAfterSeconds)
    }

    @Test
    fun ehentaiBanTextIsRateLimitedWithParsedWaitSeconds() {
        val ban = IpBannedException(
            "This IP address has been temporarily banned due to an excessive request rate. " +
                "The ban expires in 14 hours and 8 minutes",
        )
        val classification = ErrorMapper.classify(ban)
        assertEquals(ErrorKind.RATE_LIMITED, classification.kind)
        assertEquals(50_880L, classification.retryAfterSeconds)
        assertTrue(classification.actions.contains(ErrorAction.RETRY_LATER))

        val noDuration = ErrorMapper.classify(IpBannedException("This IP address has been temporarily banned."))
        assertEquals(ErrorKind.RATE_LIMITED, noDuration.kind)
        assertNull(noDuration.retryAfterSeconds)

        val fromMessage = ErrorMapper.classifyMessage("The ban expires in 12 hours and 59 minutes")
        assertEquals(ErrorKind.RATE_LIMITED, fromMessage.kind)
        assertEquals(46_740L, fromMessage.retryAfterSeconds)

        val localizedBan = ErrorMapper.classifyMessage("IP 被封禁")
        assertEquals(ErrorKind.RATE_LIMITED, localizedBan.kind)
        assertNull(localizedBan.retryAfterSeconds)

        val unrelated = ErrorMapper.classifyMessage("429 galleries were skipped")
        assertEquals(ErrorKind.UNKNOWN, unrelated.kind)
        assertNull(unrelated.retryAfterSeconds)
    }

    @Test
    fun updateRateLimitCarriesGitHubHeaderSeconds() {
        val withHeader = ErrorMapper.classify(
            gitHubRateLimitException(403, "45", null, 1_700_000_000L)!!,
            ErrorContext.UPDATE,
        )
        assertEquals(ErrorKind.RATE_LIMITED, withHeader.kind)
        assertEquals(R.string.error_update_rate_limit_title, withHeader.titleRes)
        assertEquals(45L, withHeader.retryAfterSeconds)
        assertEquals(listOf(ErrorAction.RETRY_LATER), withHeader.actions)

        val noHeader = ErrorMapper.classify(
            gitHubRateLimitException(429, null, null, 1_700_000_000L)!!,
            ErrorContext.UPDATE,
        )
        assertEquals(ErrorKind.RATE_LIMITED, noHeader.kind)
        assertNull(noHeader.retryAfterSeconds)
    }
}
