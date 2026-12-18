package com.hippo.ehviewer.ui.theme

/**
 * 进程内共享的阅读器系统栏接管状态。
 *
 * 根 `setMD3Content` 的 SideEffect 只在没有阅读器接管时按全局主题写状态栏/导航栏；
 * 阅读器按画布深浅统一设置两者，并在最后一个阅读器退出时恢复首次进入前的原值。
 */
object ReaderSystemBarsOverride : ReaderSystemBarsOverrideState()
