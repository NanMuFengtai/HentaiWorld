package com.hippo.ehviewer.error

import androidx.annotation.StringRes
import com.ehviewer.core.i18n.R
import com.ehviewer.core.source.RateLimit
import com.ehviewer.core.source.RetryAfterProvider
import com.ehviewer.core.source.SourceException
import com.hippo.ehviewer.client.exception.IpBannedException
import com.hippo.ehviewer.update.GITHUB_RATE_LIMIT_MESSAGE
import com.hippo.ehviewer.update.isRateLimitMessage
import com.hippo.ehviewer.util.LowSpeedException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import java.io.EOFException
import java.io.FileNotFoundException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.PortUnreachableException
import java.net.SocketException
import java.net.UnknownHostException
import java.nio.file.AccessDeniedException
import java.nio.file.NoSuchFileException
import java.security.cert.CertPathBuilderException
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlinx.serialization.SerializationException

/**
 * 统一的错误类别（#30 错误提示）。
 *
 * 主界面只给 [ErrorClassification.titleRes]（人话标题），原始异常/URL/IP/端口/Cronet
 * 错误码等技术细节只放进折叠的「错误详情」。
 */
enum class ErrorKind {
    /** 断网、DNS 失败、网络不可达。 */
    OFFLINE,

    /** 代理连接/认证失败，或明确指向代理的网络错误。 */
    PROXY_FAILURE,

    /** 请求超时、响应太慢。 */
    TIMEOUT,

    /** TLS 握手或连接在传输中被网络/对端中断（connection closed、reset、EOF 等）。 */
    CONNECTION_INTERRUPTED,

    /** 来源返回 403/拒绝访问（更新通道限流见 [RATE_LIMITED]）。 */
    SOURCE_FORBIDDEN,

    /** 401/登录态失效。 */
    AUTH_EXPIRED,

    /** 页面/JSON/索引解析失败，或内容损坏。 */
    PARSE_FAILED,

    /** 图片下载/解码失败（图片场景）。 */
    IMAGE_LOAD_FAILED,

    /** 404/条目确实不存在。 */
    NOT_FOUND,

    /** 429 / 更新通道 403 / 源限流，稍后再试。 */
    RATE_LIMITED,

    /** 下载目录不存在、不可写或没有权限。 */
    DOWNLOAD_DIR_UNAVAILABLE,

    /** 本地文件被删/找不到，需要重新下载。 */
    LOCAL_FILE_MISSING,

    /** 认不出来或没有可靠信号，落到通用兜底。 */
    UNKNOWN,
}

/** 错误场景：同一个异常在不同场景下的标题/操作不同（例如图片失败、更新限流）。 */
enum class ErrorContext {
    GENERAL,
    UPDATE,
    IMAGE,
    DOWNLOAD,
}

/** 分类后可给 UI 的操作；文案见 [ErrorAction.labelRes]。 */
enum class ErrorAction(@StringRes val labelRes: Int) {
    RETRY(R.string.action_retry),
    RELOAD(R.string.error_action_reload),
    LOGIN(R.string.error_action_login),
    VIEW_DOWNLOADS(R.string.error_action_view_downloads),
    SWITCH_SOURCE(R.string.error_action_switch_source),
    BACK(R.string.error_action_back),
    RETRY_CURRENT_PAGE(R.string.error_action_retry_current_page),
    NEXT_PAGE(R.string.error_action_next_page),
    REDOWNLOAD(R.string.error_action_redownload),
    RESELECT_DOWNLOAD_DIR(R.string.error_action_reselect_dir),
    RETRY_LATER(R.string.error_action_retry_later),
}

/**
 * 一条可展示的错误分类结果。
 *
 * @property titleRes 主文案（人话标题；UI 用 `stringResource(titleRes)`）
 * @property reasonRes 可选的第二行原因/建议（如「检查网络连接后再试」）
 * @property actions 建议显示的操作（48dp 按钮；顺序即建议顺序）
 * @property technicalDetail 原始异常栈/错误信息原文，只给折叠的「错误详情」和复制按钮
 * @property retryAfterSeconds 限流时服务端给出的等待秒数；未知或非限流类别为 null
 */
