package com.hippo.ehviewer.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** 换肤选择：默认品牌粉 / 极简纸风。存储值见 [prefValue]。 */
enum class HwSkin(val prefValue: String) {
    DEFAULT("default"),
    PAPER("paper"),
    ;

    companion object {
        /** `theme_skin` 的存储值 → 皮肤；缺失或非法值一律回落默认皮肤，不回写存储。 */
        fun fromPref(value: String?): HwSkin = entries.firstOrNull { it.prefValue == value } ?: DEFAULT
    }
}

/**
 * 主题解析后的单一真源（docs/design/THEME-SKIN-1218.md §2.1）。
 *
 * 所有字段都是**生效值**：
 * - [dark]：最终深浅（模式 -1 跟随系统 / 1 浅 / 2 深）；
 * - [pureBlack]：仅在深色时为 true；浅色时强制 false；
 * - [useDynamic]：仅 DEFAULT 皮肤、开关打开且平台支持时为 true；PAPER 恒为 false；
 * - [harmonizeCategory]：仅 DEFAULT 皮肤且开关打开时为 true；PAPER 恒为 false。
 *
 * 用户原始设置值（含纸风下仍保留的动态取色/分类适配开关）不在 state 里，改回默认皮肤自然恢复。
 */
data class HwThemeState(
    val dark: Boolean,
    val skin: HwSkin,
    val pureBlack: Boolean,
    val useDynamic: Boolean,
    val harmonizeCategory: Boolean,
) {
    companion object {
        /** Provider 外的兜底状态（正常启动都会由 [rememberHwThemeState] 覆盖）。 */
        val Default = HwThemeState(
            dark = false,
            skin = HwSkin.DEFAULT,
            pureBlack = false,
            useDynamic = false,
            harmonizeCategory = true,
        )
    }
}

/** 由原始设置值解析出生效的主题状态（纯函数，可主机单测）。 */
fun resolveHwTheme(
    mode: Int,
    systemDark: Boolean,
    skin: String,
    pureBlack: Boolean,
    dynamicColor: Boolean,
    harmonize: Boolean,
    dynamicSupported: Boolean = true,
): HwThemeState = resolveHwTheme(
    mode = mode,
    systemDark = systemDark,
    skin = HwSkin.fromPref(skin),
    pureBlack = pureBlack,
    dynamicColor = dynamicColor,
    harmonize = harmonize,
    dynamicSupported = dynamicSupported,
)

/** 同上，皮肤已经是枚举（非法值在 [HwSkin.fromPref] 已回落 DEFAULT）。 */
fun resolveHwTheme(
    mode: Int,
    systemDark: Boolean,
    skin: HwSkin,
    pureBlack: Boolean,
    dynamicColor: Boolean,
    harmonize: Boolean,
    dynamicSupported: Boolean = true,
): HwThemeState {
    val dark = when (mode) {
        2 -> true
        1 -> false
        else -> systemDark
    }
    val isDefault = skin == HwSkin.DEFAULT
    return HwThemeState(
        dark = dark,
        skin = skin,
        pureBlack = dark && pureBlack,
        useDynamic = isDefault && dynamicColor && dynamicSupported,
        harmonizeCategory = isDefault && harmonize,
    )
}

/**
 * 色板令牌（docs/design/THEME-SKIN-1218.md §3）。
 *
 * DefaultLight/DefaultDark 是旧品牌粉方案加上文档 §3 列出的缺失角色；PaperLight/PaperDark
 * 是完整纸风方案。纯黑是深色方案上的覆盖层（[withPureBlack]），不单独成为一套主色板。
 */
