package com.hippo.ehviewer.ui.main

import com.ehviewer.core.ui.component.FabIconRect
import com.ehviewer.core.ui.component.FabLabelMode
import com.ehviewer.core.ui.component.FabLabelSize
import com.ehviewer.core.ui.component.fabLabelPlacements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 右下菜单的组间距与标签摆位（纯逻辑）。 */
class QuickMenuLayoutTest {

    @Test
    fun `同一列内跨组时下方条目多让 8dp`() {
        val sections = List(4) { QuickMenuSection.PageAction } + List(5) { QuickMenuSection.Navigation }

        val top = quickMenuSpacing(index = 0, rowsPerColumn = 3, itemCount = 9, sections = sections)
        val lastPageInMiddleColumn = quickMenuSpacing(index = 3, rowsPerColumn = 3, itemCount = 9, sections = sections)
        val firstNavInMiddleColumn = quickMenuSpacing(index = 4, rowsPerColumn = 3, itemCount = 9, sections = sections)
        val secondNavInMiddleColumn = quickMenuSpacing(index = 5, rowsPerColumn = 3, itemCount = 9, sections = sections)

        assertEquals(0, top.extraVerticalDp)
        assertEquals(0, lastPageInMiddleColumn.extraVerticalDp)
        assertEquals(8, firstNavInMiddleColumn.extraVerticalDp)
        assertEquals(8, secondNavInMiddleColumn.extraVerticalDp)
    }

    @Test
    fun `跨列分组时左侧整列多让 8dp 且不串列`() {
        val sections = List(4) { QuickMenuSection.PageAction } + List(4) { QuickMenuSection.Navigation }

        val rightColumnLast = quickMenuSpacing(index = 3, rowsPerColumn = 4, itemCount = 8, sections = sections)
        val leftColumnFirst = quickMenuSpacing(index = 4, rowsPerColumn = 4, itemCount = 8, sections = sections)
        val leftColumnLast = quickMenuSpacing(index = 7, rowsPerColumn = 4, itemCount = 8, sections = sections)

        assertEquals(0, rightColumnLast.extraHorizontalDp)
        assertEquals(8, leftColumnFirst.extraHorizontalDp)
        assertEquals(8, leftColumnLast.extraHorizontalDp)
        assertEquals(0, leftColumnFirst.extraVerticalDp)
        assertEquals(0, leftColumnLast.extraVerticalDp)
    }

    @Test
    fun `同组条目之间不额外加间距`() {
        val sections = List(9) { QuickMenuSection.Navigation }

        for (index in 0 until 9) {
            val spacing = quickMenuSpacing(index, rowsPerColumn = 3, itemCount = 9, sections = sections)
            assertEquals(0, spacing.extraVerticalDp)
            assertEquals(0, spacing.extraHorizontalDp)
        }
    }

    @Test
    fun `单列右侧放不下时标签贴到图标左侧 8dp`() {
        val icons = listOf(FabIconRect(214f, 40f), FabIconRect(214f, 96f))
        val sizes = listOf(FabLabelSize(44f, 20f), FabLabelSize(44f, 20f))

        val placements = fabLabelPlacements(
            iconRects = icons,
            labelSizes = sizes,
            shownIndices = setOf(0, 1),
            rowsPerColumn = 2,
            availableWidthDp = 274f,
            availableHeightDp = 300f,
        )

        val first = placements[0]
        assertNotNull(first)
        requireNotNull(first)
        assertEquals(FabLabelMode.Left, first.mode)
        assertEquals(214f - 8f - 44f, first.left, 0.001f)
        assertEquals(50f, first.top, 0.001f)
        assertEquals(44f, first.width, 0.001f)
        assertEquals(20f, first.height, 0.001f)
    }

    @Test
    fun `单列右侧有空间时优先放在右侧 8dp`() {
        val icons = listOf(FabIconRect(40f, 100f))
        val placements = fabLabelPlacements(
            iconRects = icons,
            labelSizes = listOf(FabLabelSize(44f, 20f)),
            shownIndices = setOf(0),
            rowsPerColumn = 1,
            availableWidthDp = 320f,
            availableHeightDp = 300f,
        )

        val placement = placements[0]
        assertNotNull(placement)
        requireNotNull(placement)
        assertEquals(FabLabelMode.Right, placement.mode)
        assertEquals(88f, placement.left, 0.001f)
        assertEquals(110f, placement.top, 0.001f)
    }