data class ErrorClassification(
    val kind: ErrorKind,
    @StringRes val titleRes: Int,
    @StringRes val reasonRes: Int?,
    val actions: List<ErrorAction>,
    val technicalDetail: String?,
    val retryAfterSeconds: Long? = null,
)

/**
 * 错误分类/文案映射（纯函数，不读 [android.content.Context]）。
 *
 * 判定顺序：可靠异常类型 / HTTP 状态码 → 少量严格的文本信号（Cronet `ERR_*` 标记、
 * 以 `HTTP 403` 开头的错误等）→ 未知兜底。普通消息里碰巧出现 403/429 数字不会被
 * 当成错误；无法判断时保留详情并返回 [ErrorKind.UNKNOWN]。
 */
object ErrorMapper {
    private val strictHttpStatus = listOf(
        Regex("""\bHTTP(?:\s+status)?\s+(\d{3})\b""", RegexOption.IGNORE_CASE),
        Regex("""\bClient request invalid:\s*(\d{3})\b""", RegexOption.IGNORE_CASE),
        Regex("""\bGitHub(?:\s+HTTP)?\s+(\d{3})\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:status(?:\s+code)?|error code)\s*[:=]\s*(\d{3})\b""", RegexOption.IGNORE_CASE),
        Regex(
            """\b(\d{3})\s+(?:Unauthorized|Forbidden|Not\s+Found|Request\s+Timeout|Too\s+Many\s+Requests)\b""",
            RegexOption.IGNORE_CASE,
        ),
    )
    private val errorCodeToken = Regex("""\bERR_[A-Z0-9_]+\b""")
    private val storagePermissionError = Regex("""\b(?:EACCES|EPERM)\b|Permission denied""", RegexOption.IGNORE_CASE)
    private val proxyWord = Regex("""\bproxy\b""", RegexOption.IGNORE_CASE)
    private val tlsInterruptedMessage = Regex(
        """connection\s+closed|connection\s+reset|reset\s+by\s+peer|closed\s+by\s+peer|broken\s+pipe|""" +
            """unexpected\s+end(?:\s+of\s+(?:stream|input|file))?|unexpected\s+eof|\bEOF\b|stream\s+was\s+reset""",
        RegexOption.IGNORE_CASE,
    )
    private val certificateFailureMessage = Regex(
        """Trust\s+anchor\s+for\s+certification\s+path\s+not\s+found|certification\s+path|""" +
            """\bCertificateException\b|\bCertPathValidatorException\b|\bCertPathBuilderException\b|""" +
            """\bSSLPeerUnverifiedException\b|\bHostname\b.*\bnot\s+verified|""" +
            """certificate\s+(?:expired|not\s+yet\s+valid)|unable\s+to\s+find\s+valid\s+certification\s+path""",
        RegexOption.IGNORE_CASE,
    )
    private val tlsExceptionMarker = Regex("""SSLHandshakeException|SSLException|javax\.net\.ssl\.SSL""")

