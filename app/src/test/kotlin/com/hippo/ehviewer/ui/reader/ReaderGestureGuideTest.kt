package com.hippo.ehviewer.ui.reader

import eu.kanade.tachiyomi.ui.reader.setting.ReadingModeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** #20 首次手势引导的纯逻辑：实际绑定→左中右短名、RTL/自定义/条漫、签名重置。 */
class ReaderGestureGuideTest {

    private fun binding(
        mode: ReadingModeType,
        storedReadingModePref: Int = mode.prefValue,
        pagerNav: Int = 0,
        pagerInvert: Int = 0,
        webtoonNav: Int = 0,
        webtoonInvert: Int = 0,
        tapZone: TapZoneConfig = TapZoneConfig(),
    ) = ReaderGestureGuideBinding(
        readingMode = mode,
        storedReadingModePref = storedReadingModePref,
        pagerNav = pagerNav,
        pagerInvert = pagerInvert,
        webtoonNav = webtoonNav,
        webtoonInvert = webtoonInvert,
        tapZone = tapZone,
    )

    @Test
    fun defaultPagerZonesFollowActualReadingDirection() {
        val ltr = readerGestureGuideZones(binding(ReadingModeType.LEFT_TO_RIGHT))
        assertFalse(ltr.isWebtoon)
        assertEquals(TapZoneAction.PREV, ltr.left)
        assertEquals(TapZoneAction.MENU, ltr.center)
        assertEquals(TapZoneAction.NEXT, ltr.right)

        // 默认阅读方向是 RIGHT_TO_LEFT：实际点左缘是下一页、右缘是上一页，引导必须照实显示。
        val rtl = readerGestureGuideZones(binding(ReadingModeType.RIGHT_TO_LEFT))
        assertFalse(rtl.isWebtoon)
        assertEquals(TapZoneAction.NEXT, rtl.left)
        assertEquals(TapZoneAction.MENU, rtl.center)
        assertEquals(TapZoneAction.PREV, rtl.right)

        val twoPageReversed = readerGestureGuideZones(binding(ReadingModeType.TWO_PAGE_REVERSED))
        assertEquals(TapZoneAction.NEXT, twoPageReversed.left)
        assertEquals(TapZoneAction.PREV, twoPageReversed.right)
    }

    @Test
    fun customTapZoneShowsConfiguredBindingsAndHidesUnbound() {
        val config = TapZoneConfig(
            edgePercent = 25,
            left = TapZoneAction.MENU,
            center = TapZoneAction.PREV,
            right = TapZoneAction.NONE,
        )
        val zones = readerGestureGuideZones(binding(ReadingModeType.RIGHT_TO_LEFT, pagerNav = 6, tapZone = config))
        assertFalse(zones.isWebtoon)
        // 自定义区域是语义动作，不随 RTL 反转；未绑定（NONE）保持为空，不画文字。
        assertEquals(TapZoneAction.MENU, zones.left)
        assertEquals(TapZoneAction.PREV, zones.center)
        assertEquals(TapZoneAction.NONE, zones.right)

        val zeroEdges = readerGestureGuideZones(
            binding(ReadingModeType.LEFT_TO_RIGHT, pagerNav = 6, tapZone = config.copy(edgePercent = 0)),
        )
        assertEquals(TapZoneAction.NONE, zeroEdges.left)
        assertEquals(TapZoneAction.PREV, zeroEdges.center)
        assertEquals(TapZoneAction.NONE, zeroEdges.right)

        val inverted = readerGestureGuideZones(
            binding(
                ReadingModeType.LEFT_TO_RIGHT,
                pagerNav = 6,
                pagerInvert = 1,
                tapZone = config.copy(left = TapZoneAction.PREV, right = TapZoneAction.NEXT),
            ),
        )
        assertEquals(TapZoneAction.NEXT, inverted.left)
        assertEquals(TapZoneAction.PREV, inverted.right)
    }

