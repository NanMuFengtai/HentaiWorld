package com.hippo.ehviewer.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorClassification
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.error.ErrorMapper

/** 展示用错误：分类决定动作/原因，[titleText] 是已本地化的人话，可直接作为主文案。 */
data class ErrorNoticeMessage(
    val classification: ErrorClassification,
    val titleText: String? = null,
)

internal data class LocalizedErrorMessageMatch(val kind: ErrorKind?)

private val localizedTimeout = Regex(""".*超时（\d+s），其它源照常$""")
private val localizedHttpStatus = Regex("""HTTP\s+(\d{3})""")

/**
 * 识别各源 VM 用 `hitomiErrorText` / `htmangaErrorText` / `picacgErrorText` /
 * `sourceErrorText` 等 helper 产出的本地化人话。
 *
 * 只认已知固定句式（并有长度/换行上限），不会把英文异常、堆栈或任意服务端文本
 * 当成人话提到主文案；认不出来仍走 `ErrorMapper.classifyMessage` 的保守兜底。
 */
internal fun matchLocalizedError(raw: String): LocalizedErrorMessageMatch? {
    val text = raw.trim()
    if (text.isEmpty() || text.length > 120 || '\n' in text) return null
    return when {
        text == "内容不存在或已删除" -> LocalizedErrorMessageMatch(ErrorKind.NOT_FOUND)
        text == "请求太频繁，稍后重试" || text == "请求太频繁，等一会儿再试" ->
            LocalizedErrorMessageMatch(ErrorKind.RATE_LIMITED)
        text == "需要登录" ||
            text.startsWith("需要登录（hitomi") ||
            text.startsWith("哔咔需要登录") ||
            text.contains("登录已失效") ->
            LocalizedErrorMessageMatch(ErrorKind.AUTH_EXPIRED)
        text.startsWith("网络连接失败，hitomi") ||
            text.startsWith("网络连接失败，wnacg") ||
            text.startsWith("连不上哔咔") ->
            LocalizedErrorMessageMatch(ErrorKind.OFFLINE)
        text.startsWith("被 Cloudflare 拦了（HTTP ") ||
            text.startsWith("被站点拦了（HTTP ") ||
            text.startsWith("被哔咔拒绝了（403）") ->
            LocalizedErrorMessageMatch(ErrorKind.SOURCE_FORBIDDEN)
        text.startsWith("解析失败，hitomi") ||
            text.startsWith("解析失败，wnacg") ||
            text.startsWith("解析失败") ||
            text.contains("没有解析到图片") ||
            text.startsWith("合集章节") ||
            text.startsWith("哔咔数据解析失败") ||
            text == "禁漫接口返回空数据" ||
            text == "图片解码失败" ->
            LocalizedErrorMessageMatch(ErrorKind.PARSE_FAILED)
        text.startsWith("服务器返回 HTTP ") ||
            text.startsWith("哔咔服务器出错了（HTTP ") ||
            text.startsWith("哔咔请求失败（HTTP ") ->
            LocalizedErrorMessageMatch(httpStatusKind(localizedHttpStatus.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()))
        text.startsWith("设备时间与哔咔服务器差太多") -> LocalizedErrorMessageMatch(null)
        text == "hitomi 不支持这个操作" ||
            text.startsWith("hitomi 不支持") ||
            text == "绅士漫画不支持这个操作" ||
            text.startsWith("不支持") ||
            text.startsWith("wnacg 要求输入验证码") ||
            text == "禁漫接口不可用" ->
            LocalizedErrorMessageMatch(null)
        text == "账号或密码错误" || text == "登录失败" || text == "哔咔账号或密码不正确" ->
            LocalizedErrorMessageMatch(ErrorKind.AUTH_EXPIRED)
        localizedTimeout.matches(text) -> LocalizedErrorMessageMatch(ErrorKind.TIMEOUT)
        text.endsWith("搜索失败") -> LocalizedErrorMessageMatch(null)
        text == "读取历史失败" ||
            text == "读取下载清单失败" ||
            text == "读取收藏失败" ||
            text == "载入失败" ->
            LocalizedErrorMessageMatch(null)
        else -> null
    }
}

private fun httpStatusKind(status: Int?): ErrorKind? = when (status) {
    401 -> ErrorKind.AUTH_EXPIRED
    403 -> ErrorKind.SOURCE_FORBIDDEN
    404 -> ErrorKind.NOT_FOUND
    408 -> ErrorKind.TIMEOUT
    429 -> ErrorKind.RATE_LIMITED
    else -> null
}