    private val proxyErrorTokens = setOf(
        "ERR_PROXY_CONNECTION_FAILED",
        "ERR_PROXY_AUTH_UNSUPPORTED",
        "ERR_PROXY_AUTH_REQUESTED",
        "ERR_TUNNEL_CONNECTION_FAILED",
        "ERR_MANDATORY_PROXY_CONFIGURATION_FAILED",
    )
    private val offlineErrorTokens = setOf(
        "ERR_INTERNET_DISCONNECTED",
        "ERR_NAME_NOT_RESOLVED",
        "ERR_ADDRESS_UNREACHABLE",
        "ERR_NETWORK_ACCESS_DENIED",
        "ERR_NETWORK_IO_SUSPENDED",
        "ERR_CONNECTION_REFUSED",
        "ERR_CONNECTION_RESET",
        "ERR_CONNECTION_CLOSED",
        "ERR_CONNECTION_ABORTED",
        "ERR_CONNECTION_FAILED",
        "ERR_EMPTY_RESPONSE",
        "ERR_NETWORK_CHANGED",
        "ERR_SOCKET_NOT_CONNECTED",
    )
    private val timeoutErrorTokens = setOf(
        "ERR_TIMED_OUT",
        "ERR_CONNECTION_TIMED_OUT",
    )
    private val parseErrorTokens = setOf(
        "ERR_CONTENT_DECODING_FAILED",
        "ERR_INVALID_HTTP_RESPONSE",
        "ERR_RESPONSE_HEADERS_TRUNCATED",
        "ERR_HTTP2_PROTOCOL_ERROR",
    )
    private val forbiddenErrorTokens = setOf(
        "ERR_BLOCKED_BY_RESPONSE",
        "ERR_BLOCKED_BY_CLIENT",
    )

    /**
     * 对异常分类；遍历整个 cause 链（带环保护），外层笼统包装不遮挡内层更具体的原因。
     * 纯函数，供列表/详情/阅读器/下载/搜索/更新统一调用。
     */
    fun classify(
        throwable: Throwable?,
        context: ErrorContext = ErrorContext.GENERAL,
        hasOfflineDownloads: Boolean = false,
        technicalDetail: String? = null,
    ): ErrorClassification {
        val detail = technicalDetail ?: throwable?.stackTraceToString()?.trimEnd()
        if (context == ErrorContext.IMAGE) {
            return build(ErrorKind.IMAGE_LOAD_FAILED, context, hasOfflineDownloads, detail)
        }
        if (throwable == null) {
            return build(ErrorKind.UNKNOWN, context, hasOfflineDownloads, detail)
        }
        val retryAfterSeconds = retryAfterSecondsOf(throwable)
        // 证书校验失败（Trust anchor / CertificateException / SSLPeerUnverifiedException 等）
        // 不是连接被中断，保持未知兜底；必须在遍历 cause 前先排除，避免外层 SSLException 被误判。
        if (chainHasCertificateFailure(throwable)) {
            return build(ErrorKind.UNKNOWN, context, hasOfflineDownloads, detail, retryAfterSeconds)
        }
        if (chainHasTlsInterruption(throwable)) {
            return build(ErrorKind.CONNECTION_INTERRUPTED, context, hasOfflineDownloads, detail, retryAfterSeconds)
        }
        val seen = HashSet<Throwable>()
        var current: Throwable? = throwable
        var networkFallback = false
        while (current != null && seen.add(current)) {
            val message = current.message.orEmpty()
            if (context == ErrorContext.UPDATE && isRateLimitMessage(message)) {
                return build(ErrorKind.RATE_LIMITED, context, hasOfflineDownloads, detail, retryAfterSeconds)
            }
            statusOf(current)?.let { status ->
                httpKind(status, context)?.let { kind ->
                    return build(kind, context, hasOfflineDownloads, detail, retryAfterSeconds)
                }
            }
            kindOfType(current, context)?.let { kind ->
                return build(kind, context, hasOfflineDownloads, detail, retryAfterSeconds)
            }
            kindOfStrictMessage(message, context)?.let { kind ->
                return build(kind, context, hasOfflineDownloads, detail, retryAfterSeconds)
            }
            if (current is SourceException.Network) networkFallback = true
            current = current.cause
        }
        if (networkFallback) {
            return build(ErrorKind.OFFLINE, context, hasOfflineDownloads, detail, retryAfterSeconds)
        }
        return build(ErrorKind.UNKNOWN, context, hasOfflineDownloads, detail, retryAfterSeconds)
    }

