package com.hippo.ehviewer.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Test

/** 折叠态搜索胶囊文案优先级：已生效输入 > 页面标题 > 共用占位。 */
class SearchBarLabelTest {

    @Test
    fun `active search text wins over title and hint`() {
        assertEquals(
            "nakadashi",
            collapsedSearchLabel(searchText = "nakadashi", title = "历史", hint = "搜索 / 链接 / ID"),
        )
    }

    @Test
    fun `blank search text falls back to title`() {
        assertEquals(
            "标签名",
            collapsedSearchLabel(searchText = "   ", title = "标签名", hint = "搜标签"),
        )
    }

    @Test
    fun `blank search text and title fall back to hint`() {
        assertEquals(
            "搜索 / 链接 / ID",
            collapsedSearchLabel(searchText = "", title = null, hint = "搜索 / 链接 / ID"),
        )
        assertEquals(
            "搜标签",
            collapsedSearchLabel(searchText = "", title = " ", hint = "搜标签"),
        )
    }
}
