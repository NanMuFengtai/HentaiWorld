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
        var failPendingRead: Boolean = false
        var onPendingRead: (() -> Unit)? = null

        override suspend fun snapshot(entity: String): Map<String, Map<String, Any?>> {
            if (failRead) error("database read failed")
            return snapshotData
        }

        override suspend fun pendingDeletes(entity: String): Map<String, SyncDeleteRecord> {
            onPendingRead?.invoke()
            onPendingRead = null
            if (failPendingRead) error("pending delete read failed")
            return pending.filterKeys { it.startsWith("$entity|") }
                .mapValues { (_, time) -> SyncDeleteRecord(time = time, revision = time) }
        }

        override suspend fun consumeDeletes(entity: String, deletes: Map<String, SyncDeleteRecord>) {
            for (slot in deletes.keys) pending.remove(slot)
            consumed += deletes.keys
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
        assertEquals(9_999L, tombstone.ts)
        assertTrue(source.pending.isEmpty(), "DEL 落本机日志后应确认消费")
        assertTrue(deletedSlot in source.consumed)
        assertTrue(store.loadOps(deviceId).any { it.isDelete && it.k == "eh:1" })
    }

    @Test
    fun `显式删除后重新出现且时间晚于删除的记录不生成墓碑但仍确认`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeHistorySource(historyData(5))
        log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)

        val slot = syncSlot(SyncEntity.HISTORY, "eh", 2)
        source.pending[slot] = 9_999L
        // 删除后又重新加入历史：新条目时间晚于删除时间
        source.snapshotData = historyData(5) + (slot to mapOf("time" to 10_000L))
        val second = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 5, now = 2_000L)
        assertTrue(second.none { it.isDelete }, "删除后重新存在的记录不能生成 DEL：${second.map { it.k }}")
        val readd = second.single()
        assertEquals(SyncOpType.SET, readd.op)
        assertEquals("eh:2", readd.k)
        assertTrue(source.pending.isEmpty())
        assertTrue(store.loadOps(deviceId).none { it.isDelete })
    }

    @Test
    fun `读取已确认删除之后再采集快照仍生成墓碑并消费`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeHistorySource(historyData(5))
        log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)

        val slot = syncSlot(SyncEntity.HISTORY, "eh", 1)
        // 先读已确认删除；此时删除已完成，随后采集的快照里条目已消失。
        source.onPendingRead = {
            source.snapshotData = historyData(5) - slot
            source.pending[slot] = 2_000L
        }
        val second = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 5, now = 2_000L)

        val del = second.single()
        assertEquals(SyncOpType.DEL, del.op)
        assertEquals("eh:1", del.k)
        assertTrue(source.pending.isEmpty(), "已确认删除生成 DEL 后应消费")
        val saved = store.loadOps(deviceId)
        assertEquals(1, saved.count { it.isDelete })
        assertTrue(source.consumed.contains(slot))

        // 下一轮快照已没有该条目：历史隐式缺失跳过，不再重复生成 DEL
        val third = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 6, now = 3_000L)
        assertTrue(third.isEmpty())
        assertEquals(1, store.loadOps(deviceId).count { it.isDelete })
    }

    @Test
    fun `删除在读取待同步记录之后才提交本轮不误删下一轮补 DEL`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeHistorySource(historyData(5))
        log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)

        val slot = syncSlot(SyncEntity.HISTORY, "eh", 1)
        // 本轮读取 pending 时删除还没 commit，快照已缺该条：HISTORY 隐式缺失不生成 DEL。
        source.snapshotData = historyData(5) - slot
        val second = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 5, now = 2_000L)
        assertTrue(second.none { it.isDelete })
        assertTrue(store.loadOps(deviceId).none { it.isDelete })

        // 下一轮删除已 committed，必须补出 DEL 并消费。
        source.pending[slot] = 2_000L
        val third = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 5, now = 3_000L)
        val del = third.single()
        assertEquals(SyncOpType.DEL, del.op)
        assertEquals("eh:1", del.k)
        assertTrue(source.pending.isEmpty())
    }

    @Test
    fun `待同步删除读取失败中止且不保存状态`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeHistorySource(historyData(5))
        log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)
        val savedBefore = store.loadOps(deviceId)
        val stateBefore = store.loadState(deviceId)

        source.failPendingRead = true
        assertFailsWith<IllegalStateException> {
            log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 5, now = 2_000L)
        }
        assertEquals(savedBefore, store.loadOps(deviceId))
        assertEquals(stateBefore, store.loadState(deviceId))
    }
}