object HwColors {
    /** 默认皮肤浅色：保留现有品牌粉 12 个角色，按文档补全缺失角色并把 outline 归位。 */
    val DefaultLight: ColorScheme = lightColorScheme(
        primary = Color(0xFFB23B68),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF986B1),
        onPrimaryContainer = Color(0xFF23101A),
        secondary = Color(0xFF7A5E68),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF2E9EB),
        onSecondaryContainer = Color(0xFF241A1E),
        tertiary = Color(0xFF6C5B6E),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEFE2EC),
        onTertiaryContainer = Color(0xFF2A1B2A),
        background = Color(0xFFFBF5F5),
        onBackground = Color(0xFF241A1E),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF241A1E),
        surfaceVariant = Color(0xFFF2E9EB),
        onSurfaceVariant = Color(0xFF6B5C62),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFAF5F5),
        surfaceContainer = Color(0xFFF7F0F1),
        surfaceContainerHigh = Color(0xFFF2E9EB),
        surfaceContainerHighest = Color(0xFFECE2E5),
        outline = Color(0xFFC9BBC0),
        outlineVariant = Color(0xFFE6DCDE),
        error = Color(0xFFB3372F),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
        inverseSurface = Color(0xFF322A2E),
        inverseOnSurface = Color(0xFFF8EFF1),
        inversePrimary = Color(0xFFF986B1),
        scrim = Color(0xFF000000),
    )

    /** 默认皮肤深色：保留现有深色角色，按文档补全缺失角色。 */
    val DefaultDark: ColorScheme = darkColorScheme(
        primary = Color(0xFFF986B1),
        onPrimary = Color(0xFF23101A),
        primaryContainer = Color(0xFFB23B68),
        onPrimaryContainer = Color(0xFFFFE3EC),
        secondary = Color(0xFFC9B7BE),
        onSecondary = Color(0xFF2D2025),
        secondaryContainer = Color(0xFF3A2D33),
        onSecondaryContainer = Color(0xFFF5E3EA),
        tertiary = Color(0xFFD4B6D6),
        onTertiary = Color(0xFF3A2340),
        tertiaryContainer = Color(0xFF4A3350),
        onTertiaryContainer = Color(0xFFF3DBF7),
        background = Color(0xFF121114),
        onBackground = Color(0xFFF5F1F3),
        surface = Color(0xFF1A181C),
        onSurface = Color(0xFFF5F1F3),
        surfaceVariant = Color(0xFF221F24),
        onSurfaceVariant = Color(0xFFB9B2B8),
        surfaceContainerLowest = Color(0xFF0E0D10),
        surfaceContainerLow = Color(0xFF161418),
        surfaceContainer = Color(0xFF1F1C21),
        surfaceContainerHigh = Color(0xFF2A262C),
        surfaceContainerHighest = Color(0xFF322D34),
        outline = Color(0xFF4A444C),
        outlineVariant = Color(0xFF343038),
        error = Color(0xFFF2786C),
        onError = Color(0xFF3F0605),
        errorContainer = Color(0xFF5C1A15),
        onErrorContainer = Color(0xFFFFDAD6),
        inverseSurface = Color(0xFFF5F1F3),
        inverseOnSurface = Color(0xFF302A2D),
        inversePrimary = Color(0xFFB23B68),
        scrim = Color(0xFF000000),
    )

    /** 极简纸风浅色：暖米白底 + 白卡 + 墨蓝主色（§3.1 全套）。 */
    val PaperLight: ColorScheme = lightColorScheme(
        primary = Color(0xFF2B5FD9),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDCE7FB),
        onPrimaryContainer = Color(0xFF122B55),
        secondary = Color(0xFF53627C),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE4E8F0),
        onSecondaryContainer = Color(0xFF1A2433),
        tertiary = Color(0xFF6B5B3E),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEDE3CD),
        onTertiaryContainer = Color(0xFF2C2414),
        background = Color(0xFFF5F2EA),
        onBackground = Color(0xFF1B1D21),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1B1D21),
        surfaceVariant = Color(0xFFEFEBE2),
        onSurfaceVariant = Color(0xFF565D6A),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFAF8F2),
        surfaceContainer = Color(0xFFF0EDE4),
        surfaceContainerHigh = Color(0xFFEBE7DC),
        surfaceContainerHighest = Color(0xFFE4DFD2),
        outline = Color(0xFFB8B2A6),
        outlineVariant = Color(0xFFE2DDD2),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
        inverseSurface = Color(0xFF2E3035),
        inverseOnSurface = Color(0xFFF2F0EB),
        inversePrimary = Color(0xFFA9C4FF),
        scrim = Color(0xFF000000),
    )

    /** 极简纸风深色：墨蓝碳灰，不是纯黑（§3.2 全套）。 */
    val PaperDark: ColorScheme = darkColorScheme(
        primary = Color(0xFF8DB4FF),
        onPrimary = Color(0xFF0A1D3D),
        primaryContainer = Color(0xFF1D3A6B),
        onPrimaryContainer = Color(0xFFD6E3FF),
        secondary = Color(0xFFB9C4D9),
        onSecondary = Color(0xFF253044),
        secondaryContainer = Color(0xFF2E3A4F),
        onSecondaryContainer = Color(0xFFDCE3F0),
        tertiary = Color(0xFFD9C48C),
        onTertiary = Color(0xFF3B2F0A),
        tertiaryContainer = Color(0xFF4D4020),
        onTertiaryContainer = Color(0xFFF5E3B8),
        background = Color(0xFF131519),
        onBackground = Color(0xFFE9EBEF),
        surface = Color(0xFF1C1F25),
        onSurface = Color(0xFFE9EBEF),
        surfaceVariant = Color(0xFF2A2E36),
        onSurfaceVariant = Color(0xFFA9B0BC),
        surfaceContainerLowest = Color(0xFF0D0F13),
        surfaceContainerLow = Color(0xFF181B20),
        surfaceContainer = Color(0xFF22262D),
        surfaceContainerHigh = Color(0xFF272B33),
        surfaceContainerHighest = Color(0xFF2F343D),
        outline = Color(0xFF596170),
        outlineVariant = Color(0xFF2B3038),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        inverseSurface = Color(0xFFE3E5E8),
        inverseOnSurface = Color(0xFF2A2E33),
        inversePrimary = Color(0xFF2B5FD9),
        scrim = Color(0xFF000000),
    )

    /** 纸风成功/警告等扩展语义色（ColorScheme 里没有的角色；后续页面按需取）。 */
    val PaperLightExtra = HwExtraColors(
        success = Color(0xFF2E7D4F),
        successContainer = Color(0xFFD7EFE0),
        onSuccessContainer = Color(0xFF0D3B22),
        warning = Color(0xFF7A5200),
        warningContainer = Color(0xFFF6E2B8),
        onWarningContainer = Color(0xFF2E2100),
    )

    val PaperDarkExtra = HwExtraColors(
        success = Color(0xFF7FD6A3),
        successContainer = Color(0xFF14502F),
        onSuccessContainer = Color(0xFFC5F3D8),
        warning = Color(0xFFE9C46A),
        warningContainer = Color(0xFF55430F),
        onWarningContainer = Color(0xFFFCE4A6),
    )
}

