package com.hippo.ehviewer.util

import logcat.LogPriority
import logcat.LogcatLogger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogGateTest {
    private class FakeLogger : LogcatLogger {
        var checked = 0
        var logged = 0

        override fun isLoggable(priority: LogPriority): Boolean {
            checked++
            return true
        }

        override fun isLoggable(priority: LogPriority, tag: String): Boolean {
            checked++
            return true
        }

        override fun log(priority: LogPriority, tag: String, message: String) {
            logged++
        }
    }

    @Test
    fun `日志总闸关闭时委派 logger 收不到检查和输出`() {
        var allowed = false
        val delegate = FakeLogger()
        val gated = GatedLogcatLogger(delegate) { allowed }

        assertFalse(gated.isLoggable(LogPriority.DEBUG))
        assertFalse(gated.isLoggable(LogPriority.ERROR, "tag"))
        gated.log(LogPriority.ERROR, "tag", "secret message")
        assertEquals(0, delegate.checked)
        assertEquals(0, delegate.logged)

        allowed = true
        assertTrue(gated.isLoggable(LogPriority.ERROR, "tag"))
        gated.log(LogPriority.ERROR, "tag", "message")
        assertEquals(1, delegate.checked)
        assertEquals(1, delegate.logged)

        allowed = false
        gated.log(LogPriority.ERROR, "tag", "after off")
        assertEquals(1, delegate.logged)
    }

    @Test
    fun `设备日志门初始关闭且只随日志开关即时切换`() {
        DeviceLogGate.update(false)
        assertFalse(DeviceLogGate.logcatAllowed())

        val delegate = FakeLogger()
        val gated = GatedLogcatLogger(delegate) { DeviceLogGate.logcatAllowed() }

        gated.log(LogPriority.ERROR, "tag", "before enable")
        assertEquals(0, delegate.logged)

        DeviceLogGate.update(true)
        assertTrue(DeviceLogGate.logcatAllowed())
        assertTrue(gated.isLoggable(LogPriority.ERROR, "tag"))
        gated.log(LogPriority.ERROR, "tag", "enabled")
        assertEquals(1, delegate.logged)

        DeviceLogGate.update(false)
        assertFalse(DeviceLogGate.logcatAllowed())
        assertFalse(gated.isLoggable(LogPriority.ERROR, "tag"))
        gated.log(LogPriority.ERROR, "tag", "after disable")
        assertEquals(1, delegate.logged)
        assertEquals(1, delegate.checked)
    }

    @Test
    fun `读取日志设置失败时按关闭兜底`() {
        // 主机单测没有 Application/DataStore；Settings 读取失败必须 fail-closed，而不是默认打开
        assertFalse(AppLog.isEnabled())
    }
}
