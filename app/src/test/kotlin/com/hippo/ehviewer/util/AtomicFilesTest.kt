package com.hippo.ehviewer.util

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 原子落盘：替换后文件总可解析、不残留 .tmp；同路径并发写不会互相截断。 */
class AtomicFilesTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "hw-atomic-test-${System.nanoTime()}")

    @Test
    fun replacesExistingFileAndLeavesNoTempFile() {
        val target = File(dir, "state.json")
        assertTrue(AtomicFiles.writeText(target, """{"v":1}"""))
        assertTrue(AtomicFiles.writeText(target, """{"v":2}"""))
        assertEquals("""{"v":2}""", target.readText())
        assertFalse(File(dir, "state.json.tmp").exists())
    }

    @Test
    fun concurrentWritersNeverExposeTornJson() {
        val target = File(dir, "state.json")
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        val done = CountDownLatch(8)
        repeat(8) { worker ->
            pool.execute {
                try {
                    start.await()
                    repeat(80) { round ->
                        val text = """{"worker":$worker,"round":$round,"padding":"${"x".repeat(2048)}"}"""
                        assertTrue(AtomicFiles.writeText(target, text))
                    }
                } finally {
                    done.countDown()
                }
            }
        }
        start.countDown()
        assertTrue(done.await(30, TimeUnit.SECONDS))
        pool.shutdownNow()
        // 写盘结束后必须是一份完整 JSON，且没有 .tmp 残留
        val parsed = Json.parseToJsonElement(target.readText()).jsonObject
        assertTrue(parsed["round"] is JsonPrimitive)
        assertFalse(File(dir, "state.json.tmp").exists())
        dir.deleteRecursively()
    }
}
