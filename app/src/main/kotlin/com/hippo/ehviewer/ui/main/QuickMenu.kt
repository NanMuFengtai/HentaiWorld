package com.hippo.ehviewer.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.ehviewer.core.ui.component.FabItem
import com.ehviewer.core.ui.component.FabItemSpacing
import com.ehviewer.core.ui.component.FabItemTone
import com.ehviewer.core.ui.component.FabLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay

/**
 * 右下功能菜单里的一个条目。
 *
 * [enabled] 为 false 时仍占位并保留名称（长按可看标签），但置灰且不响应点击。
 */
data class QuickMenuItem(
    val icon: ImageVector,
    val label: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/** 菜单的两组：本页操作用 primaryContainer，导航/全局入口用 primary。 */
internal enum class QuickMenuSection {
    PageAction,
    Navigation,
}

internal data class QuickMenuEntry(
    val item: QuickMenuItem,
    val section: QuickMenuSection,
)

internal data class QuickMenuHintDecision(
    val markSeen: Boolean,
    val showLabels: Boolean,
)

/**
 * 条目顺序保持不变：本页操作 → 追加入口（分类页）→ 全局固定入口。
 * 只有分组不同，供底色与组间 8dp 间距使用。
 */
internal fun quickMenuEntries(
    goItems: List<QuickMenuItem>,
    pageItems: List<QuickMenuItem>,
    extraItems: List<QuickMenuItem>,
): List<QuickMenuEntry> = buildList {
    pageItems.forEach { add(QuickMenuEntry(it, QuickMenuSection.PageAction)) }
    extraItems.forEach { add(QuickMenuEntry(it, QuickMenuSection.Navigation)) }
    goItems.forEach { add(QuickMenuEntry(it, QuickMenuSection.Navigation)) }
}

internal fun quickMenuOrder(
    goItems: List<QuickMenuItem>,
    pageItems: List<QuickMenuItem>,
    extraItems: List<QuickMenuItem>,
): List<QuickMenuItem> = quickMenuEntries(goItems, pageItems, extraItems).map(QuickMenuEntry::item)

/** 首次展开：本次标成已看过并显示 2 秒标签；以后只隐藏，不再覆盖标记。 */
internal fun quickMenuFirstExpandHint(alreadySeen: Boolean): QuickMenuHintDecision = if (alreadySeen) {
    QuickMenuHintDecision(markSeen = false, showLabels = false)
} else {
    QuickMenuHintDecision(markSeen = true, showLabels = true)
}

/**
 * 组间比组内多 8dp：同列内跨组的下方条目向下让 8dp；
 * 相邻两列之间跨组时，左边那列（及其左侧）整体向左让 8dp。
 * 不改变分组、列数、每列行数和 index 归属。
 */
internal fun quickMenuSpacing(
    index: Int,
    rowsPerColumn: Int,
    itemCount: Int,
    sections: List<QuickMenuSection>,
): FabItemSpacing {
    if (rowsPerColumn <= 0 || index !in 0 until itemCount) return FabItemSpacing()
    val groupAt = { i: Int -> sections.getOrNull(i)?.ordinal ?: -1 }
    val column = index / rowsPerColumn
    val row = index % rowsPerColumn
    var verticalBoundaries = 0
    for (r in 1..row) {
        val above = column * rowsPerColumn + (r - 1)
        val below = above + 1
        if (below < itemCount && groupAt(above) != groupAt(below)) verticalBoundaries++
    }
    var horizontalBoundaries = 0
    for (c in 1..column) {
        val previous = c * rowsPerColumn - 1
        val first = c * rowsPerColumn
        if (previous in 0 until itemCount && first in 0 until itemCount && groupAt(previous) != groupAt(first)) {
            horizontalBoundaries++
        }
    }
    return FabItemSpacing(
        extraVerticalDp = verticalBoundaries * QUICK_MENU_GROUP_GAP_DP,
        extraHorizontalDp = horizontalBoundaries * QUICK_MENU_GROUP_GAP_DP,
    )
}

internal const val QUICK_MENU_GROUP_GAP_DP = 8
private const val QUICK_MENU_PREFS = "quick_menu_local"
private const val QUICK_MENU_LABELS_SEEN = "labels_seen_v1"

// 标签在 300ms 展开动画过半后才显示；补出约 150ms，让标签实际可见时长约为 2 秒。
private const val QUICK_MENU_LABEL_HINT_MILLIS = 2_150L

/**
 * 右下角功能菜单：点击粉色主按钮后，向上弹出独立的小粉色图标（用户 12-15 指定的 172 样式）。
 *
 * 对照 1.0.172 的实际实现恢复：
 * - 用 core 里原来的 `FabLayout`：主按钮 + 沿竖直方向依次弹出的小 FAB，每个按钮各自独立，没有整块底板
 * - 保留原来的 300ms 位移/旋转动效；站点操作放上面，历史 / 收藏 / 下载 / 设置放最下面（靠近主按钮）
 * - 不随滚动隐藏：四个全局入口只有这一条路
 */
@Composable
fun QuickMenu(
    scope: CoroutineScope,
    goItems: List<QuickMenuItem>,
    pageItems: List<QuickMenuItem> = emptyList(),
    /** 追加在「前往 + 本页」之后的入口（分类页第 9 项）：原 8 项下标与顺序不变。 */
    extraItems: List<QuickMenuItem> = emptyList(),
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(QUICK_MENU_PREFS, android.content.Context.MODE_PRIVATE)
    }
    var labelsSeen by remember(prefs) { mutableStateOf(prefs.getBoolean(QUICK_MENU_LABELS_SEEN, false)) }
    var showFirstExpandLabels by remember { mutableStateOf(false) }
    LaunchedEffect(expanded, prefs) {
        if (expanded) {
            val hint = quickMenuFirstExpandHint(labelsSeen)
            showFirstExpandLabels = hint.showLabels
            if (hint.markSeen) {
                labelsSeen = true
                prefs.edit().putBoolean(QUICK_MENU_LABELS_SEEN, true).apply()
            }
            if (hint.showLabels) {
                delay(QUICK_MENU_LABEL_HINT_MILLIS)
                showFirstExpandLabels = false
            }
        } else {
            showFirstExpandLabels = false
        }
    }

    val entries = quickMenuEntries(goItems, pageItems, extraItems)
    val sections = entries.map(QuickMenuEntry::section)
    val items = entries.map { entry ->
        FabItem(
            icon = entry.item.icon,
            label = entry.item.label,
            enabled = entry.item.enabled,
            tone = when (entry.section) {
                QuickMenuSection.PageAction -> FabItemTone.PrimaryContainer
                QuickMenuSection.Navigation -> FabItemTone.Primary
            },
            onClick = entry.item.onClick,
        )
    }

    Box(modifier = modifier) {
        with(scope) {
            FabLayout(
                hidden = false,
                expanded = expanded,
                onExpandChanged = { expanded = it },
                autoCancel = true,
                items = items,
                showAllLabels = showFirstExpandLabels,
                itemSpacing = { index, rowsPerColumn, itemCount ->
                    quickMenuSpacing(index, rowsPerColumn, itemCount, sections)
                },
            )
        }
    }
}
