package com.hippo.ehviewer.ui.screen

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.ui.icons.EhIcons
import com.ehviewer.core.ui.icons.big.SadAndroid
import com.ehviewer.core.util.withUIContext
import com.hippo.ehviewer.client.EhEngine
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorClassification
import com.hippo.ehviewer.error.ErrorContext
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.common.ErrorNotice
import com.hippo.ehviewer.ui.common.ErrorNoticeMessage
import com.hippo.ehviewer.ui.common.errorLoginHandler
import com.hippo.ehviewer.ui.common.localizedErrorNoticeMessage
import com.hippo.ehviewer.ui.common.pageErrorHandlers
import com.hippo.ehviewer.ui.common.toUiError
import com.hippo.ehviewer.util.displayString
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import moe.tarsin.coroutines.runSuspendCatching
import moe.tarsin.navigate

/** 跳页中间页参数是否明确无效（旧深链 / 失效 token / 非法页码）。 */
internal fun isInvalidProgressParams(gid: Long, token: String, page: Int): Boolean = gid == -1L || token == "invalid" || page == -1

/**
 * 跳页中间页的错误分类：
 * - 参数无效：用「被玩坏了」作标题、只留返回（不再原样重试死循环）；
 * - 其余错误：按现有人话匹配 / ErrorMapper 分类，并保留原始错误文本作可折叠详情。
 */
internal fun progressErrorNotice(
    error: String,
    invalidParams: Boolean,
    rateLimited: Boolean = false,
    retryAfterSeconds: Long? = null,
): ErrorNoticeMessage {
    if (invalidParams) {
        return ErrorNoticeMessage(
            classification = ErrorClassification(
                kind = ErrorKind.UNKNOWN,
                titleRes = R.string.error_something_wrong_happened,
                reasonRes = null,
                actions = listOf(ErrorAction.BACK),
                technicalDetail = null,
            ),
        )
    }
    val raw = error.trim()
    val base = localizedErrorNoticeMessage(
        raw = raw,
        context = ErrorContext.GENERAL,
        rateLimited = rateLimited,
        retryAfterSeconds = retryAfterSeconds,
    )
    val detail = base.classification.technicalDetail?.takeIf { it.isNotBlank() } ?: raw.takeIf { it.isNotEmpty() }
    return if (detail == base.classification.technicalDetail) {
        base
    } else {
        base.copy(classification = base.classification.copy(technicalDetail = detail))
    }
}

/**
 * 跳页中间页的按钮动作：参数无效 / 不存在（404）/ 解析失败重试同一个请求也不会变，只留「返回」；
 * 网络类、登录失效、限流等按分类给动作并追加「返回」；登录失效额外补「重试」，
 * 因为登录返回后本页不会自动重载。页面没有可换源的标题/关键词，去掉换源搜索。
 */
internal fun progressErrorActions(
    classification: ErrorClassification,
    invalidParams: Boolean,
): List<ErrorAction> {
    if (invalidParams) return listOf(ErrorAction.BACK)
    if (classification.kind == ErrorKind.NOT_FOUND || classification.kind == ErrorKind.PARSE_FAILED) {
        return listOf(ErrorAction.BACK)
    }
    val actions = classification.actions.filter { it != ErrorAction.SWITCH_SOURCE && it != ErrorAction.BACK }.toMutableList()
    if (classification.kind == ErrorKind.AUTH_EXPIRED && ErrorAction.RETRY !in actions) {
        actions.add(ErrorAction.RETRY)
    }
    return (actions + ErrorAction.BACK).distinct()
}

@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.ProgressScreen(gid: Long, token: String, page: Int, navigator: DestinationsNavigator) = Screen(navigator) {
    val wrong = stringResource(id = R.string.error_something_wrong_happened)
    val invalidParams = isInvalidProgressParams(gid, token, page)
    var error by rememberSaveable { mutableStateOf("") }
    var errorRateLimited by rememberSaveable { mutableStateOf(false) }
    var errorRetryAfterSeconds by rememberSaveable { mutableStateOf(-1L) }
    var errorToken by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(error) {
        if (error.isEmpty()) {
            if (invalidParams) {
                error = wrong
                errorRateLimited = false
                errorRetryAfterSeconds = -1L
                errorToken += 1L
            } else {
                runSuspendCatching {
                    EhEngine.getGalleryToken(gid, token, page)
                }.onSuccess {
                    withUIContext {
                        navigator.popBackStack()
                        navigate(gid asDstPageTo page with it)
                    }
                }.onFailure {
                    val ui = it.toUiError(it.displayString())
                    error = ui.message
                    errorRateLimited = ui.rateLimited
                    errorRetryAfterSeconds = ui.retryAfterSeconds ?: -1L
                    errorToken += 1L
                }
            }
        }
    }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        if (error.isNotBlank()) {
            val notice = progressErrorNotice(
                error = error,
                invalidParams = invalidParams,
                rateLimited = errorRateLimited,
                retryAfterSeconds = errorRetryAfterSeconds.takeIf { it >= 0L },
            )
            ErrorNotice(
                classification = notice.classification,
                titleText = notice.titleText,
                actionHandlers = pageErrorHandlers(
                    onRetry = { error = "" },
                    onBack = { navigator.popBackStack() },
                    onLogin = errorLoginHandler(navigator, SiteKey.EH),
                ),
                actions = progressErrorActions(notice.classification, invalidParams),
                rateLimitKey = errorToken,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            CircularWavyProgressIndicator()
        }
    }
}
