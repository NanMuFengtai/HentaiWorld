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
    fun `删除记录先落 intent 确认后进入待同步并持久化消费`() = runBlocking {
        val dir = Files.createTempDirectory("history-delete-test").toFile()
        try {
            val slot1 = syncSlot(SyncEntity.HISTORY, "eh", 1)
            val slot2 = syncSlot(SyncEntity.HISTORY, "eh", 2)
            val journal = HistoryDeleteJournal(file(dir))
            journal.record(listOf(slot1, slot2), now = 10L)
            assertTrue("未确认的 intent 不能进入待同步 DEL", journal.pending(SyncEntity.HISTORY).isEmpty())
            assertEquals(mapOf(slot1 to 10L, slot2 to 10L), journal.uncommitted(SyncEntity.HISTORY))
            assertTrue(journal.pending(SyncEntity.FAVORITE).isEmpty())

            journal.commit(listOf(slot1))
            assertEquals(mapOf(slot1 to 10L), journal.pending(SyncEntity.HISTORY))
            assertEquals(mapOf(slot2 to 10L), journal.uncommitted(SyncEntity.HISTORY))

            // 进程重启：intent 与 committed 状态都从文件恢复
            val reloaded = HistoryDeleteJournal(file(dir))
            assertEquals(mapOf(slot1 to 10L), reloaded.pending(SyncEntity.HISTORY))
            assertEquals(mapOf(slot2 to 10L), reloaded.uncommitted(SyncEntity.HISTORY))

            reloaded.consume(listOf(slot1, slot2))
            assertEquals("未确认记录不能被消费掉", mapOf(slot2 to 10L), HistoryDeleteJournal(file(dir)).uncommitted(SyncEntity.HISTORY))
            assertTrue(reloaded.pending(SyncEntity.HISTORY).isEmpty())

            reloaded.commit(listOf(slot2))
            // 已确认记录再次 record 只推进时间，不降级回 intent
            reloaded.record(listOf(slot2), now = 20L)
            assertEquals(mapOf(slot2 to 20L), HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY))
            assertTrue(reloaded.uncommitted(SyncEntity.HISTORY).isEmpty())
            reloaded.consume(listOf(slot2))
            assertTrue(HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `删除完成但未确认标记前崩溃时 intent 保留且不会误当已删除`() = runBlocking {
        val dir = Files.createTempDirectory("history-delete-crash").toFile()
        try {
            val slot = syncSlot(SyncEntity.HISTORY, "eh", 7)
            HistoryDeleteJournal(file(dir)).record(listOf(slot), now = 50L)

            // 模拟进程在 DB 删除后、commit 前退出
            val reloaded = HistoryDeleteJournal(file(dir))
            assertTrue(reloaded.pending(SyncEntity.HISTORY).isEmpty())
            assertEquals(mapOf(slot to 50L), reloaded.uncommitted(SyncEntity.HISTORY))

            reloaded.record(listOf(slot), now = 60L)
            assertEquals("重复 intent 只推进时间", mapOf(slot to 60L), reloaded.uncommitted(SyncEntity.HISTORY))
            reloaded.commit(listOf(slot))
            assertEquals(mapOf(slot to 60L), HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `删除完成后对照数据库只补标已经消失的 intent`() = runBlocking {
        val present = syncSlot(SyncEntity.HISTORY, "eh", 1)
        val missing = syncSlot(SyncEntity.HISTORY, "eh", 2)
        val malformed = "HISTORY|not-a-key"
        val intents = mapOf(present to 1L, missing to 2L, malformed to 3L)
        val gone = historyDeleteSlotsAlreadyGone(intents) { site, gid -> !(site == "eh" && gid == 2L) }
        assertEquals(listOf(missing), gone)
    }

    @Test
    fun `旧版两列删除记录按已确认读取`() = runBlocking {
        val dir = Files.createTempDirectory("history-delete-legacy").toFile()
        try {
            val slot = syncSlot(SyncEntity.HISTORY, "eh", 5)
            file(dir).writeText("$slot\t123\n")
            val journal = HistoryDeleteJournal(file(dir))
            assertEquals(mapOf(slot to 123L), journal.pending(SyncEntity.HISTORY))
            assertTrue(journal.uncommitted(SyncEntity.HISTORY).isEmpty())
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
            assertTrue(journal.uncommitted(SyncEntity.HISTORY).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}