    @Test
    fun webtoonShowsSingleMenuBandOnly() {
        for (mode in listOf(ReadingModeType.WEBTOON, ReadingModeType.CONTINUOUS_VERTICAL)) {
            val zones = readerGestureGuideZones(binding(mode, pagerNav = 6))
            assertTrue(zones.isWebtoon)
            assertEquals(TapZoneAction.NONE, zones.left)
            assertEquals(TapZoneAction.MENU, zones.center)
            assertEquals(TapZoneAction.NONE, zones.right)
        }
    }

    @Test
    fun presetModesUseTheirRealRegions() {
        val vertical = readerGestureGuideZones(binding(ReadingModeType.VERTICAL))
        assertEquals(TapZoneAction.PREV, vertical.left)
        assertEquals(TapZoneAction.MENU, vertical.center)
        assertEquals(TapZoneAction.NEXT, vertical.right)

        val disabled = readerGestureGuideZones(binding(ReadingModeType.LEFT_TO_RIGHT, pagerNav = 5))
        assertEquals(TapZoneAction.MENU, disabled.left)
        assertEquals(TapZoneAction.MENU, disabled.center)
        assertEquals(TapZoneAction.MENU, disabled.right)
    }

    @Test
    fun firstVisitShownOnceAndBindingChangeResets() {
        val base = binding(ReadingModeType.RIGHT_TO_LEFT)
        val signature = readerGestureGuideSignature(base)
        var stored = ""

        // 首次进入：没有看过标记 -> 显示；记下签名后 -> 不再显示。
        assertTrue(shouldShowReaderGestureGuide(stored, signature))
        stored = signature
        assertFalse(shouldShowReaderGestureGuide(stored, signature))

        // 切换左右阅读方向、点按区域绑定、任意相关设置变化都会产生新签名并重新引导一次。
        assertNotEquals(signature, readerGestureGuideSignature(binding(ReadingModeType.LEFT_TO_RIGHT)))
        assertNotEquals(
            signature,
            readerGestureGuideSignature(base.copy(tapZone = TapZoneConfig(left = TapZoneAction.MENU))),
        )
        assertNotEquals(signature, readerGestureGuideSignature(base.copy(pagerNav = 6)))
        assertNotEquals(signature, readerGestureGuideSignature(base.copy(pagerInvert = 1)))
        assertNotEquals(signature, readerGestureGuideSignature(base.copy(webtoonNav = 1)))
        assertNotEquals(signature, readerGestureGuideSignature(base.copy(webtoonInvert = 2)))
        assertNotEquals(
            signature,
            readerGestureGuideSignature(base.copy(tapZone = TapZoneConfig(edgePercent = 30))),
        )
        assertNotEquals(
            signature,
            readerGestureGuideSignature(base.copy(tapZone = TapZoneConfig(center = TapZoneAction.NEXT))),
        )
        assertNotEquals(
            signature,
            readerGestureGuideSignature(base.copy(tapZone = TapZoneConfig(right = TapZoneAction.MENU))),
        )
        assertEquals(signature, readerGestureGuideSignature(binding(ReadingModeType.RIGHT_TO_LEFT)))

        val changed = readerGestureGuideSignature(binding(ReadingModeType.LEFT_TO_RIGHT))
        assertTrue(shouldShowReaderGestureGuide(stored, changed))
    }

    @Test
    fun signatureFollowsStoredReadingModeNotResolvedBookMode() {
        // 同一 DEFAULT 设置（原始偏好 0）：一本解析成条漫、一本解析成翻页，签名必须相同，换书不重弹。
        val webtoonBook = binding(ReadingModeType.WEBTOON, storedReadingModePref = 0)
        val pagerBook = binding(ReadingModeType.RIGHT_TO_LEFT, storedReadingModePref = 0)
        assertEquals(readerGestureGuideSignature(webtoonBook), readerGestureGuideSignature(pagerBook))
        // 分区展示仍跟随有效阅读模式。
        assertTrue(readerGestureGuideZones(webtoonBook).isWebtoon)
        assertFalse(readerGestureGuideZones(pagerBook).isWebtoon)
        // 真正改了存储的阅读模式后签名变化，下次进入重弹一次。
        val storedRtl = binding(ReadingModeType.RIGHT_TO_LEFT, storedReadingModePref = ReadingModeType.RIGHT_TO_LEFT.prefValue)
        assertTrue(
            shouldShowReaderGestureGuide(
                readerGestureGuideSignature(pagerBook),
                readerGestureGuideSignature(storedRtl),
            ),
        )
        assertNotEquals(readerGestureGuideSignature(webtoonBook), readerGestureGuideSignature(storedRtl))
    }

