package com.hippo.ehviewer.progress

import com.hippo.ehviewer.util.AtomicFiles
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 统一阅读进度表：砖家 12-13 点的硬指标「异常退出重新打开，阅读进度不丢失」。
 *
 * 这里钉的是行为不是实现：写入后能读到、重新 bind（≈进程重启）还读得到、
 * 同一本往回翻覆盖成新位置、不同源同 id 不串味、文件坏了不崩、
 * **不显式 flush 也能很快落盘**（强退丢页的窗口就是这么缩小的）。
 */
class ProgressStoreTest {

    private val file: File = File(System.getProperty("java.io.tmpdir"), "hw-progress-test-${System.nanoTime()}.json")

    @Before
    fun setup() {
        ProgressStore.bind(file)
        ProgressStore.resetForTest()
        ProgressStore.bind(file)
    }

    @After
    fun cleanup() {
        ProgressStore.resetForTest()
        file.delete()
        file.parentFile?.listFiles()?.forEach { leftover ->
            if (leftover.name.startsWith(file.name + ".corrupt-") || leftover.name == file.name + ".tmp") {
                leftover.delete()
            }
        }
    }

    private fun corruptBackups(): List<File> = file.parentFile
        ?.listFiles()
        ?.filter { it.name.startsWith(file.name + ".corrupt-") }
        .orEmpty()

    /** 写了就能读到，总页数也一起存。 */
    @Test
    fun writesAndReadsBack() {
        ProgressStore.set("hitomi", "1234", 7, 20)
        ProgressStore.flush()
        assertEquals(7, ProgressStore.pageOf("hitomi", "1234"))
        assertEquals(20, ProgressStore.entryOf("hitomi", "1234")?.total)
    }

    /** 重新 bind 等于杀进程重启，进度还在。 */
    @Test
    fun survivesRebind() {
        ProgressStore.set("htmanga", "999", 3, 12)
        ProgressStore.flush()
        ProgressStore.bind(file)
        assertEquals(3, ProgressStore.pageOf("htmanga", "999"))
    }

    /** 同一本往回翻，存的是最后停留的位置而不是最远的。 */
    @Test
    fun backwardTurnOverwrites() {
        ProgressStore.set("eh", "42", 30, 50)
        ProgressStore.flush()
        ProgressStore.set("eh", "42", 5, 50)
        ProgressStore.flush()
        assertEquals(5, ProgressStore.pageOf("eh", "42"))
    }

    /** 不同源的同 id 不串味。 */
    @Test
    fun sourcesDoNotLeak() {
        ProgressStore.set("eh", "100", 1, 10)
        ProgressStore.set("nhentai", "100", 9, 10)
        ProgressStore.flush()
        assertEquals(1, ProgressStore.pageOf("eh", "100"))
        assertEquals(9, ProgressStore.pageOf("nhentai", "100"))
    }

    /** 没记录返回 null，非法 id 不写。 */
    @Test
    fun missingIsNullAndInvalidIdIgnored() {
        assertNull(ProgressStore.pageOf("hitomi", "555"))
        ProgressStore.set("hitomi", "", 3)
        ProgressStore.set("hitomi", "   ", 3)
        ProgressStore.flush()
        assertNull(ProgressStore.pageOf("hitomi", ""))
        assertNull(ProgressStore.pageOf("hitomi", "   "))
    }

    /** 文件坏了当空表，不崩，之后照常写。 */
    @Test
    fun corruptFileStartsEmpty() {
        file.writeText("{ not json")
        ProgressStore.bind(file)
        assertNull(ProgressStore.pageOf("eh", "1"))
        ProgressStore.set("eh", "1", 2, 5)
        ProgressStore.flush()
        assertEquals(2, ProgressStore.pageOf("eh", "1"))
    }

