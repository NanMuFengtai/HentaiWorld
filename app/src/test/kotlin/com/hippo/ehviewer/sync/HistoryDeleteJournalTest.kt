package com.hippo.ehviewer.sync

import com.ehviewer.core.sync.SyncEntity
import com.ehviewer.core.sync.syncSlot
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryDeleteJournalTest {
    private fun file(dir: File) = File(dir, "history-deletes.tsv")

    @Test
    fun `删除记录落盘重启后仍可读，消费后清空`() = runBlocking {
        val dir = Files.createTempDirectory("history-delete-test").toFile()
        try {
            val slot1 = syncSlot(SyncEntity.HISTORY, "eh", 1)
            val slot2 = syncSlot(SyncEntity.HISTORY, "eh", 2)
            val journal = HistoryDeleteJournal(file(dir))
            journal.record(listOf(slot1, slot2), now = 10L)
            assertEquals(mapOf(slot1 to 10L, slot2 to 10L), journal.pending(SyncEntity.HISTORY))
            assertTrue(journal.pending(SyncEntity.FAVORITE).isEmpty())

            // 进程重启：新实例从文件恢复待同步删除
            val reloaded = HistoryDeleteJournal(file(dir))
            assertEquals(mapOf(slot1 to 10L, slot2 to 10L), reloaded.pending(SyncEntity.HISTORY))
            reloaded.consume(listOf(slot1))
            assertEquals(mapOf(slot2 to 10L), HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY))

            // 同槽位新时间戳覆盖旧值
            reloaded.record(listOf(slot2), now = 20L)
            assertEquals(mapOf(slot2 to 20L), HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY))
            reloaded.consume(listOf(slot2))
            assertTrue(HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `删除记录损坏时抛出而不是当空表`() = runBlocking {
        val dir = Files.createTempDirectory("history-delete-corrupt").toFile()
        try {
            val file = file(dir)
            file.writeText("not-a-valid-journal\n")
            val journal = HistoryDeleteJournal(file)
            try {
                journal.pending(SyncEntity.HISTORY)
                throw AssertionError("损坏的删除记录应抛 IOException")
            } catch (_: IOException) {
                // expected
            }
            val slot = syncSlot(SyncEntity.HISTORY, "eh", 9)
            var failed = false
            try {
                journal.record(listOf(slot), now = 100L)
            } catch (_: IOException) {
                failed = true
            }
            assertTrue("损坏记录不能被覆盖或静默吞掉", failed)
            assertEquals("not-a-valid-journal\n", file.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `非法槽位不会被记录`() = runBlocking {
        val dir = Files.createTempDirectory("history-delete-invalid").toFile()
        try {
            val journal = HistoryDeleteJournal(file(dir))
            journal.record(listOf("favorite|eh:1", "garbage"), now = 1L)
            assertFalse(file(dir).exists())
            assertTrue(journal.pending(SyncEntity.HISTORY).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}
