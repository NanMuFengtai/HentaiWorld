package com.hippo.ehviewer.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.collectAsState
import eu.kanade.tachiyomi.ui.reader.setting.ReadingModeType
import eu.kanade.tachiyomi.ui.reader.setting.TappingInvertMode
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import kotlinx.coroutines.delay

/** 一次阅读器进入时的引导检查标记：同一阅读器里换章重建页面时不重复判断/弹出。 */
class ReaderGestureGuideEntryState {
    var checked by mutableStateOf(false)
}

/** 生成引导所需的当前点按绑定配置。 */
data class ReaderGestureGuideBinding(
    val readingMode: ReadingModeType,
    /** 存储的阅读模式原始偏好（签名用）；DEFAULT 下不同书解析出的有效模式不同，但首看标记不随书种变化。 */
    val storedReadingModePref: Int = readingMode.prefValue,
    val pagerNav: Int,
    val pagerInvert: Int,
    val webtoonNav: Int,
    val webtoonInvert: Int,
    val tapZone: TapZoneConfig,
)

/** 引导画面里的三块区域：条漫模式只画一整条「菜单」。 */
data class ReaderGestureGuideZones(
    val isWebtoon: Boolean,
    val left: TapZoneAction,
    val center: TapZoneAction,
    val right: TapZoneAction,
)

/**
 * 按当前真实点按配置算出左/中/右三列各自实际绑定的动作。
 *
 * - 条漫（WEBTOON / CONTINUOUS_VERTICAL）只展示「菜单」整条，不画左右翻页区；
 * - 翻页模式直接复用 `ViewerNavigation` 与 `TappingInvertMode` 生成实际区域后采样，
 *   保证 RTL 下默认左右区互换、L 型/边角预设也显示真实动作；
 * - 自定义点按区（pagerNav = 6）按配置的三区动作显示，未绑定（NONE 或热区宽 0）不显示文字。
 */
fun readerGestureGuideZones(binding: ReaderGestureGuideBinding): ReaderGestureGuideZones {
    if (ReadingModeType.isWebtoon(binding.readingMode)) {
        return ReaderGestureGuideZones(
            isWebtoon = true,
            left = TapZoneAction.NONE,
            center = TapZoneAction.MENU,
            right = TapZoneAction.NONE,
        )
    }
    val invert = TappingInvertMode.entries.getOrElse(binding.pagerInvert) { TappingInvertMode.NONE }
    val isRtl = binding.readingMode == ReadingModeType.RIGHT_TO_LEFT ||
        binding.readingMode == ReadingModeType.TWO_PAGE_REVERSED
    if (binding.pagerNav == 6) {
        val config = binding.tapZone
        val hasEdges = config.edgePercent > 0
        var left = if (hasEdges) config.left else TapZoneAction.NONE
        val center = config.center
        var right = if (hasEdges) config.right else TapZoneAction.NONE
        if (invert.shouldInvertHorizontal) {
            val swap = left
            left = right
            right = swap
        }
        return ReaderGestureGuideZones(isWebtoon = false, left = left, center = center, right = right)
    }
    val navigation = ViewerNavigation.fromPreference(
        value = binding.pagerNav,
        isVertical = ReadingModeType.isVertical(binding.readingMode),
        custom = binding.tapZone,
    )
    val regions = navigation.regions(invert)
    fun actionAt(x: Float): TapZoneAction {
        val type = regions.firstOrNull { it.rect.contains(Offset(x, 0.5f)) }?.type
            ?: ViewerNavigation.NavigationRegion.MENU
        return type.toTapZoneAction(isRtl)
    }
    return ReaderGestureGuideZones(
        isWebtoon = false,
        left = actionAt(0.15f),
        center = actionAt(0.5f),
        right = actionAt(0.85f),
    )
}

private fun ViewerNavigation.NavigationRegion.toTapZoneAction(isRtl: Boolean): TapZoneAction = when (this) {
    ViewerNavigation.NavigationRegion.MENU -> TapZoneAction.MENU
    ViewerNavigation.NavigationRegion.NONE -> TapZoneAction.NONE
    ViewerNavigation.NavigationRegion.PREV -> TapZoneAction.PREV
    ViewerNavigation.NavigationRegion.NEXT -> TapZoneAction.NEXT
    ViewerNavigation.NavigationRegion.LEFT -> if (isRtl) TapZoneAction.NEXT else TapZoneAction.PREV
    ViewerNavigation.NavigationRegion.RIGHT -> if (isRtl) TapZoneAction.PREV else TapZoneAction.NEXT
}

/** 当前绑定配置的稳定签名；任一相关设置变化后，下次进入阅读器会重新引导一次。 */
fun readerGestureGuideSignature(binding: ReaderGestureGuideBinding): String = buildString {
    append(binding.storedReadingModePref).append('|')
    append(binding.pagerNav).append('|')
    append(binding.pagerInvert).append('|')
    append(binding.webtoonNav).append('|')
    append(binding.webtoonInvert).append('|')
    append(binding.tapZone.edgePercent).append('|')
    append(binding.tapZone.left.name).append('|')
    append(binding.tapZone.center.name).append('|')
    append(binding.tapZone.right.name)
}

/** 引导是否该出现：没看过（空签名）或当前绑定配置与上次看过时不同。 */
fun shouldShowReaderGestureGuide(lastSeenSignature: String, currentSignature: String): Boolean = lastSeenSignature != currentSignature

