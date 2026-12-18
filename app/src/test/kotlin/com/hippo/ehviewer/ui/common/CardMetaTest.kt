package com.hippo.ehviewer.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** #9 列表卡片信息规则：页数/话数文案、作者、评分、进度与角标口径。 */
class CardMetaTest {

    @Test
    fun `页数未知时整段隐藏，不留 0P 或孤点`() {
        assertNull(pagesMetaText(0, null, "页", "话"))
        assertNull(pagesMetaText(-1, 0, "页", "话"))
        assertNull(joinMeta(null, "", "  "))
        assertEquals("中文", joinMeta(null, "", "中文"))
    }

    @Test
    fun `多话本与单本页数文案`() {
        assertEquals("12 话", pagesMetaText(0, 12, "页", "话"))
        assertEquals("12 话 · 300 页", pagesMetaText(300, 12, "页", "话"))
        assertEquals("300 页", pagesMetaText(300, null, "页", "话"))
        assertEquals("300 页", pagesMetaText(300, 0, "页", "话"))
    }

    @Test
    fun `单位跟随传入的本地化文案`() {
        assertEquals("12 ch", pagesMetaText(0, 12, "p", "ch"))
        assertEquals("12 ch · 300 p", pagesMetaText(300, 12, "p", "ch"))
        assertEquals("300 p", pagesMetaText(300, null, "p", "ch"))
    }

    @Test
    fun `作者为空或 Disowned 不显示`() {
        assertNull(visibleUploader(null))
        assertNull(visibleUploader(""))
        assertNull(visibleUploader("   "))
        assertNull(visibleUploader("(Disowned)"))
        assertNull(visibleUploader(" (disowned) "))
        assertEquals("someone", visibleUploader(" someone "))
    }

    @Test
    fun `无评分或零分不画星级`() {
        assertFalse(hasVisibleRating(0f))
        assertFalse(hasVisibleRating(-1f))
        assertFalse(hasVisibleRating(Float.NaN))
        assertTrue(hasVisibleRating(4.5f))
    }

    @Test
    fun `阅读进度：未读不画、部分画进度条、读完是 Finished`() {
        assertEquals(CardReadState.None, cardReadProgress(0, 20).state)
        assertEquals(CardReadState.None, cardReadProgress(5, 0).state)

        val partial = cardReadProgress(4, 20)
        assertEquals(CardReadState.Partial, partial.state)
        assertEquals(5f / 20f, partial.fraction, 0.0001f)

        val finished = cardReadProgress(19, 20)
        assertEquals(CardReadState.Finished, finished.state)
        // 进度超出总页数（源改版/脏数据）仍按读完处理
        assertEquals(CardReadState.Finished, cardReadProgress(30, 20).state)
        // 单页本：进度 0 沿用旧口径算未读，不再冒出进度条
        assertEquals(CardReadState.None, cardReadProgress(0, 1).state)
    }

    @Test
    fun `角标最多两个且已下载优先于读完`() {
        assertEquals(
            emptyList<CardStatusBadge>(),
            cardStatusBadges(downloaded = false, readState = CardReadState.None),
        )
        assertEquals(
            listOf(CardStatusBadge.FinishedRead),
            cardStatusBadges(downloaded = false, readState = CardReadState.Finished),
        )
        assertEquals(
            listOf(CardStatusBadge.Downloaded),
            cardStatusBadges(downloaded = true, readState = CardReadState.Partial),
        )
        assertEquals(
            listOf(CardStatusBadge.Downloaded, CardStatusBadge.FinishedRead),
            cardStatusBadges(downloaded = true, readState = CardReadState.Finished),
        )
        assertTrue(cardStatusBadges(true, CardReadState.Finished).size <= 2)
    }
}
