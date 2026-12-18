package com.hippo.ehviewer.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 0 主题解析与色板单测（纯逻辑/纯色值，不依赖 Android Context）。
 *
 * 覆盖 docs/design/THEME-SKIN-1218.md §2.1 的解析顺序、§3 色板关键角色、纯黑覆盖、
 * 纸风忽略动态色/分类适配，以及非法皮肤值回落。
 */
class HwThemeTest {

    // ---------- resolveHwTheme ----------

    @Test
    fun `mode -1 follows system while forced light and dark ignore system`() {
        assertFalse(state(mode = -1, systemDark = false).dark)
        assertTrue(state(mode = -1, systemDark = true).dark)
        assertFalse("强制浅色不受系统深色影响", state(mode = 1, systemDark = true).dark)
        assertTrue("强制深色不受系统浅色影响", state(mode = 2, systemDark = false).dark)
    }

    @Test
    fun `pureBlack only takes effect while dark`() {
        assertFalse(state(mode = 1, systemDark = false, pureBlack = true).pureBlack)
        assertTrue(state(mode = 2, systemDark = false, pureBlack = true).pureBlack)
        assertFalse(state(mode = 2, systemDark = false, pureBlack = false).pureBlack)
        assertFalse("跟随系统浅色时纯黑不生效", state(mode = -1, systemDark = false, pureBlack = true).pureBlack)
        assertTrue("跟随系统深色时纯黑生效", state(mode = -1, systemDark = true, pureBlack = true).pureBlack)
    }

    @Test
    fun `paper ignores dynamic and harmonize while default keeps them`() {
        val paper = state(mode = 2, skin = "paper", pureBlack = true, dynamicColor = true, harmonize = true)
        assertEquals(HwSkin.PAPER, paper.skin)
        assertFalse("纸风固定蓝主色，不跟随壁纸动态色", paper.useDynamic)
        assertFalse("纸风分类胶囊不向主色混合", paper.harmonizeCategory)
        assertTrue("纸风深色仍可叠加纯黑", paper.pureBlack)

        val default = state(mode = 1, skin = "default", dynamicColor = true, harmonize = true)
        assertEquals(HwSkin.DEFAULT, default.skin)
        assertTrue(default.useDynamic)
        assertTrue(default.harmonizeCategory)

        val unsupported = state(mode = 1, skin = "default", dynamicColor = true, harmonize = true, dynamicSupported = false)
        assertFalse("平台不支持动态取色时不进入动态分支", unsupported.useDynamic)
        assertTrue(unsupported.harmonizeCategory)

        val off = state(mode = 1, skin = "default", dynamicColor = false, harmonize = false)
        assertFalse(off.useDynamic)
        assertFalse(off.harmonizeCategory)
    }

    @Test
    fun `unknown skin falls back to default`() {
        assertEquals(HwSkin.PAPER, HwSkin.fromPref("paper"))
        assertEquals(HwSkin.DEFAULT, HwSkin.fromPref("default"))
        assertEquals(HwSkin.DEFAULT, HwSkin.fromPref(null))
        assertEquals(HwSkin.DEFAULT, HwSkin.fromPref(""))
        assertEquals(HwSkin.DEFAULT, HwSkin.fromPref("neon"))
        assertEquals(HwSkin.DEFAULT, HwSkin.fromPref("PAPER"))

        val fallback = state(mode = 2, skin = "neon", dynamicColor = true, harmonize = true)
        assertEquals(HwSkin.DEFAULT, fallback.skin)
        assertTrue("非法 skin 回落后按默认皮肤解析", fallback.useDynamic)
        assertTrue(fallback.harmonizeCategory)
    }

    // ---------- 色板关键角色 ----------

