package com.hippo.ehviewer.ui.theme

import android.app.WallpaperManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.scrollbar.LocalScrollbarStyle
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.ehviewer.core.ui.component.scrollbarStyle
import com.ehviewer.core.util.isAtLeastOMR1
import com.ehviewer.core.util.isAtLeastS
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.collectAsState
import com.materialkolor.dynamicColorScheme

/** 当前生效的主题解析结果；页面只读它，不再各自调用 `isSystemInDarkTheme()`。 */
val LocalHwThemeState = staticCompositionLocalOf { HwThemeState.Default }

/** 纸风 success / warning 等 ColorScheme 之外的角色。 */
val LocalHwExtraColors = staticCompositionLocalOf { HwColors.PaperLightExtra }

fun ColorScheme.amoled(amoled: Boolean) = if (amoled) {
    copy(
        surface = Color.Black,
        onSurface = Color.White,
        background = Color.Black,
        onBackground = Color.White,
    )
} else {
    this
}

/**
 * 读取 Settings + 系统深浅，解析唯一主题状态（docs/design/THEME-SKIN-1218.md §2.1）。
 *
 * 这是全 app 产品 UI 里唯一允许直接读 `isSystemInDarkTheme()` 的入口：强制浅/深立即以
 * `Settings.theme` 为准，不等平台配置变更；模式为 -1 时才跟随系统。
 */
@Composable
fun rememberHwThemeState(): HwThemeState {
    val mode by Settings.theme.collectAsState()
    val skin by Settings.themeSkin.collectAsState()
    val pureBlack by Settings.blackDarkTheme.collectAsState()
    val dynamic by Settings.dynamicColor.collectAsState()
    val harmonize by Settings.harmonizeCategoryColor.collectAsState()
    val systemDark = isSystemInDarkTheme()
    return resolveHwTheme(
        mode = mode,
        systemDark = systemDark,
        skin = skin,
        pureBlack = pureBlack,
        dynamicColor = dynamic,
        harmonize = harmonize,
        dynamicSupported = isAtLeastOMR1,
    )
}

/**
 * 兼容旧调用：`EhTheme(useDarkTheme = …)`（如阅读器按画布深浅强制 chrome）。
 *
 * 读取当前皮肤/纯黑/动态色/分类适配设置，但最终深浅以传入的 [useDarkTheme] 为准。
 */
@Composable
fun EhTheme(useDarkTheme: Boolean, content: @Composable () -> Unit) {
    val skin by Settings.themeSkin.collectAsState()
    val pureBlack by Settings.blackDarkTheme.collectAsState()
    val dynamic by Settings.dynamicColor.collectAsState()
    val harmonize by Settings.harmonizeCategoryColor.collectAsState()
    val state = resolveHwTheme(
        mode = if (useDarkTheme) 2 else 1,
        systemDark = false,
        skin = skin,
        pureBlack = pureBlack,
        dynamicColor = dynamic,
        harmonize = harmonize,
        dynamicSupported = isAtLeastOMR1,
    )
    EhTheme(state, content)
}

/**
 * 按解析后的 [state] 提供 Material3 色板与 `LocalHwThemeState`。
 *
 * - 静态色板由 [schemeFor] 按皮肤/深浅/纯黑选择；
 * - 默认皮肤且 [HwThemeState.useDynamic] 时才走平台支持的动态取色分支（纸风恒不动态）；
 * - `harmonizeCategory` 只影响读 `LocalHwThemeState` 的分类配色（纸风恒 false）。
 */
@Composable
fun EhTheme(state: HwThemeState, content: @Composable () -> Unit) {
    // 解析器已保证纸风 useDynamic=false；这里再守一道，避免手工构造的 state 让纸风走进动态取色。
    val useDynamic = state.useDynamic && state.skin == HwSkin.DEFAULT
    val colors = if (useDynamic) hwDynamicColorScheme(state) else schemeFor(state)
    val extraColors = extraColorsFor(state)
    CompositionLocalProvider(
        LocalHwThemeState provides state,
        LocalHwExtraColors provides extraColors,
    ) {
        MaterialTheme(colorScheme = colors, motionScheme = CustomMotionScheme) {
            val scrollbarStyle = scrollbarStyle(color = MaterialTheme.colorScheme.primary)
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                LocalScrollbarStyle provides scrollbarStyle,
                content = content,
            )
        }
    }
}

@Composable
private fun hwDynamicColorScheme(state: HwThemeState): ColorScheme {
    val context = LocalContext.current
    val amoled = state.dark && state.pureBlack
    return when {
        isAtLeastS -> if (state.dark) {
            dynamicDarkColorScheme(context).amoled(amoled)
        } else {
            dynamicLightColorScheme(context)
        }
        else -> {
            val color = if (isAtLeastOMR1) extractWallPaperPalette() else null
            if (color != null) {
                dynamicColorScheme(
                    primary = color.first,
                    isDark = state.dark,
                    isAmoled = amoled,
                    secondary = color.second,
                    tertiary = color.third,
                )
            } else {
                if (state.dark) darkColorScheme().amoled(amoled) else expressiveLightColorScheme()
            }
        }
    }
}

@Composable
fun Color.scrim() = copy(alpha = scrimAlpha(LocalHwThemeState.current))

typealias WallPaperPalette = Triple<Color, Color?, Color?>

@Composable
@RequiresApi(Build.VERSION_CODES.O_MR1)
fun extractWallPaperPalette(): WallPaperPalette? {
    val colors = WallpaperManager.getInstance(LocalContext.current)?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return null
    val primary = colors.primaryColor.toArgb().let { Color(it) }
    val secondary = colors.secondaryColor?.toArgb()?.let { Color(it) }
    val tertiary = colors.tertiaryColor?.toArgb()?.let { Color(it) }
    return WallPaperPalette(primary, secondary, tertiary)
}

// https://issuetracker.google.com/363892346
object CustomMotionScheme : MotionScheme by MotionScheme.expressive() {
    override fun <T> defaultSpatialSpec() = defaultEffectsSpec<T>()
}