    /** 哔咔的 id 是 24 位十六进制，以前用 Long 装不下、整条写不进去。 */
    @Test
    fun hexIdAndChapterSurvive() {
        val id = "5f3a9c2b1d4e6f7a8b9c0d1e"
        ProgressStore.set("picacg", id, 4, 18, "ch-2")
        ProgressStore.flush()
        assertEquals(4, ProgressStore.pageOf("picacg", id))
        val entry = ProgressStore.entryOf("picacg", id)
        assertEquals("ch-2", entry?.chapter)
        assertEquals(18, entry?.total)
    }

    /** 禁漫多话本：同一本换话，页码跟着话走，chapter 一起更新。 */
    @Test
    fun chapterFollowsPage() {
        ProgressStore.set("jm", "10001", 3, 40, "501")
        ProgressStore.flush()
        ProgressStore.set("jm", "10001", 2, 30, "502")
        ProgressStore.flush()
        assertEquals(2, ProgressStore.pageOf("jm", "10001"))
        assertEquals("502", ProgressStore.entryOf("jm", "10001")?.chapter)
    }

    /**
     * 不调 flush、不等 500ms，翻完一页马上「重启」也要读得到。
     *
     * 这条就是质检实测那个 500ms 窗口的回归：旧实现 419ms 读还是旧值，新实现几十毫秒内落到磁盘。
     */
    @Test
    fun landsOnDiskWithoutExplicitFlush() {
        ProgressStore.set("hitomi", "777", 2, 10)
        val deadline = System.currentTimeMillis() + 1_000
        var landed = false
        while (System.currentTimeMillis() < deadline) {
            // 不看内存、只看磁盘：强退之后进程里的一切都没了，能救命的只有这个文件。
            val text = if (file.exists()) file.readText() else ""
            if (text.contains("\"hitomi:777\"") && text.contains("\"page\":2")) {
                landed = true
                break
            }
            Thread.sleep(20)
        }
        assertTrue("翻页后 1 秒内应已落盘，否则强退会丢这一页", landed)
    }

    /**
     * ② 写盘并发：多个写者同时 set + flush（主线程退出 flush 与后台 drain 重叠的场景）
     * 之后文件仍是完整 JSON、没有 .tmp 残留，且每本的最后值在合法范围。
     */
    @Test
    fun concurrentSetAndFlushKeepsFileWholeAndOrdered() {
        val writers = (0 until 6).map { writer ->
            thread(name = "progress-writer-$writer") {
                repeat(150) { page ->
                    ProgressStore.set("eh", (page % 5).toString(), page, 200)
                    if (page % 13 == 0) ProgressStore.flush()
                }
            }
        }
        writers.forEach { it.join(30_000) }
        ProgressStore.flush()
        val parsed = kotlinx.serialization.json.Json.parseToJsonElement(file.readText())
        assertTrue(parsed is kotlinx.serialization.json.JsonObject)
        val finalPages = (0 until 5).map { id -> ProgressStore.pageOf("eh", id.toString()) }
        for (id in 0 until 5) {
            val page = ProgressStore.pageOf("eh", id.toString())
            assertTrue("page $page out of range", page != null && page in 0..149)
        }
        ProgressStore.bind(file)
        for (id in 0 until 5) {
            assertEquals("disk page for id=$id", finalPages[id], ProgressStore.pageOf("eh", id.toString()))
        }
        assertTrue(!Files.exists(file.toPath().resolveSibling(file.name + ".tmp")))
    }

    @Test
    fun removeDeletesOnlyOneGalleryAndPersists() {
        ProgressStore.set("eh", "1", 5, 10)
        ProgressStore.set("eh", "2", 7, 20)
        ProgressStore.set("hitomi", "1", 3, 30)
        ProgressStore.flush()
        assertTrue(ProgressStore.remove("eh", "1"))
        assertFalse(ProgressStore.remove("eh", "does-not-exist"))
        ProgressStore.flush()
        ProgressStore.bind(file)
        assertNull(ProgressStore.pageOf("eh", "1"))
        assertEquals(7, ProgressStore.pageOf("eh", "2"))
        assertEquals(3, ProgressStore.pageOf("hitomi", "1"))
    }

