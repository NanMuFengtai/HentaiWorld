package com.hippo.ehviewer.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.download.DownloadManager
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorClassification
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.ui.destinations.DownloadsScreenDestination
import com.hippo.ehviewer.ui.destinations.JmLoginScreenDestination
import com.hippo.ehviewer.ui.destinations.NhentaiAccountScreenDestination
import com.hippo.ehviewer.ui.destinations.PicacgAccountScreenDestination
import com.hippo.ehviewer.ui.destinations.SignInScreenDestination
import com.hippo.ehviewer.ui.destinations.SourceResearchScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/** 各源「去登录」对应的现有账号页；hitomi / 绅士漫画没有账号体系。 */
enum class ErrorLoginTarget { EH_SIGN_IN, NHENTAI_ACCOUNT, JM_LOGIN, PICACG_ACCOUNT }

/** 按源决定「去登录」去向；无账号体系的源返回 null（不生成登录动作）。 */
fun errorLoginTargetFor(sourceKey: String?): ErrorLoginTarget? = when (sourceKey) {
    SiteKey.EH -> ErrorLoginTarget.EH_SIGN_IN
    SiteKey.NHENTAI -> ErrorLoginTarget.NHENTAI_ACCOUNT
    SiteKey.JM -> ErrorLoginTarget.JM_LOGIN
    SiteKey.PICACG -> ErrorLoginTarget.PICACG_ACCOUNT
    else -> null
}

/**
 * 列表 / 详情整页错误区的动作：以 [ErrorClassification.actions] 为骨架（不再写死只重试），
 * 按类别补该页面能提供的动作，最终由 [ErrorNotice] 按 handler 可用性过滤与去重：
 * - 保留分类给的 重试 / 去登录 / 换源搜索 / 查看已下载 / 稍后再试；
 * - 登录失效追加「重试」（去登录为主，重试次之）；
 * - 源拒绝 / 限流有标题或关键词时追加「换源搜索」；
 * - 解析失败有标题或关键词时把「换源搜索」提到主按钮（无查询词时仍只重试 + 返回）；
 * - 不存在（404）没有查询词时去掉换源搜索，不退化成反复重试；
 * - 末尾统一补「返回」；页面不提供返回 handler 时会被过滤掉。
 */
fun pageErrorActions(
    classification: ErrorClassification,
    hasSwitchSourceQuery: Boolean,
): List<ErrorAction> {
    val actions = classification.actions.toMutableList()
    fun add(action: ErrorAction) {
        if (action !in actions) actions += action
    }
    when (classification.kind) {
        ErrorKind.AUTH_EXPIRED -> add(ErrorAction.RETRY)
        ErrorKind.SOURCE_FORBIDDEN, ErrorKind.RATE_LIMITED ->
            if (hasSwitchSourceQuery) add(ErrorAction.SWITCH_SOURCE)
        ErrorKind.NOT_FOUND -> if (!hasSwitchSourceQuery) actions.remove(ErrorAction.SWITCH_SOURCE)
        ErrorKind.PARSE_FAILED -> if (hasSwitchSourceQuery && ErrorAction.SWITCH_SOURCE !in actions) {
            actions.add(0, ErrorAction.SWITCH_SOURCE)
        }
        else -> Unit
    }
    add(ErrorAction.BACK)
    return actions.distinct()
}

/**
 * 页面错误区 handler：重试与限流的手动重试共用 [onRetry]（只有用户点了才发请求，不会自动重试）；
 * 其它动作只在页面确实有对应去处时才挂，没挂 handler 的动作会被 [ErrorNotice] 过滤掉。
 */
fun pageErrorHandlers(
    onRetry: () -> Unit,
    onBack: (() -> Unit)? = null,
    onLogin: (() -> Unit)? = null,
    onSwitchSource: (() -> Unit)? = null,
    onViewDownloads: (() -> Unit)? = null,
): Map<ErrorAction, () -> Unit> = buildMap {
    put(ErrorAction.RETRY, onRetry)
    put(ErrorAction.RETRY_LATER, onRetry)
    onBack?.let { put(ErrorAction.BACK, it) }
    onLogin?.let { put(ErrorAction.LOGIN, it) }
    onSwitchSource?.let { put(ErrorAction.SWITCH_SOURCE, it) }
    onViewDownloads?.let { put(ErrorAction.VIEW_DOWNLOADS, it) }
}

