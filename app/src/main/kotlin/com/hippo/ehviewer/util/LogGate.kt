package com.hippo.ehviewer.util

import logcat.LogPriority
import logcat.LogcatLogger

/**
 * 运行时缓存普通日志开关（log_enabled），供 Logcat 输出路径无阻塞读取。
 *
 * 初始 false：应用启动时 LogcatLogger 尚未安装，等 EhApplication 收到设置的真实值后再更新并
 * 决定 install/uninstall；LogScreen 切换时也会立即同步，避免关闭后继续输出。
 *
 * 崩溃诊断开关（save_crash_log）不在这里缓存：崩溃时由 AppLog.crash / CrashHandler 现场读取，
 * 读取失败按不允许处理，和普通日志开关互不连坐。
 */
internal object DeviceLogGate {
    @Volatile
    private var logEnabled = false

    fun update(logEnabled: Boolean) {
        this.logEnabled = logEnabled
    }

    fun logcatAllowed(): Boolean = LogPolicy.logcatAllowed(logEnabled)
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
