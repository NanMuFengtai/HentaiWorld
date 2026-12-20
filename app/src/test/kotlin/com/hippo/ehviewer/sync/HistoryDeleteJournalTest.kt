package com.hippo.ehviewer.sync

import com.ehviewer.core.sync.SyncDeleteRecord
import com.ehviewer.core.sync.SyncEntity
import com.ehviewer.core.sync.syncSlot
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
            val tokens = journal.record(listOf(slot1, slot2), now = 10L)
            assertEquals(setOf(slot1, slot2), tokens.keys)
            assertNotEquals(tokens.getValue(slot1), tokens.getValue(slot2))
            assertTrue("未确认的 intent 不能进入待同步 DEL", journal.pending(SyncEntity.HISTORY).isEmpty())
            assertEquals(
                mapOf(
                    slot1 to SyncDeleteRecord(time = 10L, revision = tokens.getValue(slot1)),
                    slot2 to SyncDeleteRecord(time = 10L, revision = tokens.getValue(slot2)),
                ),
                journal.uncommitted(SyncEntity.HISTORY),
            )
            assertTrue(journal.pending(SyncEntity.FAVORITE).isEmpty())

            journal.commit(mapOf(slot1 to tokens.getValue(slot1)))
            assertEquals(mapOf(slot1 to 10L), journal.pending(SyncEntity.HISTORY))
            assertEquals(mapOf(slot2 to 10L), journal.uncommitted(SyncEntity.HISTORY).mapValues { it.value.time })

            // 进程重启：intent 与 committed 状态都从文件恢复
            val reloaded = HistoryDeleteJournal(file(dir))
            assertEquals(mapOf(slot1 to 10L), reloaded.pending(SyncEntity.HISTORY))
            assertEquals(mapOf(slot2 to 10L), reloaded.uncommitted(SyncEntity.HISTORY).mapValues { it.value.time })

            reloaded.consume(
                SyncEntity.HISTORY,
                mapOf(slot1 to tokens.getValue(slot1), slot2 to tokens.getValue(slot2)),
            )
            assertEquals(
                "未确认记录不能被消费掉",
                mapOf(slot2 to 10L),
                HistoryDeleteJournal(file(dir)).uncommitted(SyncEntity.HISTORY).mapValues { it.value.time },
            )
            assertTrue(reloaded.pending(SyncEntity.HISTORY).isEmpty())

            reloaded.commit(mapOf(slot2 to tokens.getValue(slot2)))
            assertEquals(mapOf(slot2 to 10L), HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY))
            reloaded.consume(SyncEntity.HISTORY, mapOf(slot2 to tokens.getValue(slot2)))
            assertTrue(HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `已确认槽位再次 record 是新 intent，旧 commit 和旧 consume 都无效`() = runBlocking {
        val dir = Files.createTempDirectory("history-delete-generation").toFile()
        try {
            val slot = syncSlot(SyncEntity.HISTORY, "eh", 2)
            val journal = HistoryDeleteJournal(file(dir))
            val first = journal.record(listOf(slot), now = 10L).getValue(slot)
            journal.commit(mapOf(slot to first))
            assertEquals(mapOf(slot to 10L), journal.pending(SyncEntity.HISTORY))

            // 已确认删除未消费 → 重新加入 → 再次删除：必须在数据库删除成功前保持未确认
            val second = journal.record(listOf(slot), now = 20L).getValue(slot)
            assertNotEquals(first, second)
            assertTrue("新删除在 commit 前不能出现在待同步 DEL", journal.pending(SyncEntity.HISTORY).isEmpty())
            assertEquals(
                mapOf(slot to SyncDeleteRecord(time = 20L, revision = second)),
                journal.uncommitted(SyncEntity.HISTORY),
            )

            // 旧 commit 不得确认新 intent；重启后仍保持新 intent 未确认
            journal.commit(mapOf(slot to first))
            assertTrue(journal.pending(SyncEntity.HISTORY).isEmpty())
            val reloaded = HistoryDeleteJournal(file(dir))
            assertTrue(reloaded.pending(SyncEntity.HISTORY).isEmpty())
            assertEquals(second, reloaded.uncommitted(SyncEntity.HISTORY).getValue(slot).revision)

            // 只有匹配新 token 的 commit 才生效
            reloaded.commit(mapOf(slot to second))
            assertEquals(mapOf(slot to 20L), reloaded.pending(SyncEntity.HISTORY))

            // 又一轮 record 生成第三个 intent；旧 consume/commit 不得影响它
            val third = reloaded.record(listOf(slot), now = 30L).getValue(slot)
            assertNotEquals(second, third)
            assertTrue(reloaded.pending(SyncEntity.HISTORY).isEmpty())
            reloaded.consume(SyncEntity.HISTORY, mapOf(slot to second))
            assertEquals(third, reloaded.uncommitted(SyncEntity.HISTORY).getValue(slot).revision)
            reloaded.commit(mapOf(slot to second))
            assertTrue(reloaded.pending(SyncEntity.HISTORY).isEmpty())
            reloaded.commit(mapOf(slot to third))
            assertEquals(mapOf(slot to 30L), HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY))
            reloaded.consume(SyncEntity.HISTORY, mapOf(slot to second))
            assertEquals("旧 consume 不得消费新确认记录", mapOf(slot to 30L), HistoryDeleteJournal(file(dir)).pending(SyncEntity.HISTORY))
            reloaded.consume(SyncEntity.HISTORY, mapOf(slot to third))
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
            val oldTokens = HistoryDeleteJournal(file(dir)).record(listOf(slot), now = 50L)

            // 模拟进程在 DB 删除后、commit 前退出
            val reloaded = HistoryDeleteJournal(file(dir))
            assertTrue(reloaded.pending(SyncEntity.HISTORY).isEmpty())
            assertEquals(mapOf(slot to 50L), reloaded.uncommitted(SyncEntity.HISTORY).mapValues { it.value.time })

            val newTokens = reloaded.record(listOf(slot), now = 60L)
            assertNotEquals(oldTokens.getValue(slot), newTokens.getValue(slot))
            reloaded.commit(oldTokens)
            assertTrue("旧 token 不能确认新 intent", reloaded.pending(SyncEntity.HISTORY).isEmpty())
            reloaded.commit(newTokens)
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
    fun `旧版两列和三列删除记录可兼容读取`() = runBlocking {
        val dir = Files.createTempDirectory("history-delete-legacy").toFile()
        try {
            val twoCols = syncSlot(SyncEntity.HISTORY, "eh", 5)
            val threeColsIntent = syncSlot(SyncEntity.HISTORY, "eh", 6)
            val threeColsCommitted = syncSlot(SyncEntity.HISTORY, "eh", 7)
            file(dir).writeText("$twoCols\t123\n$threeColsIntent\t456\tI\n$threeColsCommitted\t789\tC\n")
            val journal = HistoryDeleteJournal(file(dir))
            assertEquals(mapOf(twoCols to 123L, threeColsCommitted to 789L), journal.pending(SyncEntity.HISTORY))
            assertEquals(
                mapOf(threeColsIntent to 456L),
                journal.uncommitted(SyncEntity.HISTORY).mapValues { it.value.time },
            )
            journal.commit(mapOf(threeColsIntent to 0L))
            assertEquals(
                mapOf(twoCols to 123L, threeColsIntent to 456L, threeColsCommitted to 789L),
                journal.pending(SyncEntity.HISTORY),
            )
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
            val tokens = journal.record(listOf("favorite|eh:1", "garbage"), now = 1L)
            assertTrue(tokens.isEmpty())
            assertFalse(file(dir).exists())
            assertTrue(journal.pending(SyncEntity.HISTORY).isEmpty())
            assertTrue(journal.uncommitted(SyncEntity.HISTORY).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}