    @Test
    fun `default light keeps brand colors and fills previously missing roles`() {
        val s = HwColors.DefaultLight
        assertEquals(Color(0xFFB23B68), s.primary)
        assertEquals(Color(0xFFF986B1), s.primaryContainer)
        assertEquals(Color(0xFFFBF5F5), s.background)
        assertEquals(Color(0xFF241A1E), s.onBackground)
        assertEquals(Color(0xFFFFFFFF), s.surface)
        assertEquals(Color(0xFFF2E9EB), s.secondaryContainer)
        assertEquals(Color(0xFF241A1E), s.onSecondaryContainer)
        assertEquals(Color(0xFFF2E9EB), s.surfaceContainerHigh)
        assertEquals(Color(0xFFECE2E5), s.surfaceContainerHighest)
        assertEquals(Color(0xFFEFE2EC), s.tertiaryContainer)
        assertEquals(Color(0xFF2A1B2A), s.onTertiaryContainer)
        assertEquals("outline 按 DESIGN-SPEC 归位为 OutlineStrong", Color(0xFFC9BBC0), s.outline)
        assertEquals("原 outline 色移到 outlineVariant", Color(0xFFE6DCDE), s.outlineVariant)
        assertEquals(Color(0xFFF9DEDC), s.errorContainer)
        assertEquals(Color(0xFF410E0B), s.onErrorContainer)
        assertEquals(Color(0xFFFFFFFF), s.onError)
        assertEquals(Color(0xFF322A2E), s.inverseSurface)
        assertEquals(Color(0xFFF8EFF1), s.inverseOnSurface)
        assertEquals(Color(0xFFF986B1), s.inversePrimary)
        assertEquals(Color(0xFF000000), s.scrim)
    }

    @Test
    fun `default dark keeps brand colors and fills previously missing roles`() {
        val s = HwColors.DefaultDark
        assertEquals(Color(0xFFF986B1), s.primary)
        assertEquals(Color(0xFF23101A), s.onPrimary)
        assertEquals(Color(0xFFB23B68), s.primaryContainer)
        assertEquals(Color(0xFFFFE3EC), s.onPrimaryContainer)
        assertEquals(Color(0xFF121114), s.background)
        assertEquals(Color(0xFF1A181C), s.surface)
        assertEquals(Color(0xFF0E0D10), s.surfaceContainerLowest)
        assertEquals(Color(0xFF161418), s.surfaceContainerLow)
        assertEquals(Color(0xFF1F1C21), s.surfaceContainer)
        assertEquals(Color(0xFF2A262C), s.surfaceContainerHigh)
        assertEquals(Color(0xFF322D34), s.surfaceContainerHighest)
        assertEquals(Color(0xFF3A2D33), s.secondaryContainer)
        assertEquals(Color(0xFFF5E3EA), s.onSecondaryContainer)
        assertEquals(Color(0xFF4A3350), s.tertiaryContainer)
        assertEquals(Color(0xFFF3DBF7), s.onTertiaryContainer)
        assertEquals(Color(0xFF4A444C), s.outline)
        assertEquals(Color(0xFF343038), s.outlineVariant)
        assertEquals(Color(0xFFF2786C), s.error)
        assertEquals(Color(0xFF3F0605), s.onError)
        assertEquals(Color(0xFF5C1A15), s.errorContainer)
        assertEquals(Color(0xFFFFDAD6), s.onErrorContainer)
        assertEquals(Color(0xFFF5F1F3), s.inverseSurface)
        assertEquals(Color(0xFF302A2D), s.inverseOnSurface)
        assertEquals(Color(0xFFB23B68), s.inversePrimary)
    }

    @Test
    fun `paper light matches the token table`() {
        val s = HwColors.PaperLight
        assertEquals(Color(0xFFF5F2EA), s.background)
        assertEquals(Color(0xFF1B1D21), s.onBackground)
        assertEquals(Color(0xFFFFFFFF), s.surface)
        assertEquals(Color(0xFF1B1D21), s.onSurface)
        assertEquals(Color(0xFF2B5FD9), s.primary)
        assertEquals(Color(0xFFFFFFFF), s.onPrimary)
        assertEquals(Color(0xFFDCE7FB), s.primaryContainer)
        assertEquals(Color(0xFF122B55), s.onPrimaryContainer)
        assertEquals(Color(0xFF565D6A), s.onSurfaceVariant)
        assertEquals(Color(0xFFE4E8F0), s.secondaryContainer)
        assertEquals(Color(0xFF1A2433), s.onSecondaryContainer)
        assertEquals(Color(0xFFEDE3CD), s.tertiaryContainer)
        assertEquals(Color(0xFF2C2414), s.onTertiaryContainer)
        assertEquals(Color(0xFFFFFFFF), s.surfaceContainerLowest)
        assertEquals(Color(0xFFFAF8F2), s.surfaceContainerLow)
        assertEquals(Color(0xFFF0EDE4), s.surfaceContainer)
        assertEquals(Color(0xFFEBE7DC), s.surfaceContainerHigh)
        assertEquals(Color(0xFFE4DFD2), s.surfaceContainerHighest)
        assertEquals(Color(0xFFB8B2A6), s.outline)
        assertEquals(Color(0xFFE2DDD2), s.outlineVariant)
        assertEquals(Color(0xFFB3261E), s.error)
        assertEquals(Color(0xFFFFFFFF), s.onError)
        assertEquals(Color(0xFFF9DEDC), s.errorContainer)
        assertEquals(Color(0xFF410E0B), s.onErrorContainer)
        assertEquals(Color(0xFF2E3035), s.inverseSurface)
        assertEquals(Color(0xFFF2F0EB), s.inverseOnSurface)
        assertEquals(Color(0xFFA9C4FF), s.inversePrimary)
        assertEquals(Color(0xFF000000), s.scrim)
    }

