package com.hippo.ehviewer.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** 皮匠 v3 规范：主按钮品牌粉。 */
private val BrandPink = Color(0xFFF986B1)
private val OnBrandColor = Color(0xFF23101A)

/** 面板里的一个条目。 */
data class QuickMenuItem(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
)

/**
 * 右下角功能菜单：一个主按钮 + 锚定在它左上方的分组面板。
 *
 * 设计依据 docs/design/DRAWER-FINAL.md §6（皮匠 v3）：
 * - 只有一个按钮，不再和列表自己的 FabLayout 抢位置
 * - 两组：「前往」（历史/收藏/下载/设置）与「本页」（随机/刷新/跳页/末页，只在列表页有）
 * - 点外部关闭铺透明层，不压暗（用户红线：不要半透明叠层）
 * - 不随滚动隐藏：它是四个全局入口唯一的路
 */
@Composable
fun QuickMenu(
    goItems: List<QuickMenuItem>,
    pageItems: List<QuickMenuItem> = emptyList(),
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val positionProvider = remember(density) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val margin = with(density) { 16.dp.roundToPx() }
                val gap = with(density) { 12.dp.roundToPx() }
                val x = (anchorBounds.right - popupContentSize.width).coerceAtLeast(margin)
                val y = (anchorBounds.top - popupContentSize.height - gap).coerceAtLeast(margin)
                return IntOffset(x, y)
            }
        }
    }

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(end = 16.dp, bottom = 16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(BrandPink)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { expanded = !expanded },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = expanded,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                label = "quickMenuIcon",
            ) { open ->
                Icon(
                    imageVector = if (open) Icons.Default.Close else Icons.Default.Menu,
                    contentDescription = "功能菜单",
                    tint = OnBrandColor,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }

    if (expanded) {
        Popup(
            popupPositionProvider = positionProvider,
            onDismissRequest = { expanded = false },
            properties = PopupProperties(focusable = true),
        ) {
            QuickMenuPanel(
                goItems = goItems,
                pageItems = pageItems,
                onDismiss = { expanded = false },
            )
        }
    }
}

@Composable
private fun QuickMenuPanel(
    goItems: List<QuickMenuItem>,
    pageItems: List<QuickMenuItem>,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .widthIn(min = 220.dp, max = 280.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        GroupLabel("前往")
        goItems.forEach { item -> QuickMenuItemRow(item, onDismiss) }
        if (pageItems.isNotEmpty()) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
            )
            GroupLabel("本页")
            pageItems.forEach { item -> QuickMenuItemRow(item, onDismiss) }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp, end = 12.dp),
    )
}

@Composable
private fun QuickMenuItemRow(item: QuickMenuItem, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                onDismiss()
                item.onClick()
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = item.label,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
