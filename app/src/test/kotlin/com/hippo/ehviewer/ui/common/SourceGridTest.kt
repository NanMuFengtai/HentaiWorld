package com.hippo.ehviewer.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

/** #8a 五源列表/搜索网格/禁漫收藏的统一列数与间距口径。 */
class SourceGridTest {

    @Test
    fun `手机与横屏宽度按 104dp 最小格宽得到预期列数`() {
        assertEquals(2, sourceGridColumnCount(320))
        assertEquals(3, sourceGridColumnCount(360))
        assertEquals(4, sourceGridColumnCount(480))
        assertEquals(6, sourceGridColumnCount(720))
    }

    @Test
    fun `极窄或扣完留白为负时至少 1 列，宽屏自然增列`() {
        assertEquals(1, sourceGridColumnCount(200))
        assertEquals(1, sourceGridColumnCount(0))
        assertEquals(17, sourceGridColumnCount(2000))
    }

    @Test
    fun `留白改变可用宽度时列数随之变化`() {
        // 360 宽扣 2×12 后 336 → 3 列；扣 2×60 后 240 → 2 列
        assertEquals(3, sourceGridColumnCount(360, paddingDp = 12))
        assertEquals(2, sourceGridColumnCount(360, paddingDp = 60))
    }
}
