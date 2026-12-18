package com.hippo.ehviewer.ui.screen.htmanga

import com.hippo.ehviewer.htmanga.htmangaCardMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 绅士漫画卡片第二行文案：不显示 0P，仍保留原有后缀。 */
class HtmangaCardTextTest {

    @Test
    fun `合集有总页数时显示话数和总页数再加 kind`() {
        assertEquals(
            "6 话 · 840 页 · 短篇",
            htmangaCardText(htmangaCardMeta(840, 6), "短篇"),
        )
    }

    @Test
    fun `合集未知总页数时只显示话数，普通本显示页数`() {
        assertEquals("6 话", htmangaCardText(htmangaCardMeta(0, 6), null))
        assertEquals("62 页 · 短篇", htmangaCardText(htmangaCardMeta(62, null), "短篇"))
        assertEquals("6 ch · 840 p", htmangaCardText(htmangaCardMeta(840, 6, "p", "ch"), null))
    }

    @Test
    fun `主文案未知时隐藏页数但保留后缀`() {
        assertEquals("短篇", htmangaCardText(htmangaCardMeta(0, null), "短篇"))
    }

    @Test
    fun `主文案和后缀都为空时整行不显示`() {
        assertNull(htmangaCardText(htmangaCardMeta(0, null), null))
        assertNull(htmangaCardText(htmangaCardMeta(0, null), "   "))
    }
}
