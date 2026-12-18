package com.hippo.ehviewer.ui.theme

import androidx.compose.runtime.mutableIntStateOf

/**
 * 阅读器前台期间临时接管系统栏图标外观。
 *
 * 根 `setMD3Content` 的 SideEffect 只在没有阅读器接管时按全局主题写状态栏/导航栏；
 * 阅读器按画布深浅统一设置两者（白画布=深色图标，黑/灰画布=浅色图标），退出时恢复进入前的值。
 * 用可观察的计数器兼容嵌套/重叠的阅读器组合，也保证退出后根组合会按当前全局主题再收口一次。
 */
object ReaderSystemBarsOverride {
    private val depth = mutableIntStateOf(0)

    val isActive: Boolean get() = depth.intValue > 0

    fun enter() {
        depth.intValue += 1
    }

    fun exit() {
        depth.intValue = (depth.intValue - 1).coerceAtLeast(0)
    }
}
