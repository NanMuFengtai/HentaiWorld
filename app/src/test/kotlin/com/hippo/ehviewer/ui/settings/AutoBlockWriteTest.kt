package com.hippo.ehviewer.ui.settings

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 自动屏蔽设置写入：失败可反馈并重试，取消不能被当成写入失败。 */
class AutoBlockWriteTest {

    @Test
    fun `写入成功返回成功且不触发失败回调`() = runBlocking {
        var failure: Throwable? = null
        val outcome = runAutoBlockWrite(
            write = {},
            onFailure = { failure = it },
        )
        assertEquals(AutoBlockWriteOutcome.Success, outcome)
        assertNull(failure)
    }

    @Test
    fun `写入抛普通异常返回失败并交给回调`() = runBlocking {
        var failure: Throwable? = null
        val outcome = runAutoBlockWrite(
            write = { throw IOException("disk full") },
            onFailure = { failure = it },
        )
        assertEquals(AutoBlockWriteOutcome.Failure, outcome)
        assertTrue(failure is IOException)
    }

    @Test
    fun `取消异常继续抛出而不当作保存失败`() = runBlocking {
        var failure: Throwable? = null
        var caught: Throwable? = null
        try {
            runAutoBlockWrite(
                write = { throw CancellationException("cancelled") },
                onFailure = { failure = it },
            )
        } catch (e: CancellationException) {
            caught = e
        }
        assertTrue(caught is CancellationException)
        assertNull(failure)
    }
}
