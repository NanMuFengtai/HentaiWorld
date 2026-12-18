package com.hippo.ehviewer.ui.common

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 五源列表、搜索结果网格、禁漫收藏网格共用的自适应列宽与间距。
 *
 * E 站详细列表/封面网格和下载网格不接入这里（仍沿用原设置）。
 */
val sourceGridMinCellSize: Dp = 104.dp
val sourceGridSpacing: Dp = 8.dp
val sourceGridPadding: Dp = 12.dp

/** 公共列数配置：按手机可用宽度自然得到 320→2、360→3、480→4、720→6 列。 */
fun sourceGridCells(): GridCells = GridCells.Adaptive(minSize = sourceGridMinCellSize)

/** 网格四周统一 12dp 留白，避免贴边。 */
fun sourceGridContentPadding(): PaddingValues = PaddingValues(sourceGridPadding)

/**
 * 与 Compose `GridCells.Adaptive` 同口径的列数估算（供单测锁 320/360/480/720 的预期）。
 * 计算前先扣除左右 contentPadding，再按 `(可用宽 + 间距) / (最小格宽 + 间距)` 取整。
 */
fun sourceGridColumnCount(
    screenWidthDp: Int,
    paddingDp: Int = 12,
    minCellSizeDp: Int = 104,
    spacingDp: Int = 8,
): Int {
    val availableWidth = (screenWidthDp - paddingDp * 2).coerceAtLeast(0)
    if (availableWidth <= 0) return 1
    return ((availableWidth + spacingDp) / (minCellSizeDp + spacingDp)).coerceAtLeast(1)
}