    /** 只有错误字符串（旧状态/日志摘要）时的保守分类；不认识的普通文本落 Unknown。 */
    fun classifyMessage(
        raw: String?,
        context: ErrorContext = ErrorContext.GENERAL,
        hasOfflineDownloads: Boolean = false,
    ): ErrorClassification {
        val detail = raw?.takeIf { it.isNotBlank() }
        if (context == ErrorContext.IMAGE) {
            return build(ErrorKind.IMAGE_LOAD_FAILED, context, hasOfflineDownloads, detail)
        }
        if (raw.isNullOrBlank()) {
            return build(ErrorKind.UNKNOWN, context, hasOfflineDownloads, null)
        }
        val message = raw.trim()
        val retryAfterSeconds = RateLimit.parseEhentaiBanSeconds(message)
        if (RateLimit.isEhentaiBanMessage(message)) {
            return build(ErrorKind.RATE_LIMITED, context, hasOfflineDownloads, detail, retryAfterSeconds)
        }
        if (context == ErrorContext.UPDATE && (isRateLimitMessage(message) || message == GITHUB_RATE_LIMIT_MESSAGE)) {
            return build(ErrorKind.RATE_LIMITED, context, hasOfflineDownloads, detail, retryAfterSeconds)
        }
        strictStatusOf(message)?.let { status ->
            httpKind(status, context)?.let { kind ->
                return build(kind, context, hasOfflineDownloads, detail, retryAfterSeconds)
            }
        }
        kindOfStrictMessage(message, context)?.let { kind ->
            return build(kind, context, hasOfflineDownloads, detail, retryAfterSeconds)
        }
        return build(ErrorKind.UNKNOWN, context, hasOfflineDownloads, detail, retryAfterSeconds)
    }

    /** 已知 HTTP 状态码（例如接口返回 403 但只有状态、没有异常对象）时的分类。 */
    fun classifyHttp(
        status: Int,
        context: ErrorContext = ErrorContext.GENERAL,
        hasOfflineDownloads: Boolean = false,
        technicalDetail: String? = null,
    ): ErrorClassification {
        val kind = httpKind(status, context) ?: ErrorKind.UNKNOWN
        return build(kind, context, hasOfflineDownloads, technicalDetail ?: "HTTP $status")
    }

    /** 调用方已经知道具体类别时（如下载目录不可写、图片解码失败）直接构建文案。 */
    fun forKind(
        kind: ErrorKind,
        context: ErrorContext = ErrorContext.GENERAL,
        hasOfflineDownloads: Boolean = false,
        technicalDetail: String? = null,
    ): ErrorClassification = build(kind, context, hasOfflineDownloads, technicalDetail)

