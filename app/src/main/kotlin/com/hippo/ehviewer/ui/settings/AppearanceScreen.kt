package com.hippo.ehviewer.ui.settings

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.asMutableState
import com.hippo.ehviewer.ui.Screen
import com.hippo.ehviewer.ui.main.NavigationIcon
import com.hippo.ehviewer.ui.theme.HwColors
import com.hippo.ehviewer.ui.theme.HwSkin
import com.hippo.ehviewer.ui.theme.LocalHwThemeState
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

/**
 * 外观设置。
 *
 * 主题模式沿用旧 `theme_2` 的 -1/1/2 值，选项文案改为「跟随系统 / 浅色 / 深色」；
 * 皮肤（默认 / 极简纸风）单独存 `theme_skin`，点击预览卡立即生效、不重启。
 * 深色纯黑仅在深色下可点；动态取色/分类适配只在默认皮肤显示，纸风下隐藏但保留存储值。
 */
@Destination<RootGraph>
@Composable
fun AnimatedVisibilityScope.AppearanceScreen(navigator: DestinationsNavigator) = Screen(navigator) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val hwState = LocalHwThemeState.current
    val skinState = Settings.themeSkin.asMutableState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = R.string.settings_appearance)) },
                navigationIcon = { NavigationIcon() },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .verticalScroll(rememberScrollState())
                .padding(paddingValues),
        ) {
            SimpleMenuPreferenceInt(
                title = stringResource(R.string.theme_mode),
                entry = com.hippo.ehviewer.R.array.night_mode_entries,
                entryValueRes = com.hippo.ehviewer.R.array.night_mode_values,
                state = Settings.theme.asMutableState(),
            )
            SkinPicker(
                current = HwSkin.fromPref(skinState.value),
                onSelect = { skinState.value = it.prefValue },
            )
            SwitchPreference(
                title = stringResource(R.string.black_dark_theme),
                summary = stringResource(R.string.black_dark_theme_summary),
                state = Settings.blackDarkTheme.asMutableState(),
                enabled = hwState.dark,
            )
            if (hwState.skin == HwSkin.DEFAULT) {
                SwitchPreference(
                    title = stringResource(R.string.settings_dynamic_color),
                    summary = stringResource(R.string.settings_dynamic_color_summary),
                    state = Settings.dynamicColor.asMutableState(),
                )
                SwitchPreference(
                    title = stringResource(R.string.harmonize_category_color),
                    state = Settings.harmonizeCategoryColor.asMutableState(),
                )
            }
        }
    }
}

@Composable
private fun SkinPicker(
    current: HwSkin,
    onSelect: (HwSkin) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            text = stringResource(R.string.skin),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SkinCard(
                skin = HwSkin.DEFAULT,
                title = stringResource(R.string.skin_default),
                subtitle = stringResource(R.string.skin_default_sub),
                selected = current == HwSkin.DEFAULT,
                onClick = { onSelect(HwSkin.DEFAULT) },
                modifier = Modifier.weight(1f),
            )
            SkinCard(
                skin = HwSkin.PAPER,
                title = stringResource(R.string.skin_paper),
                subtitle = stringResource(R.string.skin_paper_sub),
                selected = current == HwSkin.PAPER,
                onClick = { onSelect(HwSkin.PAPER) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SkinCard(
    skin: HwSkin,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preview = when (skin) {
        HwSkin.DEFAULT -> HwColors.DefaultLight
        HwSkin.PAPER -> HwColors.PaperLight
    }
    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (selected) preview.primary else preview.outlineVariant
    val description = stringResource(
        if (selected) R.string.skin_card_desc_selected else R.string.skin_card_desc,
        title,
    )
    Box(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(shape)
            .background(preview.background)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(12.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SkinSwatch(preview)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = preview.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = preview.onSurfaceVariant,
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = preview.primary,
                modifier = Modifier.align(Alignment.TopEnd).size(20.dp),
            )
        }
    }
}

/** 纯色块预览：卡片白块 + 主色圆点 + 两行文字线；外卡底色就是该皮肤的 background。 */
@Composable
private fun SkinSwatch(scheme: ColorScheme) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, shape)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(scheme.primary))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PreviewLine(color = scheme.onSurface, widthFraction = 0.72f)
                PreviewLine(color = scheme.onSurfaceVariant, widthFraction = 0.48f)
            }
        }
    }
}

@Composable
private fun PreviewLine(color: Color, widthFraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(color),
    )
}