    @Test
    fun flushWithoutReadingOrChangesDoesNotTouchExistingFile() {
        val original = "{\n  \"version\": 1,\n  \"entries\": {\"eh:1\": {\"page\": 4, \"total\": 10}}\n}"
        file.writeText(original)
        file.setLastModified(1_600_000_000_000L)
        val beforeMtime = file.lastModified()
        val beforeBytes = file.readBytes()

        ProgressStore.bind(file)
        assertEquals(ProgressStore.FlushResult.NO_CHANGES, ProgressStore.flush())
        assertTrue(beforeBytes.contentEquals(file.readBytes()))
        assertEquals(beforeMtime, file.lastModified())

        assertEquals(4, ProgressStore.pageOf("eh", "1"))
        assertEquals(ProgressStore.FlushResult.NO_CHANGES, ProgressStore.flush())
        assertTrue(beforeBytes.contentEquals(file.readBytes()))
        assertEquals(beforeMtime, file.lastModified())
        assertTrue(corruptBackups().isEmpty())
    }

    @Test
    fun flushOnNewOrEmptyFileDoesNotCreateSnapshot() {
        ProgressStore.bind(file)
        assertFalse(file.exists())
        assertEquals(ProgressStore.FlushResult.NO_CHANGES, ProgressStore.flush())
        assertFalse(file.exists())

        file.writeBytes(ByteArray(0))
        file.setLastModified(1_500_000_000_000L)
        val beforeMtime = file.lastModified()
        ProgressStore.bind(file)
        assertEquals(ProgressStore.FlushResult.NO_CHANGES, ProgressStore.flush())
        assertTrue(file.exists())
        assertEquals(0L, file.length())
        assertEquals(beforeMtime, file.lastModified())

        assertNull(ProgressStore.pageOf("eh", "9"))
        assertEquals(ProgressStore.FlushResult.NO_CHANGES, ProgressStore.flush())
        assertEquals(0L, file.length())
        assertEquals(beforeMtime, file.lastModified())
        assertTrue(corruptBackups().isEmpty())
    }

    @Test
    fun corruptFileIsQuarantinedAndBackupSurvivesNewWrites() {
        val raw = byteArrayOf(0x7b, 0x22, 0x76, 0x22, 0x3a, 0x31, 0x2c, 0x7b)
        file.writeBytes(raw)
        ProgressStore.bind(file)

        assertNull(ProgressStore.pageOf("eh", "1"))
        val backups = corruptBackups()
        assertEquals(1, backups.size)
        assertTrue(raw.contentEquals(backups.single().readBytes()))
        assertFalse(file.exists())

        assertEquals(ProgressStore.FlushResult.NO_CHANGES, ProgressStore.flush())
        assertEquals(1, corruptBackups().size)
        assertTrue(raw.contentEquals(backups.single().readBytes()))

        ProgressStore.set("eh", "2", 3, 8)
        val result = ProgressStore.flush()
        assertTrue(result != ProgressStore.FlushResult.FAILED)
        assertTrue(file.exists())
        assertEquals(3, ProgressStore.pageOf("eh", "2"))

        ProgressStore.bind(file)
        assertEquals(3, ProgressStore.pageOf("eh", "2"))
        assertEquals(1, corruptBackups().size)
        assertTrue(raw.contentEquals(corruptBackups().single().readBytes()))
    }

    @Test
    fun writeFailureKeepsDirtyAndRetrySucceeds() {
        val fail = AtomicBoolean(true)
        val attempts = AtomicInteger(0)
        ProgressStore.writeTextForTest = { target, text ->
            attempts.incrementAndGet()
            if (fail.get()) false else AtomicFiles.writeText(target, text)
        }

        ProgressStore.set("eh", "1", 6, 12)
        assertEquals(ProgressStore.FlushResult.FAILED, ProgressStore.flush())
        assertFalse(file.exists())

        fail.set(false)
        val attemptsBeforeRetry = attempts.get()
        assertEquals(ProgressStore.FlushResult.WRITTEN, ProgressStore.flush())
        assertTrue(attempts.get() > attemptsBeforeRetry)
        assertTrue(file.exists())

        ProgressStore.bind(file)
        assertEquals(6, ProgressStore.pageOf("eh", "1"))
    }