fun localizedErrorNoticeMessage(
    raw: String?,
    context: ErrorContext = ErrorContext.GENERAL,
    hasOfflineDownloads: Boolean = false,
    rateLimited: Boolean = false,
    retryAfterSeconds: Long? = null,
): ErrorNoticeMessage {
    val base = ErrorMapper.classifyMessage(raw, context, hasOfflineDownloads)
    val text = raw?.trim().orEmpty()
    val seconds = (retryAfterSeconds ?: base.retryAfterSeconds)?.coerceAtLeast(0L)
    if (text.isEmpty()) {
        if (!rateLimited && retryAfterSeconds == null && base.kind != ErrorKind.RATE_LIMITED) {
            return ErrorNoticeMessage(base)
        }
        val classification = if (base.kind == ErrorKind.RATE_LIMITED) {
            base
        } else {
            ErrorMapper.forKind(ErrorKind.RATE_LIMITED, context, hasOfflineDownloads, technicalDetail = base.technicalDetail)
        }
        return ErrorNoticeMessage(classification.copy(retryAfterSeconds = seconds))
    }
    val localized = matchLocalizedError(text)
    val localizedRateLimited = rateLimited || retryAfterSeconds != null ||
        base.kind == ErrorKind.RATE_LIMITED || (localized?.kind == ErrorKind.RATE_LIMITED && context != ErrorContext.IMAGE)
    if (localizedRateLimited) {
        val classification = if (localized == null) {
            if (base.kind == ErrorKind.RATE_LIMITED) {
                base
            } else {
                ErrorMapper.forKind(
                    ErrorKind.RATE_LIMITED,
                    context,
                    hasOfflineDownloads,
                    technicalDetail = base.technicalDetail ?: text,
                )
            }
        } else {
            ErrorMapper.forKind(ErrorKind.RATE_LIMITED, context, hasOfflineDownloads, technicalDetail = null)
        }
        return ErrorNoticeMessage(
            classification = classification.copy(retryAfterSeconds = seconds),
            titleText = if (localized == null) null else text,
        )
    }
    if (localized == null) return ErrorNoticeMessage(base)
    val kind = if (context == ErrorContext.IMAGE) base.kind else localized.kind ?: base.kind
    return ErrorNoticeMessage(
        classification = ErrorMapper.forKind(kind, context, hasOfflineDownloads, technicalDetail = null),
        titleText = text,
    )
}

/**
 * 登录表单内联错误：
 * - 已识别的本地化人话（账号/密码错误、哔咔设备时间不同步、连不上哔咔等）保留作主文案，
 *   不因类别是 AUTH_EXPIRED/UNKNOWN 改写成「登录已过期」或「加载失败」；
 * - 未识别的技术文本回退到分类标题 + 建议；
 * - 原始错误文本始终放进可折叠的「错误详情」（表单自己的「登录」按钮就是重试入口）。
 */
fun loginErrorNoticeMessage(
    raw: String,
    rateLimited: Boolean = false,
    retryAfterSeconds: Long? = null,
): ErrorNoticeMessage {
    val text = raw.trim().ifEmpty { "登录失败" }
    val matched = localizedErrorNoticeMessage(
        raw = text,
        context = ErrorContext.GENERAL,
        rateLimited = rateLimited,
        retryAfterSeconds = retryAfterSeconds,
    )
    val detail = matched.classification.technicalDetail?.takeIf { it.isNotBlank() } ?: text
    return ErrorNoticeMessage(
        classification = matched.classification.copy(technicalDetail = detail),
        titleText = matched.titleText,
    )
}

@Composable
fun LocalizedErrorNotice(
    raw: String?,
    modifier: Modifier = Modifier,
    context: ErrorContext = ErrorContext.GENERAL,
    hasOfflineDownloads: Boolean = false,
    rateLimited: Boolean = false,
    retryAfterSeconds: Long? = null,
    rateLimitKey: Any? = null,
    actionHandlers: Map<ErrorAction, () -> Unit> = emptyMap(),
    actions: List<ErrorAction>? = null,
    actionLabels: Map<ErrorAction, Int> = emptyMap(),
    compact: Boolean = false,
    loading: Boolean = false,
    darkBackground: Boolean = false,
    showDetails: Boolean = true,
) {
    val message = localizedErrorNoticeMessage(
        raw = raw,
        context = context,
        hasOfflineDownloads = hasOfflineDownloads,
        rateLimited = rateLimited,
        retryAfterSeconds = retryAfterSeconds,
    )
    ErrorNotice(
        classification = message.classification,
        modifier = modifier,
        actionHandlers = actionHandlers,
        actions = actions ?: message.classification.actions,
        actionLabels = actionLabels,
        compact = compact,
        loading = loading,
        darkBackground = darkBackground,
        showDetails = showDetails,
        titleText = message.titleText,
        rateLimitKey = rateLimitKey,
    )
}