    private fun build(
        kind: ErrorKind,
        context: ErrorContext,
        hasOfflineDownloads: Boolean,
        technicalDetail: String?,
        retryAfterSeconds: Long? = null,
    ): ErrorClassification = ErrorClassification(
        kind = kind,
        titleRes = when (kind) {
            ErrorKind.OFFLINE -> R.string.error_offline_title
            ErrorKind.PROXY_FAILURE -> R.string.error_proxy_title
            ErrorKind.TIMEOUT -> R.string.error_timeout_title
            ErrorKind.CONNECTION_INTERRUPTED -> R.string.error_connection_interrupted_title
            ErrorKind.SOURCE_FORBIDDEN -> R.string.error_forbidden_title
            ErrorKind.AUTH_EXPIRED -> R.string.error_auth_title
            ErrorKind.PARSE_FAILED -> R.string.error_parse_title
            ErrorKind.IMAGE_LOAD_FAILED -> R.string.error_image_title
            ErrorKind.NOT_FOUND -> R.string.error_not_found_title
            ErrorKind.RATE_LIMITED -> if (context == ErrorContext.UPDATE) {
                R.string.error_update_rate_limit_title
            } else {
                R.string.error_rate_limit_title
            }
            ErrorKind.DOWNLOAD_DIR_UNAVAILABLE -> R.string.error_download_dir_title
            ErrorKind.LOCAL_FILE_MISSING -> R.string.error_local_file_missing_title
            ErrorKind.UNKNOWN -> R.string.error_unknown_title
        },
        reasonRes = when (kind) {
            ErrorKind.OFFLINE, ErrorKind.TIMEOUT, ErrorKind.IMAGE_LOAD_FAILED -> R.string.error_check_network
            ErrorKind.PROXY_FAILURE -> R.string.error_proxy_reason
            ErrorKind.CONNECTION_INTERRUPTED -> if (context == ErrorContext.UPDATE) {
                R.string.error_update_connection_reason
            } else {
                R.string.error_connection_interrupted_reason
            }
            ErrorKind.SOURCE_FORBIDDEN -> R.string.error_forbidden_reason
            ErrorKind.AUTH_EXPIRED -> R.string.error_auth_reason
            ErrorKind.PARSE_FAILED -> R.string.error_parse_reason
            ErrorKind.NOT_FOUND -> R.string.error_not_found_reason
            ErrorKind.RATE_LIMITED -> R.string.error_rate_limit_reason
            ErrorKind.DOWNLOAD_DIR_UNAVAILABLE -> R.string.error_download_dir_reason
            ErrorKind.LOCAL_FILE_MISSING -> R.string.error_local_file_reason
            ErrorKind.UNKNOWN -> null
        },
        actions = when (kind) {
            ErrorKind.OFFLINE -> if (hasOfflineDownloads) {
                listOf(ErrorAction.RETRY, ErrorAction.VIEW_DOWNLOADS)
            } else {
                listOf(ErrorAction.RETRY)
            }
            ErrorKind.PROXY_FAILURE, ErrorKind.TIMEOUT, ErrorKind.CONNECTION_INTERRUPTED,
            ErrorKind.SOURCE_FORBIDDEN, ErrorKind.UNKNOWN,
            ->
                listOf(ErrorAction.RETRY)
            ErrorKind.AUTH_EXPIRED -> listOf(ErrorAction.LOGIN)
            ErrorKind.PARSE_FAILED -> listOf(ErrorAction.RETRY, ErrorAction.BACK)
            ErrorKind.IMAGE_LOAD_FAILED -> listOf(ErrorAction.RETRY_CURRENT_PAGE, ErrorAction.NEXT_PAGE)
            ErrorKind.NOT_FOUND -> listOf(ErrorAction.SWITCH_SOURCE, ErrorAction.BACK)
            ErrorKind.RATE_LIMITED -> listOf(ErrorAction.RETRY_LATER)
            ErrorKind.DOWNLOAD_DIR_UNAVAILABLE -> listOf(ErrorAction.RESELECT_DOWNLOAD_DIR)
            ErrorKind.LOCAL_FILE_MISSING -> listOf(ErrorAction.REDOWNLOAD)
        },
        technicalDetail = technicalDetail?.takeIf { it.isNotBlank() },
        retryAfterSeconds = retryAfterSeconds?.takeIf { kind == ErrorKind.RATE_LIMITED }?.coerceAtLeast(0L),
    )

    private fun statusOf(error: Throwable): Int? = when (error) {
        is SourceException.Http -> error.status
        is ResponseException -> error.response.status.value
        else -> null
    }

    private fun strictStatusOf(message: String): Int? {
        for (pattern in strictHttpStatus) {
            pattern.find(message)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        }
        return null
    }

    private fun httpKind(status: Int, context: ErrorContext): ErrorKind? = when (status) {
        401 -> ErrorKind.AUTH_EXPIRED
        403 -> if (context == ErrorContext.UPDATE) ErrorKind.RATE_LIMITED else ErrorKind.SOURCE_FORBIDDEN
        404 -> ErrorKind.NOT_FOUND
        408 -> ErrorKind.TIMEOUT
        429 -> ErrorKind.RATE_LIMITED
        else -> null
    }

