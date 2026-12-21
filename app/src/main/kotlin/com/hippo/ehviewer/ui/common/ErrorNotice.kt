package com.hippo.ehviewer.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hippo.ehviewer.error.ErrorAction
import com.hippo.ehviewer.error.ErrorClassification
import com.hippo.ehviewer.error.ErrorKind
import com.hippo.ehviewer.util.addTextToClipboard
import kotlinx.coroutines.delay

/** 按回调可用性过滤并去重动作：没有处理器的动作不显示空按钮。 */
fun errorNoticeActions(actions: List<ErrorAction>, available: Set<ErrorAction>): List<ErrorAction> = actions.distinct().filter { it in available }

/** 在分类给出的动作后追加兜底动作（例如整页阅读器错误始终保留「返回」），并保持顺序去重。 */
fun errorNoticeActionsWith(actions: List<ErrorAction>, extra: List<ErrorAction>): List<ErrorAction> = (actions + extra).distinct()

/** 没有技术原文就没有「错误详情」入口，避免展开一个空框。 */
fun shouldShowErrorDetails(technicalDetail: String?): Boolean = !technicalDetail.isNullOrBlank()

/**
 * 本地化人话已经作为主文案时，不再叠加映射出来的通用原因：
 * 例如「需要登录（hitomi 没有账号体系）」后面再跟「重新登录后可继续使用该来源」会互相打架。
 */
fun errorNoticeReasonRes(classification: ErrorClassification, titleText: String?): Int? = classification.reasonRes.takeIf { titleText.isNullOrBlank() }

/**
 * 统一错误提示（#30 / #21）。
 *
 * - 主文案与原因只来自 [ErrorClassification]（i18n 资源），绝不把异常原文放在主文；
 * - 动作按 [actionHandlers] 可用性过滤，48dp 高，加载时全部禁用；
 * - 技术原文只进默认折叠的「错误详情」，可长按选择、可复制。
 * - [compact] 用于列表/段内/阅读器单页的紧凑内联；整页错误用默认真值。
 * - [darkBackground] 用于阅读器黑底/预览底图：使用白色文字，避免浅色主题下看不清。
 */
@Composable
fun ErrorNotice(
    classification: ErrorClassification,
    modifier: Modifier = Modifier,
    actionHandlers: Map<ErrorAction, () -> Unit> = emptyMap(),
    actions: List<ErrorAction> = classification.actions,
    actionLabels: Map<ErrorAction, Int> = emptyMap(),
    compact: Boolean = false,
    loading: Boolean = false,
    darkBackground: Boolean = false,
    showDetails: Boolean = true,
    /** 本地化人话主文案（仅由 [LocalizedErrorNotice] 传入）；为空时用分类的 i18n 标题。 */
    titleText: String? = null,
    /** 页面自己持有的倒计时（如更新页还需禁用页内其它重试按钮）；不传则由错误区自行计时。 */
    countdown: RateLimitCountdownState? = null,
    /** 本次错误的新实例标识（如 UiError.token / Throwable）；变化时重建内部倒计时，同秒数也不复用旧截止时刻。 */
    rateLimitKey: Any? = null,
) {
    val technicalDetail = classification.technicalDetail?.takeIf { it.isNotBlank() }
    val availableActions = errorNoticeActions(actions, actionHandlers.keys)
    val showDetailToggle = showDetails && shouldShowErrorDetails(technicalDetail)
    var detailsExpanded by remember(technicalDetail) { mutableStateOf(false) }
    var copied by remember(technicalDetail) { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    val titleColor = if (darkBackground) Color.White else MaterialTheme.colorScheme.onSurface
    val reasonColor = if (darkBackground) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
    val actionColor = if (darkBackground) Color.White else MaterialTheme.colorScheme.primary
    val textAlign = if (compact) TextAlign.Start else TextAlign.Center
    val horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally
    val customTitle = titleText?.takeIf { it.isNotBlank() }
    val reasonRes = errorNoticeReasonRes(classification, customTitle)
    val rateLimited = classification.kind == ErrorKind.RATE_LIMITED
    val ownedCountdown = rememberRateLimitCountdown(
        retryAfterSeconds = classification.retryAfterSeconds,
        enabled = rateLimited && countdown == null,
        approximate = classification.retryAfterSeconds == null,
        resetKey = rateLimitKey ?: Unit,
    )
    val effectiveCountdown = if (rateLimited) countdown ?: ownedCountdown else null
    val waiting = effectiveCountdown?.active == true
    val countdownText = rateLimitCountdownText(
        effectiveCountdown?.takeIf { it.active }?.let {
            rateLimitCountdownLabel(it.remainingSeconds, it.approximate)
        },
    )

    Column(
        modifier = modifier,
        horizontalAlignment = horizontalAlignment,
    ) {
        if (!compact) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                tint = if (darkBackground) Color.White else MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(
            text = customTitle ?: stringResource(classification.titleRes),
            style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
            color = titleColor,
            textAlign = textAlign,
        )
        reasonRes?.let { reasonRes ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(reasonRes),
                style = MaterialTheme.typography.bodySmall,
                color = reasonColor,
                textAlign = textAlign,
            )
        }
        if (availableActions.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = if (compact) {
                    Arrangement.spacedBy(8.dp)
                } else {
                    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                availableActions.forEachIndexed { index, action ->
                    val handler = actionHandlers.getValue(action)
                    val retryBlocked = rateLimited && waiting && isRateLimitRetryAction(action)
                    val labelText = if (retryBlocked) {
                        countdownText.orEmpty()
                    } else {
                        val labelRes = actionLabels[action] ?: if (rateLimited && action == ErrorAction.RETRY_LATER) {
                            com.ehviewer.core.i18n.R.string.action_retry
                        } else {
                            action.labelRes
                        }
                        stringResource(labelRes)
                    }
                    if (index == 0) {
                        Button(
                            onClick = { if (!loading && !retryBlocked) handler() },
                            enabled = !loading && !retryBlocked,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            if (loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.size(8.dp))
                            }
                            Text(text = labelText)
                        }
                    } else {
                        TextButton(
                            onClick = { if (!loading && !retryBlocked) handler() },
                            enabled = !loading && !retryBlocked,
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = actionColor),
                        ) {
                            Text(text = labelText)
                        }
                    }
                }
            }
        }
        if (showDetailToggle) {
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { detailsExpanded = !detailsExpanded },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = actionColor),
            ) {
                Text(
                    text = stringResource(
                        if (detailsExpanded) {
                            com.ehviewer.core.i18n.R.string.error_collapse
                        } else {
                            com.ehviewer.core.i18n.R.string.error_details
                        },
                    ),
                )
            }
            if (detailsExpanded) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = if (darkBackground) {
                        Color.White.copy(alpha = 0.1f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        SelectionContainer {
                            Text(
                                text = technicalDetail.orEmpty(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = reasonColor,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    with(context) {
                                        addTextToClipboard(technicalDetail.orEmpty(), useToast = false)
                                    }
                                    copied = true
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                                colors = ButtonDefaults.textButtonColors(contentColor = actionColor),
                            ) {
                                Text(text = stringResource(com.ehviewer.core.i18n.R.string.action_copy))
                            }
                            if (copied) {
                                Text(
                                    text = stringResource(com.ehviewer.core.i18n.R.string.error_copied),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = actionColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
