package com.ehviewer.core.ui.component

import kotlin.math.max
import kotlin.math.min

/** 菜单条目分组的额外间距（dp，按组间比组内多 8dp 由调用方计算）。 */
data class FabItemSpacing(
    val extraVerticalDp: Int = 0,
    val extraHorizontalDp: Int = 0,
)

/** 小 FAB 可见 40dp 矩形（dp 浮点，供标签摆位计算）。 */
data class FabIconRect(
    val left: Float,
    val top: Float,
    val width: Float = 40f,
    val height: Float = 40f,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

data class FabLabelSize(
    val width: Float,
    val height: Float,
)

enum class FabLabelMode {
    Right,
    Left,
    Rail,
}

data class FabLabelPlacement(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val mode: FabLabelMode,
)

private const val LABEL_GAP_DP = 8f
private const val RAIL_INSET_DP = 8f
private const val LABEL_MAX_WIDTH_DP = 88f
private const val RAIL_LABEL_GAP_DP = 4f

/**
 * 计算胶囊文字标签的位置（单位 dp）。规则：
 * - 单列：优先放图标右侧 8dp；右侧超出屏幕或会压到其它图标时改放左侧 8dp。
 * - 多列：列间距只有 48dp，横着摆在图标旁必然会叠到邻列图标，因此统一收进屏幕内侧的左侧标签栏：
 *   标签右缘距最左列图标 8dp、宽不超过 88dp；同一行（按视觉从上到下、每行从左到右）的标签在竖线上错开，
 *   仍按所属图标的行高对齐，整体不出屏、不遮任何图标。
 * 返回列表与 [iconRects] 等长，未显示的项为 null。
 */
fun fabLabelPlacements(
    iconRects: List<FabIconRect>,
    labelSizes: List<FabLabelSize?>,
    shownIndices: Set<Int>,
    rowsPerColumn: Int,
    availableWidthDp: Float,
    availableHeightDp: Float,
): List<FabLabelPlacement?> {
    val result = MutableList<FabLabelPlacement?>(iconRects.size) { null }
    if (iconRects.isEmpty() || rowsPerColumn <= 0 || availableWidthDp <= 0f || availableHeightDp <= 0f) {
        return result
    }
    val visible = shownIndices
        .filter { it in iconRects.indices && labelSizes.getOrNull(it) != null }
        .sorted()
    if (visible.isEmpty()) return result

    val multiColumn = iconRects.map(FabIconRect::left).distinct().size > 1
    if (!multiColumn) {
        for (index in visible) {
            val icon = iconRects[index]
            val size = labelSizes[index] ?: continue
            val width = size.width.coerceAtMost(LABEL_MAX_WIDTH_DP)
            val height = size.height.coerceAtMost(availableHeightDp)
            if (width <= 0f || height <= 0f) continue
            val top = (icon.top + (icon.height - height) / 2f)
                .coerceIn(0f, max(0f, availableHeightDp - height))

            // 优先右侧 8dp；右侧放不下才退到左侧。
            val rightLeft = icon.right + LABEL_GAP_DP
            if (rightLeft + width <= availableWidthDp &&
                !overlapsAny(FabIconRect(rightLeft, top, width, height), iconRects)
            ) {
                result[index] = FabLabelPlacement(rightLeft, top, width, height, FabLabelMode.Right)
                continue
            }

            val leftMaxWidth = min(LABEL_MAX_WIDTH_DP, (icon.left - LABEL_GAP_DP).coerceAtLeast(0f))
            val leftWidth = min(width, leftMaxWidth)
            if (leftWidth <= 0f) continue
            val leftLeft = (icon.left - LABEL_GAP_DP - leftWidth)
                .coerceIn(0f, max(0f, availableWidthDp - leftWidth))
            if (!overlapsAny(FabIconRect(leftLeft, top, leftWidth, height), iconRects)) {
                result[index] = FabLabelPlacement(leftLeft, top, leftWidth, height, FabLabelMode.Left)
            }
        }
        return result
    }

    // 多列：左侧标签栏，右缘与最左列图标保持 8dp；行优先、每行内按视觉从左到右排列。
    val gridLeft = iconRects.minOf(FabIconRect::left)
    val railRight = gridLeft - LABEL_GAP_DP
    val railMaxWidth = min(LABEL_MAX_WIDTH_DP, (railRight - RAIL_INSET_DP).coerceAtLeast(0f))
    if (railMaxWidth <= 0f) return result

    val ordered = visible.sortedWith(
        compareBy<Int>({ it % rowsPerColumn }, { -(it / rowsPerColumn) }),
    )
    val railLabels = ordered.mapNotNull { index ->
        val icon = iconRects[index]
        val size = labelSizes[index] ?: return@mapNotNull null
        val width = min(size.width, railMaxWidth)
        val height = size.height.coerceAtMost(availableHeightDp)
        if (width <= 0f || height <= 0f) {
            null
        } else {
            RailLabel(
                index = index,
                desiredTop = icon.top + (icon.height - height) / 2f,
                width = width,
                height = height,
            )
        }
    }
    if (railLabels.isEmpty()) return result

    // 先按整条 rail 的实际总高决定起点，再顺序排；不能逐条 coerceIn 到底边，
    // 否则溢出时后面几条会全部压到同一个 y 上。4dp 间隔排不下时先压缩间隔；
    // 压缩到 0 仍放不下（超大字体/极矮窗口）就只保留能完整放下的前几条，绝不重叠。
    val heights = railLabels.fold(0f) { sum, label -> sum + label.height }
    val preferredTotal = heights + RAIL_LABEL_GAP_DP * (railLabels.size - 1)
    if (preferredTotal <= availableHeightDp) {
        var top = min(railLabels.first().desiredTop, availableHeightDp - preferredTotal).coerceAtLeast(0f)
        for (label in railLabels) {
            result[label.index] = FabLabelPlacement(railRight - label.width, top, label.width, label.height, FabLabelMode.Rail)
            top += label.height + RAIL_LABEL_GAP_DP
        }
    } else {
        val compressedGap = if (railLabels.size > 1) {
            ((availableHeightDp - heights) / (railLabels.size - 1)).coerceIn(0f, RAIL_LABEL_GAP_DP)
        } else {
            0f
        }
        val usedHeight = heights + compressedGap * (railLabels.size - 1)
        if (usedHeight <= availableHeightDp + 0.001f) {
            var top = min(railLabels.first().desiredTop, availableHeightDp - usedHeight).coerceAtLeast(0f)
            for (label in railLabels) {
                result[label.index] = FabLabelPlacement(railRight - label.width, top, label.width, label.height, FabLabelMode.Rail)
                top += label.height + compressedGap
            }
        } else {
            var top = 0f
            for (label in railLabels) {
                if (top + label.height > availableHeightDp + 0.001f) break
                result[label.index] = FabLabelPlacement(railRight - label.width, top, label.width, label.height, FabLabelMode.Rail)
                top += label.height
            }
        }
    }
    return result
}

private data class RailLabel(
    val index: Int,
    val desiredTop: Float,
    val width: Float,
    val height: Float,
)

private fun overlapsAny(rect: FabIconRect, icons: List<FabIconRect>): Boolean = icons.any { icon ->
    rect.left < icon.right && rect.right > icon.left && rect.top < icon.bottom && rect.bottom > icon.top
}