    private fun kindOfType(error: Throwable, context: ErrorContext): ErrorKind? = when (error) {
        is IpBannedException -> ErrorKind.RATE_LIMITED
        is SourceException.RateLimited -> ErrorKind.RATE_LIMITED
        is SourceException.Unauthorized -> ErrorKind.AUTH_EXPIRED
        is SourceException.NotFound -> ErrorKind.NOT_FOUND
        is SourceException.Parse -> ErrorKind.PARSE_FAILED
        is SerializationException -> ErrorKind.PARSE_FAILED
        is HttpRequestTimeoutException,
        is ConnectTimeoutException,
        is SocketTimeoutException,
        is java.net.SocketTimeoutException,
        is TimeoutException,
        is LowSpeedException,
        -> ErrorKind.TIMEOUT
        is UnknownHostException, is NoRouteToHostException, is PortUnreachableException -> ErrorKind.OFFLINE
        is ConnectException -> if (hasProxyMarker(error.message)) ErrorKind.PROXY_FAILURE else ErrorKind.OFFLINE
        is SocketException -> ErrorKind.OFFLINE
        is NoSuchFileException -> fileMissingKind(error.message, context)
        is FileNotFoundException -> fileMissingKind(error.message, context)
        is AccessDeniedException -> if (context == ErrorContext.DOWNLOAD) ErrorKind.DOWNLOAD_DIR_UNAVAILABLE else null
        is SecurityException -> if (context == ErrorContext.DOWNLOAD) ErrorKind.DOWNLOAD_DIR_UNAVAILABLE else null
        else -> null
    }

    private fun kindOfStrictMessage(message: String, context: ErrorContext): ErrorKind? {
        val text = message.trim()
        if (text.isEmpty()) return null
        if (RateLimit.isEhentaiBanMessage(text)) return ErrorKind.RATE_LIMITED
        if (text == GITHUB_RATE_LIMIT_MESSAGE) return ErrorKind.RATE_LIMITED
        strictStatusOf(text)?.let { status -> httpKind(status, context)?.let { return it } }
        for (match in errorCodeToken.findAll(text)) {
            kindFromErrorToken(match.value)?.let { return it }
        }
        if (hasProxyMarker(text)) return ErrorKind.PROXY_FAILURE
        if (text.startsWith("java.net.UnknownHostException") ||
            text.startsWith("java.net.NoRouteToHostException") ||
            text.startsWith("java.net.ConnectException")
        ) {
            return ErrorKind.OFFLINE
        }
        if (text.startsWith("java.net.SocketTimeoutException") ||
            text.startsWith("java.net.http.HttpTimeoutException") ||
            text.startsWith("io.ktor.client.plugins.HttpRequestTimeoutException") ||
            text.startsWith("io.ktor.client.network.sockets.ConnectTimeoutException") ||
            text.startsWith("io.ktor.client.network.sockets.SocketTimeoutException")
        ) {
            return ErrorKind.TIMEOUT
        }
        val tlsInterruptedText = tlsExceptionMarker.containsMatchIn(text) &&
            tlsInterruptedMessage.containsMatchIn(text)
        if (tlsInterruptedText && !certificateFailureMessage.containsMatchIn(text)) {
            return ErrorKind.CONNECTION_INTERRUPTED
        }
        val isFileMissingText = text.startsWith("java.nio.file.NoSuchFileException") ||
            text.startsWith("java.io.FileNotFoundException")
        if (isFileMissingText) {
            return fileMissingKind(text, context)
        }
        if (text.startsWith("java.nio.file.AccessDeniedException") && context == ErrorContext.DOWNLOAD) {
            return ErrorKind.DOWNLOAD_DIR_UNAVAILABLE
        }
        if (text == GITHUB_RATE_LIMIT_MESSAGE || isRateLimitMessage(text)) {
            return ErrorKind.RATE_LIMITED
        }
        return null
    }

