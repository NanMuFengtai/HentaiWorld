package com.hippo.ehviewer.util

import logcat.LogPriority
import logcat.LogcatLogger

/**
 * 运行时缓存日志总开关与崩溃日志二级开关，供 Logcat 输出路径无阻塞读取。
 *
 * 初始都为 false：应用启动时 LogcatLogger 尚未安装，等 EhApplication 收齐两个设置的真实值后
 * 再更新并决定 install/uninstall；LogScreen 切换时也会立即同步总开关，避免关闭后继续输出。
 */
internal object DeviceLogGate {
    @Volatile
    private var logEnabled = false

    @Volatile
    private var saveCrashLog = false

    fun update(logEnabled: Boolean, saveCrashLog: Boolean) {
        this.logEnabled = logEnabled
        this.saveCrashLog = saveCrashLog
    }

    fun setLogEnabled(enabled: Boolean) {
        logEnabled = enabled
    }

    fun logcatAllowed(): Boolean = LogPolicy.logcatAllowed(logEnabled, saveCrashLog)
}

/** 在 logcat 库分发前再检查一次总闸，确保关闭瞬间也不向 Logcat 输出。 */
internal class GatedLogcatLogger(
    private val delegate: LogcatLogger,
    private val allowed: () -> Boolean,
) : LogcatLogger {
    override fun isLoggable(priority: LogPriority): Boolean = allowed() && delegate.isLoggable(priority)

    override fun isLoggable(priority: LogPriority, tag: String): Boolean = allowed() && delegate.isLoggable(priority, tag)

    override fun log(priority: LogPriority, tag: String, message: String) {
        if (allowed()) delegate.log(priority, tag, message)
    }
}
