package com.hippo.ehviewer.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.ehviewer.core.ui.component.FabLayout
import kotlinx.coroutines.CoroutineScope

/**
 * 右下功能菜单里的一个条目。
 */
data class QuickMenuItem(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
)

/**
 * 右下角功能菜单：点击粉色主按钮后，向上弹出独立的小粉色图标（用户 12-15 指定的 172 样式）。
 *
 * 对照 1.0.172 的实际实现恢复：
 * - 用 core 里原来的 `FabLayout`：主按钮 + 沿竖直方向依次弹出的小 FAB，每个按钮各自独立，没有整块底板
 * - 保留原来的 300ms 位移/旋转动效；站点操作放上面，历史 / 收藏 / 下载 / 设置放最下面（靠近主按钮）
 * - 不随滚动隐藏：四个全局入口只有这一条路
 */
internal fun quickMenuOrder(
    goItems: List<QuickMenuItem>,
    pageItems: List<QuickMenuItem>,
    extraItems: List<QuickMenuItem>,
): List<QuickMenuItem> = pageItems + extraItems + goItems

@Composable
fun QuickMenu(
    scope: CoroutineScope,
    goItems: List<QuickMenuItem>,
    pageItems: List<QuickMenuItem> = emptyList(),
    /** 追加在「前往 + 本页」之后的入口（分类页第 9 项）：原 8 项下标与顺序不变。 */
    extraItems: List<QuickMenuItem> = emptyList(),
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        with(scope) {
            FabLayout(
                hidden = false,
                expanded = expanded,
                onExpandChanged = { expanded = it },
                autoCancel = true,
            ) {
                quickMenuOrder(goItems, pageItems, extraItems).forEach { item ->
                    onClick(item.icon, item.label) { item.onClick() }
                }
            }
        }
    }
}