/** 纸风文档 §3.1/§3.2 的 success / warning 系列；默认皮肤暂无文档定义，沿用纸风语义色。 */
data class HwExtraColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
)

/**
 * 纯黑覆盖层（§3.3）：只替换表面/底/描边组与正文色，主色与语义色保持原样。
 * 只在深色状态下使用（[schemeFor] 已保证 state.dark && state.pureBlack）。
 */
fun ColorScheme.withPureBlack(skin: HwSkin): ColorScheme = when (skin) {
    HwSkin.DEFAULT -> copy(
        background = Color(0xFF000000),
        surface = Color(0xFF000000),
        surfaceContainerLowest = Color(0xFF000000),
        surfaceContainerLow = Color(0xFF0B0A0C),
        surfaceContainer = Color(0xFF121014),
        surfaceContainerHigh = Color(0xFF1A171C),
        surfaceContainerHighest = Color(0xFF221E24),
        surfaceVariant = Color(0xFF1F1C21),
        onBackground = Color(0xFFFFFFFF),
        onSurface = Color(0xFFFFFFFF),
    )
    HwSkin.PAPER -> copy(
        background = Color(0xFF000000),
        surface = Color(0xFF0E1115),
        surfaceContainerLowest = Color(0xFF000000),
        surfaceContainerLow = Color(0xFF080A0D),
        surfaceContainer = Color(0xFF12161B),
        surfaceContainerHigh = Color(0xFF181C22),
        surfaceContainerHighest = Color(0xFF20252D),
        surfaceVariant = Color(0xFF1A1E25),
        outline = Color(0xFF4B5360),
        outlineVariant = Color(0xFF252A32),
        onBackground = Color(0xFFF0F1F4),
        onSurface = Color(0xFFF0F1F4),
    )
}

/**
 * 按解析后的状态取静态色板：皮肤决定基础方案，深色 + pureBlack 再叠纯黑覆盖。
 * 动态取色（state.useDynamic）需要 Android Context，由 EhTheme 在平台支持时选取；
 * 纸风下 state.useDynamic 恒为 false，所以这里总能拿到纸风方案。
 */
fun schemeFor(state: HwThemeState): ColorScheme {
    val base = when (state.skin) {
        HwSkin.DEFAULT -> if (state.dark) HwColors.DefaultDark else HwColors.DefaultLight
        HwSkin.PAPER -> if (state.dark) HwColors.PaperDark else HwColors.PaperLight
    }
    return if (state.dark && state.pureBlack) base.withPureBlack(state.skin) else base
}

/** 纯黑开关下的遮罩透明度：纸风浅 0.32 / 深 0.55；默认皮肤沿用原 0.9 / 0.5。 */
fun scrimAlpha(state: HwThemeState): Float = when (state.skin) {
    HwSkin.DEFAULT -> if (state.dark) 0.5f else 0.9f
    HwSkin.PAPER -> if (state.dark) 0.55f else 0.32f
}

/** 纸风语义色；默认皮肤没有独立文档色，沿用纸风的 success/warning（只作字/图标）。 */
fun extraColorsFor(state: HwThemeState): HwExtraColors = if (state.dark) HwColors.PaperDarkExtra else HwColors.PaperLightExtra