    @Test
    fun accessibilityTextMergesZonesAndHints() {
        val pagerZones = ReaderGestureGuideZones(
            isWebtoon = false,
            left = TapZoneAction.PREV,
            center = TapZoneAction.MENU,
            right = TapZoneAction.NEXT,
        )
        assertEquals(
            "左侧 上一页, 中间 菜单, 右侧 下一页, 双击缩放 · 长按更多操作, 轻点任意处开始",
            readerGestureGuideA11yText(
                zones = pagerZones,
                zoneLeftLabel = "左侧",
                zoneCenterLabel = "中间",
                zoneRightLabel = "右侧",
                prevLabel = "上一页",
                menuLabel = "菜单",
                nextLabel = "下一页",
                hints = "双击缩放 · 长按更多操作",
                tapAnywhere = "轻点任意处开始",
            ),
        )
        val webtoonZones = ReaderGestureGuideZones(
            isWebtoon = true,
            left = TapZoneAction.NONE,
            center = TapZoneAction.MENU,
            right = TapZoneAction.NONE,
        )
        val webtoonText = readerGestureGuideA11yText(
            zones = webtoonZones,
            zoneLeftLabel = "左侧",
            zoneCenterLabel = "中间",
            zoneRightLabel = "右侧",
            prevLabel = "上一页",
            menuLabel = "菜单",
            nextLabel = "下一页",
            hints = "双击缩放 · 长按更多操作",
            tapAnywhere = "轻点任意处开始",
        )
        assertEquals("菜单, 双击缩放 · 长按更多操作, 轻点任意处开始", webtoonText)
        assertFalse(webtoonText.contains("上一页"))
        assertFalse(webtoonText.contains("下一页"))

        // 未绑定/隐藏的区域不读位置词；RTL 时左右实际动作跟随互换。
        val rtlZones = ReaderGestureGuideZones(
            isWebtoon = false,
            left = TapZoneAction.NEXT,
            center = TapZoneAction.MENU,
            right = TapZoneAction.PREV,
        )
        assertEquals(
            "左侧 下一页, 中间 菜单, 右侧 上一页, 双击缩放 · 长按更多操作, 轻点任意处开始",
            readerGestureGuideA11yText(
                zones = rtlZones,
                zoneLeftLabel = "左侧",
                zoneCenterLabel = "中间",
                zoneRightLabel = "右侧",
                prevLabel = "上一页",
                menuLabel = "菜单",
                nextLabel = "下一页",
                hints = "双击缩放 · 长按更多操作",
                tapAnywhere = "轻点任意处开始",
            ),
        )
        val oneBound = ReaderGestureGuideZones(
            isWebtoon = false,
            left = TapZoneAction.NONE,
            center = TapZoneAction.MENU,
            right = TapZoneAction.NONE,
        )
        assertEquals(
            "中间 菜单, 双击缩放 · 长按更多操作, 轻点任意处开始",
            readerGestureGuideA11yText(
                zones = oneBound,
                zoneLeftLabel = "左侧",
                zoneCenterLabel = "中间",
                zoneRightLabel = "右侧",
                prevLabel = "上一页",
                menuLabel = "菜单",
                nextLabel = "下一页",
                hints = "双击缩放 · 长按更多操作",
                tapAnywhere = "轻点任意处开始",
            ),
        )
    }
}