    @Test
    fun `paper dark matches the token table`() {
        val s = HwColors.PaperDark
        assertEquals(Color(0xFF131519), s.background)
        assertEquals(Color(0xFFE9EBEF), s.onBackground)
        assertEquals(Color(0xFF1C1F25), s.surface)
        assertEquals(Color(0xFFE9EBEF), s.onSurface)
        assertEquals(Color(0xFF8DB4FF), s.primary)
        assertEquals(Color(0xFF0A1D3D), s.onPrimary)
        assertEquals(Color(0xFF1D3A6B), s.primaryContainer)
        assertEquals(Color(0xFFD6E3FF), s.onPrimaryContainer)
        assertEquals(Color(0xFFA9B0BC), s.onSurfaceVariant)
        assertEquals(Color(0xFF2E3A4F), s.secondaryContainer)
        assertEquals(Color(0xFFDCE3F0), s.onSecondaryContainer)
        assertEquals(Color(0xFF4D4020), s.tertiaryContainer)
        assertEquals(Color(0xFFF5E3B8), s.onTertiaryContainer)
        assertEquals(Color(0xFF0D0F13), s.surfaceContainerLowest)
        assertEquals(Color(0xFF181B20), s.surfaceContainerLow)
        assertEquals(Color(0xFF22262D), s.surfaceContainer)
        assertEquals(Color(0xFF272B33), s.surfaceContainerHigh)
        assertEquals(Color(0xFF2F343D), s.surfaceContainerHighest)
        assertEquals(Color(0xFF596170), s.outline)
        assertEquals(Color(0xFF2B3038), s.outlineVariant)
        assertEquals(Color(0xFFFFB4AB), s.error)
        assertEquals(Color(0xFF690005), s.onError)
        assertEquals(Color(0xFF93000A), s.errorContainer)
        assertEquals(Color(0xFFFFDAD6), s.onErrorContainer)
        assertEquals(Color(0xFFE3E5E8), s.inverseSurface)
        assertEquals(Color(0xFF2A2E33), s.inverseOnSurface)
        assertEquals(Color(0xFF2B5FD9), s.inversePrimary)
        assertEquals(Color(0xFF000000), s.scrim)
    }

    // ---------- 组合矩阵 + 纯黑覆盖 ----------

    @Test
    fun `schemeFor covers the combination matrix`() {
        assertEquals(HwColors.DefaultLight, schemeFor(state(mode = -1, systemDark = false)))
        assertEquals(HwColors.DefaultDark, schemeFor(state(mode = -1, systemDark = true)))
        assertEquals(HwColors.DefaultLight, schemeFor(state(mode = 1, systemDark = true)))
        assertEquals(HwColors.DefaultDark, schemeFor(state(mode = 2, systemDark = false)))
        assertEquals(HwColors.PaperLight, schemeFor(state(mode = -1, systemDark = false, skin = "paper")))
        assertEquals(HwColors.PaperDark, schemeFor(state(mode = -1, systemDark = true, skin = "paper")))
        assertEquals(HwColors.PaperLight, schemeFor(state(mode = 1, systemDark = true, skin = "paper")))
        assertEquals(HwColors.PaperDark, schemeFor(state(mode = 2, systemDark = false, skin = "paper")))
        assertEquals(
            "纸风忽略动态色/分类适配：仍拿到静态纸风色板",
            HwColors.PaperDark,
            schemeFor(state(mode = 2, skin = "paper", dynamicColor = true, harmonize = true)),
        )
    }

    @Test
    fun `pure black overrides default dark surfaces but keeps brand and semantic colors`() {
        val s = schemeFor(state(mode = 2, skin = "default", pureBlack = true))
        assertEquals(Color(0xFF000000), s.background)
        assertEquals(Color(0xFF000000), s.surface)
        assertEquals(Color(0xFF000000), s.surfaceContainerLowest)
        assertEquals(Color(0xFF0B0A0C), s.surfaceContainerLow)
        assertEquals(Color(0xFF121014), s.surfaceContainer)
        assertEquals(Color(0xFF1A171C), s.surfaceContainerHigh)
        assertEquals(Color(0xFF221E24), s.surfaceContainerHighest)
        assertEquals(Color(0xFF1F1C21), s.surfaceVariant)
        assertEquals(Color(0xFFFFFFFF), s.onBackground)
        assertEquals(Color(0xFFFFFFFF), s.onSurface)
        assertEquals("主色仍是品牌粉", Color(0xFFF986B1), s.primary)
        assertEquals("主色容器不变", Color(0xFFB23B68), s.primaryContainer)
        assertEquals("语义错误色不变", Color(0xFFF2786C), s.error)
    }

