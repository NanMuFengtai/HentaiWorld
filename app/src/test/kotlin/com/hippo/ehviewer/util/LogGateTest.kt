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
}