    @Test
    fun bindDuringInFlightDrainDoesNotWriteOldSnapshotToNewFile() {
        val newFile = File(file.parentFile, file.name + ".new-${System.nanoTime()}")
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val oldDone = CountDownLatch(1)
        ProgressStore.writeTextForTest = { target, text ->
            if (target == file) {
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
                val ok = AtomicFiles.writeText(target, text)
                oldDone.countDown()
                ok
            } else {
                AtomicFiles.writeText(target, text)
            }
        }
        try {
            ProgressStore.set("eh", "1", 3, 10)
            assertTrue(started.await(5, TimeUnit.SECONDS))

            ProgressStore.bind(newFile)
            assertFalse(newFile.exists())
            release.countDown()
            assertTrue(oldDone.await(5, TimeUnit.SECONDS))
            assertFalse(newFile.exists())

            ProgressStore.set("eh", "2", 7, 10)
            val result = ProgressStore.flush()
            assertTrue(result != ProgressStore.FlushResult.FAILED)
            assertTrue(newFile.exists())

            ProgressStore.bind(file)
            assertEquals(3, ProgressStore.pageOf("eh", "1"))
            assertNull(ProgressStore.pageOf("eh", "2"))

            ProgressStore.bind(newFile)
            assertEquals(7, ProgressStore.pageOf("eh", "2"))
            assertNull(ProgressStore.pageOf("eh", "1"))
        } finally {
            release.countDown()
            oldDone.await(5, TimeUnit.SECONDS)
            ProgressStore.resetForTest()
            newFile.delete()
        }
    }

    @Test
    fun resetForTestDetachesWithoutTouchingFiles() {
        ProgressStore.set("eh", "5", 1, 2)
        ProgressStore.flush()
        assertTrue(file.exists())
        val beforeBytes = file.readBytes()

        ProgressStore.resetForTest()
        assertTrue(file.exists())
        assertTrue(beforeBytes.contentEquals(file.readBytes()))

        assertEquals(ProgressStore.FlushResult.NO_CHANGES, ProgressStore.flush())
        assertTrue(file.exists())
        assertTrue(beforeBytes.contentEquals(file.readBytes()))
    }

    @Test
    fun concurrentFlushWaitsForInFlightWriteAndReportsSuccess() {
        runConcurrentFlushWait(failSecondWrite = false)
    }

    @Test
    fun concurrentFlushWaitsForInFlightWriteAndReportsFailure() {
        runConcurrentFlushWait(failSecondWrite = true)
    }