/** 简洁的无障碍描述：读屏一次读出分区动作、手势提示与关闭方式。 */
fun readerGestureGuideA11yText(
    zones: ReaderGestureGuideZones,
    zoneLeftLabel: String,
    zoneCenterLabel: String,
    zoneRightLabel: String,
    prevLabel: String,
    menuLabel: String,
    nextLabel: String,
    hints: String,
    tapAnywhere: String,
): String {
    val zoneLabels = if (zones.isWebtoon) {
        listOf(menuLabel)
    } else {
        listOfNotNull(
            zones.left.label(prevLabel, menuLabel, nextLabel)?.let { "$zoneLeftLabel $it" },
            zones.center.label(prevLabel, menuLabel, nextLabel)?.let { "$zoneCenterLabel $it" },
            zones.right.label(prevLabel, menuLabel, nextLabel)?.let { "$zoneRightLabel $it" },
        )
    }
    return (zoneLabels + listOf(hints, tapAnywhere)).joinToString(", ")
}

private fun TapZoneAction.label(prev: String, menu: String, next: String): String? = when (this) {
    TapZoneAction.PREV -> prev
    TapZoneAction.MENU -> menu
    TapZoneAction.NEXT -> next
    TapZoneAction.NONE -> null
}

/** 收集当前设置，组合成引导需要的绑定配置。 */
@Composable
fun rememberReaderGestureGuideBinding(readingMode: ReadingModeType): ReaderGestureGuideBinding {
    val readingModePreference by Settings.readingMode.collectAsState()
    val pagerNav by Settings.readerPagerNav.collectAsState()
    val pagerInvert by Settings.readerPagerNavInverted.collectAsState()
    val webtoonNav by Settings.readerWebtoonNav.collectAsState()
    val webtoonInvert by Settings.readerWebtoonNavInverted.collectAsState()
    val edge by Settings.readerTapZoneEdge.collectAsState()
    val left by Settings.readerTapZoneLeft.collectAsState()
    val center by Settings.readerTapZoneCenter.collectAsState()
    val right by Settings.readerTapZoneRight.collectAsState()
    return ReaderGestureGuideBinding(
        readingMode = readingMode,
        storedReadingModePref = readingModePreference,
        pagerNav = pagerNav,
        pagerInvert = pagerInvert,
        webtoonNav = webtoonNav,
        webtoonInvert = webtoonInvert,
        tapZone = TapZoneConfig(
            edgePercent = edge,
            left = TapZoneAction.fromValue(left),
            center = TapZoneAction.fromValue(center),
            right = TapZoneAction.fromValue(right),
        ),
    )
}

/**
 * 阅读器首次手势引导层：半透明压暗底下的画面；点任意处关闭并吞掉这次点击；最多 6 秒后淡出。
 * 只负责展示和消费点击，不接收翻页/菜单手势。
 */
@Composable
fun ReaderGestureGuide(
    visible: Boolean,
    zones: ReaderGestureGuideZones,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    autoDismissMillis: Long = 6_000L,
) {
    LaunchedEffect(visible, autoDismissMillis) {
        if (visible) {
            delay(autoDismissMillis)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(animationSpec = tween(durationMillis = 200)),
        exit = fadeOut(animationSpec = tween(durationMillis = 200)),
    ) {
        ReaderGestureGuideOverlay(zones = zones, onDismiss = onDismiss)
    }
}

@Composable
private fun ReaderGestureGuideOverlay(
    zones: ReaderGestureGuideZones,
    onDismiss: () -> Unit,
) {
    val prevLabel = stringResource(R.string.reader_gesture_prev)
    val menuLabel = stringResource(R.string.reader_gesture_menu)
    val nextLabel = stringResource(R.string.reader_gesture_next)
    val zoneLeftLabel = stringResource(R.string.reader_gesture_zone_left)
    val zoneCenterLabel = stringResource(R.string.reader_gesture_zone_center)
    val zoneRightLabel = stringResource(R.string.reader_gesture_zone_right)
    val hints = stringResource(R.string.reader_gesture_hints)
    val tapAnywhere = stringResource(R.string.reader_gesture_tap_anywhere)
    val closeLabel = stringResource(R.string.done_close)
    val a11yText = readerGestureGuideA11yText(
        zones = zones,
        zoneLeftLabel = zoneLeftLabel,
        zoneCenterLabel = zoneCenterLabel,
        zoneRightLabel = zoneRightLabel,
        prevLabel = prevLabel,
        menuLabel = menuLabel,
        nextLabel = nextLabel,
        hints = hints,
        tapAnywhere = tapAnywhere,
    )
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onDismiss,
            )
            .clearAndSetSemantics {
                contentDescription = a11yText
                role = Role.Button
                onClick(label = closeLabel) {
                    onDismiss()
                    true
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom),
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = tapAnywhere,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.88f),
                )
            }
            Spacer(Modifier.weight(1f))
            if (zones.isWebtoon) {
                GuideZone(
                    label = menuLabel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .height(88.dp),
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GuideZone(
                        label = zones.left.label(prevLabel, menuLabel, nextLabel),
                        modifier = Modifier.weight(1f).height(112.dp),
                    )
                    GuideZone(
                        label = zones.center.label(prevLabel, menuLabel, nextLabel),
                        modifier = Modifier.weight(1f).height(112.dp),
                    )
                    GuideZone(
                        label = zones.right.label(prevLabel, menuLabel, nextLabel),
                        modifier = Modifier.weight(1f).height(112.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = hints,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
            )
        }
    }
}

@Composable
private fun GuideZone(
    label: String?,
    modifier: Modifier = Modifier,
) {
    val active = label != null
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .background(Color.White.copy(alpha = if (active) 0.14f else 0.04f), shape)
            .border(1.dp, Color.White.copy(alpha = if (active) 0.5f else 0.16f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                softWrap = true,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}