    /** 从异常链里取已解析好的等待秒数（优先）或 E-Hentai ban 文本里的时长。 */
    private fun retryAfterSecondsOf(start: Throwable): Long? {
        val seen = HashSet<Throwable>()
        var current: Throwable? = start
        var fromText: Long? = null
        while (current != null && seen.add(current)) {
            val direct = when (current) {
                is SourceException.RateLimited -> current.retryAfterSeconds
                is RetryAfterProvider -> current.retryAfterSeconds
                else -> null
            }
            if (direct != null) return direct.coerceAtLeast(0L)
            if (fromText == null) fromText = RateLimit.parseEhentaiBanSeconds(current.message)
            current = current.cause
        }
        return fromText
    }

    private fun fileMissingKind(message: String?, context: ErrorContext): ErrorKind = if (context == ErrorContext.DOWNLOAD && hasStoragePermissionMarker(message)) {
        ErrorKind.DOWNLOAD_DIR_UNAVAILABLE
    } else {
        ErrorKind.LOCAL_FILE_MISSING
    }

    private fun hasStoragePermissionMarker(message: String?): Boolean = message != null && storagePermissionError.containsMatchIn(message)

    private fun kindFromErrorToken(token: String): ErrorKind? {
        val code = token.uppercase()
        return when {
            code in proxyErrorTokens -> ErrorKind.PROXY_FAILURE
            code in timeoutErrorTokens -> ErrorKind.TIMEOUT
            code in offlineErrorTokens -> ErrorKind.OFFLINE
            code in parseErrorTokens -> ErrorKind.PARSE_FAILED
            code in forbiddenErrorTokens -> ErrorKind.SOURCE_FORBIDDEN
            else -> null
        }
    }

    private fun hasProxyMarker(message: String?): Boolean {
        val text = message.orEmpty()
        if (text.isBlank()) return false
        if (text.contains("ERR_PROXY_", ignoreCase = true) ||
            text.contains("ERR_TUNNEL_CONNECTION_FAILED", ignoreCase = true) ||
            text.contains("ERR_MANDATORY_PROXY_CONFIGURATION_FAILED", ignoreCase = true)
        ) {
            return true
        }
        return proxyWord.containsMatchIn(text)
    }

    /** 证书校验失败只看明确类型/文案，避免把普通的连接被中断归到证书问题。 */
    private fun isCertificateFailure(error: Throwable): Boolean = error is CertificateException ||
        error is CertPathValidatorException ||
        error is CertPathBuilderException ||
        error is SSLPeerUnverifiedException ||
        certificateFailureMessage.containsMatchIn(error.message.orEmpty())

    private fun chainHasCertificateFailure(start: Throwable): Boolean {
        val seen = HashSet<Throwable>()
        var current: Throwable? = start
        while (current != null && seen.add(current)) {
            if (isCertificateFailure(current)) return true
            current = current.cause
        }
        return false
    }

    /**
     * okhttp/Conscrypt 会包装异常：只有 cause 链里确有 SSLException/SSLHandshakeException，
     * 且链上某层 message 或 EOFException 明确是连接被中断时才算，不看普通 IO 异常。
     */
    private fun chainHasTlsInterruption(start: Throwable): Boolean {
        val seen = HashSet<Throwable>()
        var current: Throwable? = start
        var hasTlsException = false
        var hasInterruptionMarker = false
        var hasProxyMarker = false
        while (current != null && seen.add(current)) {
            if (current is SSLException) hasTlsException = true
            if (current is EOFException) hasInterruptionMarker = true
            if (tlsInterruptedMessage.containsMatchIn(current.message.orEmpty())) hasInterruptionMarker = true
            if (hasProxyMarker(current.message)) hasProxyMarker = true
            current = current.cause
        }
        // 明确指向代理的错误继续走 PROXY_FAILURE，提示检查代理设置更贴切。
        return hasTlsException && hasInterruptionMarker && !hasProxyMarker
    }
}
