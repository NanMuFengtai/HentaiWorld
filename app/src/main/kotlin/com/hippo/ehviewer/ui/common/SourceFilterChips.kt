package com.hippo.ehviewer.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.ui.main.SiteAccent

/**
 * 合并页顶部的源筛选 chip 行（规范 §3）：全部 / E / N / H / 漫 / 禁 / 哔。
 *
 * 空集合 = 全部。选中态用该源色的 12% 底 + 该源色描边，多个可同时选。
 */
@Composable
fun SourceFilterChips(
    selected: Set<Int>,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onClear: () -> Unit = { },
    allLabel: String = "全部",
) {
    Row(
        modifier = modifier.height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                Chip(
                    label = allLabel,
                    accent = null,
                    selected = selected.isEmpty(),
                    onClick = onClear,
                )
            }
            items(Sites.all.toList()) { site ->
                Chip(
                    label = sourceInitial(site),
                    accent = SiteAccent.of(site),
                    selected = site in selected,
                    onClick = { onToggle(site) },
                )
            }
        }
    }
}

@Composable
private fun Chip(
    label: String,
    accent: Color?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    val accentColor = accent ?: MaterialTheme.colorScheme.primary
    val bg = if (selected) accentColor.copy(alpha = 0.12f) else Color.Transparent
    val fg = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .height(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            modifier = Modifier
                .height(32.dp)
                .background(bg, shape)
                .border(
                    width = if (selected) 1.dp else 0.dp,
                    color = if (selected) accentColor.copy(alpha = 0.55f) else Color.Transparent,
                    shape = shape,
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            letterSpacing = 0.3.sp,
            color = fg,
        )
    }
}