    @Test
    fun `多列标签收进左侧标签栏且不遮图标不出屏`() {
        val icons = buildList {
            for (columnFromRight in 0..2) {
                for (row in 0..2) {
                    add(FabIconRect(214f - 48f * columnFromRight, 79f + 56f * row))
                }
            }
        }
        val sizes = List(9) { FabLabelSize(44f, 20f) }

        val placements = fabLabelPlacements(
            iconRects = icons,
            labelSizes = sizes,
            shownIndices = (0 until 9).toSet(),
            rowsPerColumn = 3,
            availableWidthDp = 274f,
            availableHeightDp = 315f,
        )

        val placed = placements.filterNotNull()
        assertEquals(9, placed.size)
        assertTrue(placed.all { it.mode == FabLabelMode.Rail })
        // 最左列图标左缘 118dp：标签右缘最多到 110dp，留 8dp。
        assertTrue(placed.all { it.left >= 8f - 0.001f })
        assertTrue(placed.all { it.left + it.width <= 110f + 0.001f })
        assertTrue(placed.all { it.top >= 0f && it.top + it.height <= 315f + 0.001f })
        // 标签互不重叠。
        val sorted = placed.sortedBy { it.top }
        sorted.zipWithNext().forEach { (above, below) ->
            assertTrue("${above.top + above.height} should not overlap ${below.top}", above.top + above.height <= below.top + 0.001f)
        }
    }

    @Test
    fun `标签宽度封顶 88dp 且窄屏上跟着收窄`() {
        val wideSingle = fabLabelPlacements(
            iconRects = listOf(FabIconRect(214f, 40f)),
            labelSizes = listOf(FabLabelSize(120f, 20f)),
            shownIndices = setOf(0),
            rowsPerColumn = 1,
            availableWidthDp = 274f,
            availableHeightDp = 120f,
        ).single()
        assertNotNull(wideSingle)
        assertEquals(88f, wideSingle!!.width, 0.001f)
        assertEquals(214f - 8f - 88f, wideSingle.left, 0.001f)

        val multiColumn = buildList {
            for (columnFromRight in 0..2) {
                for (row in 0..2) {
                    add(FabIconRect(214f - 48f * columnFromRight, 79f + 56f * row))
                }
            }
        }
        val rail = fabLabelPlacements(
            iconRects = multiColumn,
            labelSizes = List(9) { FabLabelSize(120f, 20f) },
            shownIndices = (0 until 9).toSet(),
            rowsPerColumn = 3,
            availableWidthDp = 274f,
            availableHeightDp = 315f,
        ).filterNotNull()
        assertTrue(rail.all { it.width <= 88f && it.left + it.width <= 110f + 0.001f })
    }

    @Test
    fun `九条 30dp 标签在 262dp 高度内不重叠不出屏`() {
        val icons = buildList {
            for (columnFromRight in 0..2) {
                for (row in 0..2) {
                    add(FabIconRect(214f - 48f * columnFromRight, 79f + 56f * row))
                }
            }
        }
        val placements = fabLabelPlacements(
            iconRects = icons,
            labelSizes = List(9) { FabLabelSize(44f, 30f) },
            shownIndices = (0 until 9).toSet(),
            rowsPerColumn = 3,
            availableWidthDp = 274f,
            availableHeightDp = 262f,
        )

        val placed = placements.filterNotNull()
        // 总高 270dp > 262dp，放不下的那条不画，而不是压到同一条底边上。
        assertEquals(8, placed.size)
        assertTrue(placed.all { it.top >= 0f && it.top + it.height <= 262f + 0.001f })
        val sorted = placed.sortedBy { it.top }
        sorted.zipWithNext().forEach { (above, below) ->
            assertTrue(above.top + above.height <= below.top + 0.001f)
        }
    }

    @Test
    fun `九条 28dp 标签压缩间隔后全部放下且不重叠`() {
        val icons = buildList {
            for (columnFromRight in 0..2) {
                for (row in 0..2) {
                    add(FabIconRect(214f - 48f * columnFromRight, 79f + 56f * row))
                }
            }
        }
        val placements = fabLabelPlacements(
            iconRects = icons,
            labelSizes = List(9) { FabLabelSize(44f, 28f) },
            shownIndices = (0 until 9).toSet(),
            rowsPerColumn = 3,
            availableWidthDp = 274f,
            availableHeightDp = 262f,
        )

        val placed = placements.filterNotNull()
        assertEquals(9, placed.size)
        assertTrue(placed.all { it.top >= 0f && it.top + it.height <= 262f + 0.001f })
        val sorted = placed.sortedBy { it.top }
        sorted.zipWithNext().forEach { (above, below) ->
            assertTrue(above.top + above.height <= below.top + 0.001f)
        }
    }
}