    @Test
    fun `pure black overrides paper dark surfaces and outlines but keeps blue primary`() {
        val s = schemeFor(state(mode = 2, skin = "paper", pureBlack = true))
        assertEquals(Color(0xFF000000), s.background)
        assertEquals(Color(0xFF0E1115), s.surface)
        assertEquals(Color(0xFF000000), s.surfaceContainerLowest)
        assertEquals(Color(0xFF080A0D), s.surfaceContainerLow)
        assertEquals(Color(0xFF12161B), s.surfaceContainer)
        assertEquals(Color(0xFF181C22), s.surfaceContainerHigh)
        assertEquals(Color(0xFF20252D), s.surfaceContainerHighest)
        assertEquals(Color(0xFF1A1E25), s.surfaceVariant)
        assertEquals(Color(0xFF4B5360), s.outline)
        assertEquals(Color(0xFF252A32), s.outlineVariant)
        assertEquals(Color(0xFFF0F1F4), s.onBackground)
        assertEquals(Color(0xFFF0F1F4), s.onSurface)
        assertEquals(Color(0xFF8DB4FF), s.primary)
        assertEquals(Color(0xFF1D3A6B), s.primaryContainer)
        assertEquals(Color(0xFFFFB4AB), s.error)
    }

    @Test
    fun `pure black is ignored in light mode even if state is constructed directly`() {
        assertEquals(
            HwColors.PaperLight,
            schemeFor(HwThemeState(dark = false, skin = HwSkin.PAPER, pureBlack = true, useDynamic = false, harmonizeCategory = false)),
        )
        assertEquals(
            HwColors.DefaultLight,
            schemeFor(HwThemeState(dark = false, skin = HwSkin.DEFAULT, pureBlack = true, useDynamic = false, harmonizeCategory = false)),
        )
    }

    @Test
    fun `scrim alpha and paper extra colors match the design tables`() {
        assertEquals(0.9f, scrimAlpha(state(mode = 1)), 0.0001f)
        assertEquals(0.5f, scrimAlpha(state(mode = 2)), 0.0001f)
        assertEquals(0.32f, scrimAlpha(state(mode = 1, skin = "paper")), 0.0001f)
        assertEquals(0.55f, scrimAlpha(state(mode = 2, skin = "paper")), 0.0001f)

        val lightExtra = extraColorsFor(state(mode = 1, skin = "paper"))
        assertEquals(Color(0xFF2E7D4F), lightExtra.success)
        assertEquals(Color(0xFFD7EFE0), lightExtra.successContainer)
        assertEquals(Color(0xFF0D3B22), lightExtra.onSuccessContainer)
        assertEquals(Color(0xFF7A5200), lightExtra.warning)
        assertEquals(Color(0xFFF6E2B8), lightExtra.warningContainer)
        assertEquals(Color(0xFF2E2100), lightExtra.onWarningContainer)

        val darkExtra = extraColorsFor(state(mode = 2, skin = "paper"))
        assertEquals(Color(0xFF7FD6A3), darkExtra.success)
        assertEquals(Color(0xFF14502F), darkExtra.successContainer)
        assertEquals(Color(0xFFC5F3D8), darkExtra.onSuccessContainer)
        assertEquals(Color(0xFFE9C46A), darkExtra.warning)
        assertEquals(Color(0xFF55430F), darkExtra.warningContainer)
        assertEquals(Color(0xFFFCE4A6), darkExtra.onWarningContainer)
    }

    private fun state(
        mode: Int,
        systemDark: Boolean = false,
        skin: String = "default",
        pureBlack: Boolean = false,
        dynamicColor: Boolean = false,
        harmonize: Boolean = false,
        dynamicSupported: Boolean = true,
    ): HwThemeState = resolveHwTheme(
        mode = mode,
        systemDark = systemDark,
        skin = skin,
        pureBlack = pureBlack,
        dynamicColor = dynamicColor,
        harmonize = harmonize,
        dynamicSupported = dynamicSupported,
    )
}
