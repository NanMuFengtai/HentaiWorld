package com.hippo.ehviewer.ui.tools

import org.junit.Assert.assertEquals
import org.junit.Test

/** 详情页「开始阅读 / 续读 / 重读」点进去实际该落在哪一页（0 基）。 */
class ProgressUiTest {

    @Test
    fun `未读或页数未知从第一页开始`() {
        assertEquals(0, readerEntryPage(null, 52))
        assertEquals(0, readerEntryPage(10, 0))
        assertEquals(0, readerEntryPage(0, 0))
    }

    @Test
    fun `读到一半从上次那一页继续`() {
        assertEquals(0, readerEntryPage(0, 52))
        assertEquals(17, readerEntryPage(17, 52))
        assertEquals(50, readerEntryPage(50, 52))
    }

    @Test
    fun `已经读到最后时文案是重读，点击回第一页`() {
        assertEquals(0, readerEntryPage(51, 52))
        // 上次页号超出当前总页数（换了页表/坏数据）也按重读回第一页
        assertEquals(0, readerEntryPage(99, 52))
        assertEquals(0, readerEntryPage(0, 1))
    }

    @Test
    fun `负页号不是有效进度，按未读回第一页`() {
        assertEquals(0, readerEntryPage(-1, 52))
    }
}
