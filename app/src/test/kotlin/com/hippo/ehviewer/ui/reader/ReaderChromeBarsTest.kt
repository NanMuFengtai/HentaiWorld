package com.hippo.ehviewer.ui.reader

import com.hippo.ehviewer.ui.theme.ReaderSystemBarsOverrideState.Appearance
import org.junit.Assert.assertEquals
import org.junit.Test

/** 阅读器系统栏图标明暗：顶栏可见跟 chrome，隐藏跟画布；状态栏与导航栏同一套。 */
class ReaderChromeBarsTest {

    @Test
    fun `顶栏可见时深 chrome 用浅色图标、浅 chrome 用深色图标`() {
        assertEquals(
            Appearance(lightStatusBars = false, lightNavigationBars = false),
            readerSystemBarsAppearance(appbarVisible = true, chromeDark = true, canvasWhite = false),
        )
        assertEquals(
            Appearance(lightStatusBars = true, lightNavigationBars = true),
            readerSystemBarsAppearance(appbarVisible = true, chromeDark = false, canvasWhite = true),
        )
    }

    @Test
    fun `顶栏隐藏时图标跟随画布而不是 chrome 状态`() {
        // 白画布 = 深色图标（true），黑/灰画布 = 浅色图标（false）。
        assertEquals(
            Appearance(lightStatusBars = false, lightNavigationBars = false),
            readerSystemBarsAppearance(appbarVisible = false, chromeDark = false, canvasWhite = false),
        )
        assertEquals(
            Appearance(lightStatusBars = true, lightNavigationBars = true),
            readerSystemBarsAppearance(appbarVisible = false, chromeDark = true, canvasWhite = true),
        )
    }

    @Test
    fun `chrome 强制跟随画布时顶栏显隐切换不改变图标明暗`() {
        // ReaderScreen 用 rememberCanvasHwThemeState(bgColor != White)，chromeDark 恒等于 !canvasWhite。
        for (canvasWhite in listOf(true, false)) {
            val chromeDark = !canvasWhite
            assertEquals(
                readerSystemBarsAppearance(appbarVisible = true, chromeDark = chromeDark, canvasWhite = canvasWhite),
                readerSystemBarsAppearance(appbarVisible = false, chromeDark = chromeDark, canvasWhite = canvasWhite),
            )
        }
    }

    @Test
    fun `状态栏与导航栏始终同明暗`() {
        for (visible in listOf(true, false)) {
            for (canvasWhite in listOf(true, false)) {
                val appearance = readerSystemBarsAppearance(visible, chromeDark = !canvasWhite, canvasWhite = canvasWhite)
                assertEquals(appearance.lightStatusBars, appearance.lightNavigationBars)
            }
        }
    }
}