/** 组合导航的按源「去登录」handler；hitomi / 绅士漫画始终为 null。 */
fun errorLoginHandler(navigator: DestinationsNavigator, sourceKey: String?): (() -> Unit)? = when (errorLoginTargetFor(sourceKey)) {
    ErrorLoginTarget.EH_SIGN_IN -> ({ navigator.navigate(SignInScreenDestination) })
    ErrorLoginTarget.NHENTAI_ACCOUNT -> ({ navigator.navigate(NhentaiAccountScreenDestination) })
    ErrorLoginTarget.JM_LOGIN -> ({ navigator.navigate(JmLoginScreenDestination) })
    ErrorLoginTarget.PICACG_ACCOUNT -> ({ navigator.navigate(PicacgAccountScreenDestination) })
    null -> null
}

/** 有标题或关键词时去统一结果页换源重搜（和详情页「使用标题搜索」同一路由）。 */
fun switchSourceHandler(
    navigator: DestinationsNavigator,
    originSourceKey: String,
    query: String?,
): (() -> Unit)? {
    val q = query?.trim().orEmpty()
    if (q.isEmpty()) return null
    return { navigator.navigate(SourceResearchScreenDestination(source = originSourceKey, query = q)) }
}

/** 是否有已完成的下载可供离线查看；与阅读器「查看已下载」同一判定。 */
fun hasFinishedDownloads(): Boolean = DownloadManager.isInitialized && DownloadManager.downloadInfoList.any { it.state == DownloadInfo.STATE_FINISH }

/** 离线时只在确实有已完成下载时提供「查看已下载」，否则返回 null 让动作被过滤。 */
fun finishedDownloadsHandler(navigator: DestinationsNavigator): (() -> Unit)? = if (hasFinishedDownloads()) {
    { navigator.navigate(DownloadsScreenDestination) }
} else {
    null
}

/**
 * 列表 / 详情错误区统一入口：先按本地化人话分类，再按 [pageErrorActions] + [pageErrorHandlers] 组装。
 *
 * @param hasSwitchSourceQuery 有标题或关键词、且传了 [onSwitchSource] 时为 true。
 * @param onViewDownloads 只有确实存在已完成下载时才传；传了离线分类才会附带「查看已下载」。
 */
@Composable
fun PageErrorNotice(
    raw: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    hasSwitchSourceQuery: Boolean = false,
    onBack: (() -> Unit)? = null,
    onLogin: (() -> Unit)? = null,
    onSwitchSource: (() -> Unit)? = null,
    onViewDownloads: (() -> Unit)? = null,
    compact: Boolean = false,
    loading: Boolean = false,
    actionLabels: Map<ErrorAction, Int> = emptyMap(),
    darkBackground: Boolean = false,
    /** 由 [UiError] 带来的限流类别/等待秒数；未传时仍可从 E 站封禁原文恢复秒数。 */
    rateLimited: Boolean = false,
    retryAfterSeconds: Long? = null,
    /** 本次错误的新实例标识（如 UiError）；同秒数的新错误也会重建内部倒计时。 */
    rateLimitKey: Any? = null,
) {
    val message = localizedErrorNoticeMessage(
        raw = raw,
        hasOfflineDownloads = onViewDownloads != null,
        rateLimited = rateLimited,
        retryAfterSeconds = retryAfterSeconds,
    )
    ErrorNotice(
        classification = message.classification,
        actionHandlers = pageErrorHandlers(
            onRetry = onRetry,
            onBack = onBack,
            onLogin = onLogin,
            onSwitchSource = onSwitchSource,
            onViewDownloads = onViewDownloads,
        ),
        actions = pageErrorActions(message.classification, hasSwitchSourceQuery),
        actionLabels = actionLabels,
        compact = compact,
        loading = loading,
        darkBackground = darkBackground,
        modifier = modifier,
        titleText = message.titleText,
        rateLimitKey = rateLimitKey,
    )
}