    /**
     * 线程 A 的 flush 已 prepare 并阻塞在写盘；线程 B 的 flush 必须等它结束，
     * 不能趁 dirty=false 就提前返回 NO_CHANGES/WRITTEN。
     */
    private fun runConcurrentFlushWait(failSecondWrite: Boolean) {
        val firstStarted = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val secondStarted = CountDownLatch(1)
        val releaseSecond = CountDownLatch(1)
        val calls = AtomicInteger(0)
        val failSecond = AtomicBoolean(failSecondWrite)
        ProgressStore.writeTextForTest = { target, text ->
            when (calls.incrementAndGet()) {
                1 -> {
                    firstStarted.countDown()
                    releaseFirst.await(5, TimeUnit.SECONDS)
                    AtomicFiles.writeText(target, text)
                }
                2 -> {
                    secondStarted.countDown()
                    releaseSecond.await(5, TimeUnit.SECONDS)
                    if (failSecond.get()) false else AtomicFiles.writeText(target, text)
                }
                else -> AtomicFiles.writeText(target, text)
            }
        }
        val prepared = AtomicInteger(0)
        val secondPrepared = CountDownLatch(1)
        ProgressStore.onWritePreparedForTest = {
            if (prepared.incrementAndGet() == 2) secondPrepared.countDown()
        }
        var threadA: Thread? = null
        var threadB: Thread? = null
        try {
            ProgressStore.set("eh", "w", 3, 10)
            assertTrue("background drain started", firstStarted.await(5, TimeUnit.SECONDS))
            ProgressStore.set("eh", "w", 7, 10)
            val resultA = AtomicReference<ProgressStore.FlushResult>()
            threadA = thread(name = "flush-A") { resultA.set(ProgressStore.flush()) }
            assertTrue("flush A prepared", secondPrepared.await(5, TimeUnit.SECONDS))
            releaseFirst.countDown()
            assertTrue("flush A reached writer", secondStarted.await(5, TimeUnit.SECONDS))

            val resultB = AtomicReference<ProgressStore.FlushResult>()
            val bFinished = CountDownLatch(1)
            threadB = thread(name = "flush-B") {
                resultB.set(ProgressStore.flush())
                bFinished.countDown()
            }
            assertFalse("flush B must wait for in-flight write", bFinished.await(200, TimeUnit.MILLISECONDS))

            releaseSecond.countDown()
            val a = threadA
            val b = threadB
            a.join(5_000)
            b.join(5_000)
            assertFalse("flush A should finish", a.isAlive)
            assertFalse("flush B should finish", b.isAlive)
            if (failSecondWrite) {
                assertEquals(ProgressStore.FlushResult.FAILED, resultA.get())
                assertEquals(ProgressStore.FlushResult.FAILED, resultB.get())
                failSecond.set(false)
                assertEquals(ProgressStore.FlushResult.WRITTEN, ProgressStore.flush())
            } else {
                assertEquals(ProgressStore.FlushResult.WRITTEN, resultA.get())
                assertEquals(ProgressStore.FlushResult.WRITTEN, resultB.get())
            }
            ProgressStore.bind(file)
            assertEquals(7, ProgressStore.pageOf("eh", "w"))
        } finally {
            releaseFirst.countDown()
            releaseSecond.countDown()
            threadA?.let { runCatching { it.join(5_000) } }
            threadB?.let { runCatching { it.join(5_000) } }
        }
    }

    @Test
    fun failedDrainReschedulesWhenNewChangeArrivedDuringWrite() {
        val firstStarted = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val calls = AtomicInteger(0)
        ProgressStore.writeTextForTest = { target, text ->
            if (calls.incrementAndGet() == 1) {
                firstStarted.countDown()
                releaseFirst.await(5, TimeUnit.SECONDS)
                false
            } else {
                AtomicFiles.writeText(target, text)
            }
        }
        try {
            ProgressStore.set("eh", "drain", 2, 10)
            assertTrue(firstStarted.await(5, TimeUnit.SECONDS))
            // 第一次写盘阻塞期间又改了进度：失败后必须保留 dirty 并自动重排一次。
            ProgressStore.set("eh", "drain", 6, 10)
            releaseFirst.countDown()
            val deadline = System.currentTimeMillis() + 5_000
            var landed = false
            while (System.currentTimeMillis() < deadline) {
                val text = runCatching { if (file.exists()) file.readText() else "" }.getOrDefault("")
                if (text.contains("\"eh:drain\"") && text.contains("\"page\":6")) {
                    landed = true
                    break
                }
                Thread.sleep(20)
            }
            assertTrue("failed drain should reschedule for change during write", landed)
            assertTrue("expected a retry write", calls.get() >= 2)
            ProgressStore.bind(file)
            assertEquals(6, ProgressStore.pageOf("eh", "drain"))
        } finally {
            releaseFirst.countDown()
        }
    }
}
