package com.ehviewer.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * WebDAV 同步里「本地隐藏收藏」的差异语义。
 *
 * 隐藏标记是本机偏好，不同步：隐藏槽位既不能生成 SET，也不能因为快照里没有它而被当成
 * 本地删除生成 DEL。清掉标记并重新收藏后，下一轮必须重新生成更高 seq 的 SET 恢复。
 */
class FavoriteHiddenSyncTest {
    private val options = SyncOptions(entities = listOf(SyncEntity.FAVORITE))
    private val deviceId = "devA"
    private val slot = syncSlot(SyncEntity.FAVORITE, "nhentai", 1L)

    private class FakeFavoriteSource : SyncSource {
        val data = LinkedHashMap<String, Map<String, Any?>>()
        val suppressed = LinkedHashSet<String>()

        override suspend fun snapshot(entity: String): Map<String, Map<String, Any?>> = if (entity == SyncEntity.FAVORITE) data.toMap() else emptyMap()

        override suspend fun suppressedSlots(entity: String): Set<String> = if (entity == SyncEntity.FAVORITE) suppressed.toSet() else emptySet()
    }

    @Test
    fun `已同步收藏隐藏后不生成 SET 或 DEL 且其它设备保留`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeFavoriteSource()
        source.data[slot] = mapOf("time" to 100L)

        val first = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)
        assertEquals(1, first.size)
        assertEquals(SyncOpType.SET, first.single().op)
        assertTrue(store.loadState(deviceId).containsKey(slot))
        val opsBeforeHide = store.loadOps(deviceId)
        val seqBeforeHide = first.single().seq

        // 用户选择「仅移除本地」：本地行没了，同时写入本机隐藏标记（快照与 suppressed 都排除它）
        source.data.remove(slot)
        source.suppressed += slot

        val hiddenRound1 = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = seqBeforeHide, now = 2_000L)
        assertTrue(hiddenRound1.isEmpty(), "隐藏槽位不能生成 SET/DEL：${hiddenRound1.map { "${it.op}:${it.slot}" }}")
        assertEquals(opsBeforeHide, store.loadOps(deviceId), "本机日志里不能多出隐藏槽位的删除记录")
        assertFalse(store.loadState(deviceId).containsKey(slot), "隐藏槽位不再留在已同步基线里")

        val hiddenRound2 = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = seqBeforeHide, now = 3_000L)
        assertTrue(hiddenRound2.isEmpty())

        // 其它设备/远端仍只看到原来的 SET，没有墓碑，不会被删除
        val merged = SyncMerge.merge(store.loadOps(deviceId), now = 4_000L)
        assertFalse(merged.tombstones.containsKey(slot))
        assertTrue(merged.live.containsKey(slot))
        assertTrue(backingOps(store).none { it.isDelete && it.slot == slot })
    }

    @Test
    fun `从未同步过的隐藏收藏不生成 SET`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeFavoriteSource()
        source.data[slot] = mapOf("time" to 100L)
        source.suppressed += slot

        val first = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L)
        val second = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 10, now = 2_000L)

        assertTrue(first.isEmpty(), "隐藏的新条目不能推 SET")
        assertTrue(second.isEmpty())
        assertTrue(backingOps(store).isEmpty())
        assertTrue(store.loadState(deviceId).isEmpty())
    }

    @Test
    fun `清隐藏标记后重新收藏生成更高 seq 的 SET 恢复`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeFavoriteSource()
        source.data[slot] = mapOf("time" to 100L)

        val initial = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 0, now = 1_000L).single()
        source.data.remove(slot)
        source.suppressed += slot
        log.collectLocalChanges(source, options, deviceId, knownMaxSeq = initial.seq, now = 2_000L)

        // 用户明确重新收藏：清掉隐藏标记，本地收藏重新出现（新时间）
        source.suppressed.clear()
        source.data[slot] = mapOf("time" to 3_000L)
        val restored = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = initial.seq, now = 4_000L)

        val op = restored.single()
        assertEquals(SyncOpType.SET, op.op)
        assertEquals(slot, op.slot)
        assertTrue(op.seq > initial.seq, "恢复的 SET 必须比旧状态 seq 更高")
        assertEquals("3000", op.d?.get("time").toString())
        assertTrue(backingOps(store).none { it.isDelete && it.slot == slot })

        val merged = SyncMerge.merge(store.loadOps(deviceId), now = 5_000L)
        assertEquals(op.seq, merged.live.getValue(slot).seq)
        assertFalse(merged.tombstones.containsKey(slot))
    }

    @Test
    fun `remember 排除隐藏槽位且清标记后由下一轮补 SET`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeFavoriteSource()
        val other = syncSlot(SyncEntity.FAVORITE, "nhentai", 2L)
        source.data[slot] = mapOf("time" to 100L)
        source.data[other] = mapOf("time" to 100L)
        source.suppressed += slot

        log.remember(deviceId, source, options)
        val remembered = store.loadState(deviceId)
        assertFalse(remembered.containsKey(slot), "隐藏槽位不能写进 remember 基线")
        assertTrue(remembered.containsKey(other))

        source.suppressed.clear()
        source.data[slot] = mapOf("time" to 200L)
        val next = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 10, now = 2_000L)

        assertEquals(listOf(slot), next.map { it.slot })
        assertEquals(SyncOpType.SET, next.single().op)
    }

    @Test
    fun `隐藏期间远端删除后本地不补推 SET 重新收藏才用更高 seq 恢复`() = runTest {
        val store = InMemorySyncLogStore()
        val log = SyncLocalLog(store)
        val source = FakeFavoriteSource()
        source.data[slot] = mapOf("time" to 100L)
        source.suppressed += slot
        // 隐藏期间另一台设备删除了该收藏：远端墓碑 seq=50；本机隐藏中不补推 SET
        val remoteTombstone = SyncOp(
            seq = 50,
            dev = "devB",
            ts = 1_000L,
            e = SyncEntity.FAVORITE,
            k = "nhentai:1",
            op = SyncOpType.DEL,
        )
        assertTrue(log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 50, now = 2_000L).isEmpty())
        val mergedHidden = SyncMerge.merge(store.loadOps(deviceId) + remoteTombstone, now = 3_000L)
        assertTrue(mergedHidden.tombstones.containsKey(slot))

        // 用户重新收藏后本地 SET 必须压过远端墓碑并恢复
        source.suppressed.clear()
        source.data[slot] = mapOf("time" to 4_000L)
        val restored = log.collectLocalChanges(source, options, deviceId, knownMaxSeq = 50, now = 4_000L).single()
        assertEquals(SyncOpType.SET, restored.op)
        assertTrue(restored.seq > 50)
        val mergedRestored = SyncMerge.merge(store.loadOps(deviceId) + remoteTombstone, now = 5_000L)
        assertEquals(restored.seq, mergedRestored.live.getValue(slot).seq)
        assertFalse(mergedRestored.tombstones.containsKey(slot))
    }

    private suspend fun backingOps(store: InMemorySyncLogStore): List<SyncOp> = store.loadOps(deviceId).ifEmpty { store.loadOps("devB") }
}
