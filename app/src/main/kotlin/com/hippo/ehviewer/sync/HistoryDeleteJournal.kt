package com.hippo.ehviewer.sync

import com.ehviewer.core.sync.SyncEntity
import com.hippo.ehviewer.util.AtomicFiles
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import splitties.init.appCtx

/**
 * 用户主动删除历史的持久记录。
 *
 * HISTORY 的同步快照只取最近 `historyLimit` 条，不能拿「上次有、这次快照没有」推断删除；
 * 真正删除时先写一条未确认的 intent，数据库删除成功后再标 committed，只有 committed 记录
 * 才会被 [com.ehviewer.core.sync.SyncLocalLog] 当成 DEL 墓碑。
 *
 * 这样同步先拍下含该条目的旧快照、之后删除才完成时，不会把旧快照误判成「删除后又重新出现」
 * 而丢掉 DEL；删除完成但来不及标 committed 就崩溃/退出时，intent 仍在盘上，
 * 下次可对照数据库补标。文件损坏或读失败必须抛出，不能当空表。
 */
internal class HistoryDeleteJournal(private val file: File) {
    private data class Entry(val time: Long, val committed: Boolean)

    private val mutex = Mutex()
    private var loaded = false
    private val records = LinkedHashMap<String, Entry>()

    /** 记录删除意图；同槽位只推进时间，不把已 committed 的记录降级。 */
    suspend fun record(slots: Collection<String>, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            val valid = slots.filter { it.startsWith(HISTORY_PREFIX) }.distinct()
            if (valid.isEmpty()) return@withLock
            val before = LinkedHashMap(records)
            var changed = false
            for (slot in valid) {
                val previous = records[slot]
                val next = if (previous == null) {
                    Entry(time = now, committed = false)
                } else {
                    Entry(time = maxOf(previous.time, now), committed = previous.committed)
                }
                if (previous != next) {
                    records[slot] = next
                    changed = true
                }
            }
            if (!changed) return@withLock
            persistOrRollback(before)
        }
    }

    /** 数据库删除成功后才确认；没有对应 intent 的槽位忽略。 */
    suspend fun commit(slots: Collection<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            val before = LinkedHashMap(records)
            var changed = false
            for (slot in slots) {
                val previous = records[slot] ?: continue
                if (!previous.committed) {
                    records[slot] = previous.copy(committed = true)
                    changed = true
                }
            }
            if (!changed) return@withLock
            persistOrRollback(before)
        }
    }

    /** 已确认、允许生成 DEL 的记录。 */
    suspend fun pending(entity: String): Map<String, Long> = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            if (entity != SyncEntity.HISTORY) {
                emptyMap()
            } else {
                val result = LinkedHashMap<String, Long>()
                records.forEach { (slot, entry) -> if (entry.committed) result[slot] = entry.time }
                result
            }
        }
    }

    /** 尚未确认的意图；用于删除完成前崩溃后对照数据库恢复。 */
    suspend fun uncommitted(entity: String): Map<String, Long> = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            if (entity != SyncEntity.HISTORY) {
                emptyMap()
            } else {
                val result = LinkedHashMap<String, Long>()
                records.forEach { (slot, entry) -> if (!entry.committed) result[slot] = entry.time }
                result
            }
        }
    }

    /** DEL 已写入本机同步日志并落盘后消费；未确认的 intent 不会被消费。 */
    suspend fun consume(slots: Collection<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            val before = LinkedHashMap(records)
            var removed = false
            for (slot in slots) {
                if (records[slot]?.committed == true) {
                    records.remove(slot)
                    removed = true
                }
            }
            if (!removed) return@withLock
            persistOrRollback(before)
        }
    }

    private fun persistOrRollback(before: Map<String, Entry>) {
        if (!AtomicFiles.writeText(file, serialize(records))) {
            records.clear()
            records.putAll(before)
            throw IOException("保存历史删除同步记录失败：${file.name}")
        }
    }

    private fun loadLocked() {
        if (loaded) return
        if (!file.exists()) {
            loaded = true
            return
        }
        val parsed = LinkedHashMap<String, Entry>()
        var lineNo = 0
        for (line in file.readText().lineSequence()) {
            lineNo++
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size !in 2..3) {
                throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
            }
            val slot = parts[0]
            val time = parts[1].toLongOrNull()
            // 旧版两列格式没有状态位，按已确认读取；新格式为 I（intent）/ C（committed）。
            val committed = when (parts.getOrNull(2)) {
                null, "C" -> true
                "I" -> false
                else -> throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
            }
            if (!slot.startsWith(HISTORY_PREFIX) || time == null || time <= 0) {
                throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
            }
            val previous = parsed[slot]
            val next = Entry(time = time, committed = committed)
            if (previous == null ||
                next.time > previous.time ||
                (next.time == previous.time && next.committed && !previous.committed)
            ) {
                parsed[slot] = next
            }
        }
        records.clear()
        records.putAll(parsed)
        loaded = true
    }

    private fun serialize(values: Map<String, Entry>): String = values.entries.sortedBy { it.key }.joinToString("\n") { (slot, entry) ->
        "$slot\t${entry.time}\t${if (entry.committed) "C" else "I"}"
    }

    companion object {
        private const val HISTORY_PREFIX = "${SyncEntity.HISTORY}|"

        val shared: HistoryDeleteJournal by lazy {
            HistoryDeleteJournal(File(appCtx.filesDir, "sync/history-deletes.tsv"))
        }
    }
}
