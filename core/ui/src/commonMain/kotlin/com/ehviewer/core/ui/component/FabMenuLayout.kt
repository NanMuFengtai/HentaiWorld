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
    var first = true
    var cursorBottom = 0f
    for (index in ordered) {
        val icon = iconRects[index]
        val size = labelSizes[index] ?: continue
        val width = min(size.width, railMaxWidth)
        val height = size.height.coerceAtMost(availableHeightDp)
        if (width <= 0f || height <= 0f) continue
        val desiredTop = icon.top + (icon.height - height) / 2f
        var top = if (first) desiredTop else max(desiredTop, cursorBottom + RAIL_LABEL_GAP_DP)
        first = false
        top = top.coerceIn(0f, max(0f, availableHeightDp - height))
        result[index] = FabLabelPlacement(railRight - width, top, width, height, FabLabelMode.Rail)
        cursorBottom = top + height
    }

    // 标签整体偏下时，把整条标签栏上移回屏内，保持标签之间的相对间距。
    val lowest = result.filterNotNull().maxOfOrNull { it.top + it.height } ?: 0f
    if (lowest > availableHeightDp) {
        val overflow = lowest - availableHeightDp
        for (index in result.indices) {
            val placement = result[index] ?: continue
            result[index] = placement.copy(top = max(0f, placement.top - overflow))
        }
    }
    return result
}

private fun overlapsAny(rect: FabIconRect, icons: List<FabIconRect>): Boolean = icons.any { icon ->
    rect.left < icon.right && rect.right > icon.left && rect.top < icon.bottom && rect.bottom > icon.top
}
