package com.hippo.ehviewer.ui.main

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 右下菜单条目顺序：站点操作 → 分类 → 历史 → 收藏 → 下载 → 设置。
 * 单列时 index 0 在最上、末尾最靠主按钮；多列时 FabLayout 按这个线性顺序从右列往左列连续分列。
 */
class QuickMenuOrderTest {

    private fun item(label: String) = QuickMenuItem(Icons.Default.Settings, label) {}

    @Test
    fun `固定入口排在站点操作和分类之后`() {
        val go = listOf("history", "favourite", "downloads", "settings").map(::item)
        val page = listOf("random", "refresh", "go_to", "last").map(::item)
        val extra = listOf("category").map(::item)

        assertEquals(
            listOf("random", "refresh", "go_to", "last", "category", "history", "favourite", "downloads", "settings"),
            quickMenuOrder(goItems = go, pageItems = page, extraItems = extra).map(QuickMenuItem::label),
        )
    }

    @Test
    fun `没有本页操作时分类仍在固定入口之上`() {
        val go = listOf("history", "favourite", "downloads", "settings").map(::item)
        val extra = listOf("category").map(::item)

        assertEquals(
            listOf("category", "history", "favourite", "downloads", "settings"),
            quickMenuOrder(goItems = go, pageItems = emptyList(), extraItems = extra).map(QuickMenuItem::label),
        )
    }
}
