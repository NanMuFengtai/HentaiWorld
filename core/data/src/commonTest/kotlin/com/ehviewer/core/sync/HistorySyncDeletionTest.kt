package com.ehviewer.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * HISTORY 的快照会被历史条数上限截断：窗口滑动/缩限本身不能生成删除墓碑；
 * 只有显式删除记录才能产生 DEL，读取失败必须中止且不留 DEL。
 */
class HistorySyncDeletionTest {
    private val deviceId = "devA"
    private val options = SyncOptions(entities = listOf(SyncEntity.HISTORY))

    private fun historyData(count: Int): Map<String, Map<String, Any?>> = (1..count).associate { i ->
        syncSlot(SyncEntity.HISTORY, "eh", i.toLong()) to mapOf("time" to (1_000L + i))
    }

    private val newest500: Map<String, Map<String, Any?>> = historyData(501)
        .entries
        .sortedByDescending { (it.value["time"] as Number).toLong() }
        .take(500)
        .associate { it.key to it.value }

    private class FakeHistorySource(
        var snapshotData: Map<String, Map<String, Any?>> = emptyMap(),
        var failRead: Boolean = false,
    ) : SyncSource, SyncDeleteSource {
        val pending = LinkedHashMap<String, Long>()
        val consumed = mutableListOf<String>()

        override suspend fun snapshot(entity: String): Map<String, Map<String, Any?>> {
            if (failRead) error("database read failed")
            return snapshotData
        }

        override suspend fun pendingDeletes(entity: String): Map<String, Long> = pending.filterKeys { it.startsWith("$entity|") }

        override suspend fun consumeDeletes(entity: String, slots: Collection<String>) {
            for (slot in slots) pending.remove(slot)
            consumed += slots
        }
    }

    @Test
    fun `500 到 501 窗口滑动不生成历史删除`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeHistorySource(historyData(500))

        val first = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)
        assertEquals(500, first.size)
        assertTrue(first.none { it.isDelete })

        source.snapshotData = newest500
        val second = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 500, now = 2_000L)
        assertTrue(second.none { it.isDelete }, "历史窗口滑动不能产生 DEL：${second.filter { it.isDelete }.map { it.k }}")
        assertEquals(listOf("eh:501"), second.map { it.k })
        assertTrue(store.loadOps(deviceId).none { it.isDelete })
    }

    @Test
    fun `历史上限缩小不生成删除`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeHistorySource(historyData(500))
        log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)

        // 上限从 500 缩到 100：快照只留最新 100 条
        source.snapshotData = historyData(500)
            .entries
            .sortedByDescending { (it.value["time"] as Number).toLong() }
            .take(100)
            .associate { it.key to it.value }
        val second = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 500, now = 2_000L)
        assertTrue(second.none { it.isDelete }, "缩窗口不能当成用户删除")
        assertTrue(store.loadOps(deviceId).none { it.isDelete })
    }

    @Test
    fun `历史快照读取失败中止且不生成删除`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeHistorySource(historyData(500))
        log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)
        val savedBefore = store.loadOps(deviceId)
        val stateBefore = store.loadState(deviceId)

        source.snapshotData = historyData(10)
        source.failRead = true
        assertFailsWith<IllegalStateException> {
            log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 500, now = 2_000L)
        }
        assertEquals(savedBefore, store.loadOps(deviceId))
        assertEquals(stateBefore, store.loadState(deviceId))
        assertTrue(store.loadOps(deviceId).none { it.isDelete })
    }

    @Test
    fun `只有显式删除记录才生成墓碑并确认消费`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeHistorySource(historyData(500))
        log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)

        val deletedSlot = syncSlot(SyncEntity.HISTORY, "eh", 1)
        source.snapshotData = historyData(500) - deletedSlot
        source.pending[deletedSlot] = 9_999L
        val second = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 500, now = 2_000L)

        val tombstone = second.single()
        assertEquals(SyncOpType.DEL, tombstone.op)
        assertEquals(SyncEntity.HISTORY, tombstone.e)
        assertEquals("eh:1", tombstone.k)
        assertEquals(2_000L, tombstone.ts)
        assertTrue(source.pending.isEmpty(), "DEL 落本机日志后应确认消费")
        assertTrue(deletedSlot in source.consumed)
        assertTrue(store.loadOps(deviceId).any { it.isDelete && it.k == "eh:1" })
    }

    @Test
    fun `显式删除后当前仍存在的记录不生成墓碑但仍确认记录`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeHistorySource(historyData(5))
        log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)

        val slot = syncSlot(SyncEntity.HISTORY, "eh", 2)
        source.pending[slot] = 9_999L
        val second = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 5, now = 2_000L)
        assertTrue(second.isEmpty())
        assertTrue(source.pending.isEmpty())
        assertTrue(store.loadOps(deviceId).none { it.isDelete })
    }
}
