package com.hippo.ehviewer.sync

import com.ehviewer.core.sync.SyncDeleteRecord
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
 * 真正删除时先写一条未确认、带唯一 token 的 intent，数据库删除成功后再用同一个 token
 * 标 committed，只有 committed 记录才会被 [com.ehviewer.core.sync.SyncLocalLog] 当成 DEL 墓碑。
 *
 * 每次 record 都是全新的 intent（哪怕同槽位之前已 committed），旧 token 的 commit/consume
 * 不能确认或消费新 intent。这样同步先拍旧快照、随后删除、期间又删除一次的并发交错不会
 * 把未成功的新删除当成已确认，也不会把旧记录误消费掉。文件损坏或读失败必须抛出，不能当空表。
 */
internal class HistoryDeleteJournal(private val file: File) {
    private data class Entry(val time: Long, val token: Long, val committed: Boolean)

    private val mutex = Mutex()
    private var loaded = false
    private val records = LinkedHashMap<String, Entry>()

    /** 独立持久化的单调 token 计数器；不随记录被 consume 清空而回退。 */
    private var nextToken = 1L

    /**
     * 记录一批新的删除意图，返回槽位 → 本次 intent token。
     *
     * 同槽位已有记录（包括已 committed）也替换成新的未确认 intent；时间只前进不后退。
     */
    suspend fun record(slots: Collection<String>, now: Long = System.currentTimeMillis()): Map<String, Long> = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            val valid = slots.filter { it.startsWith(HISTORY_PREFIX) }.distinct()
            if (valid.isEmpty()) return@withLock emptyMap()
            val before = LinkedHashMap(records)
            val beforeNext = nextToken
            var token = nextToken
            val assigned = LinkedHashMap<String, Long>()
            for (slot in valid) {
                val previous = records[slot]
                records[slot] = Entry(
                    time = if (previous == null) now else maxOf(previous.time, now),
                    token = token,
                    committed = false,
                )
                assigned[slot] = token
                token++
            }
            persistOrRollback(before, beforeNext, token)
            assigned
        }
    }

    /** 数据库删除成功后才确认；只有 slot 与当前 intent 的 token 都匹配才生效。 */
    suspend fun commit(tokens: Map<String, Long>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            val before = LinkedHashMap(records)
            var changed = false
            for ((slot, token) in tokens) {
                val previous = records[slot] ?: continue
                if (previous.token == token && !previous.committed) {
                    records[slot] = previous.copy(committed = true)
                    changed = true
                }
            }
            if (!changed) return@withLock
            persistOrRollback(before, nextToken, nextToken)
        }
    }

    /** 已确认、允许生成 DEL 的记录（带时间与 token）。 */
    suspend fun pendingForSync(entity: String): Map<String, SyncDeleteRecord> = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            if (entity != SyncEntity.HISTORY) {
                emptyMap()
            } else {
                val result = LinkedHashMap<String, SyncDeleteRecord>()
                records.forEach { (slot, entry) ->
                    if (entry.committed) result[slot] = SyncDeleteRecord(entry.time, entry.token)
                }
                result
            }
        }
    }

    /** 已确认记录的删除时间，供页面/测试查看。 */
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

    /** 尚未确认的最新意图（带 token），用于崩溃后对照数据库恢复。 */
    suspend fun uncommitted(entity: String): Map<String, SyncDeleteRecord> = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            if (entity != SyncEntity.HISTORY) {
                emptyMap()
            } else {
                val result = LinkedHashMap<String, SyncDeleteRecord>()
                records.forEach { (slot, entry) ->
                    if (!entry.committed) result[slot] = SyncDeleteRecord(entry.time, entry.token)
                }
                result
            }
        }
    }

    /** DEL 已写入本机同步日志并落盘后消费；只移除 token 仍与读取时一致的已确认记录。 */
    suspend fun consume(entity: String, revisions: Map<String, Long>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            if (entity != SyncEntity.HISTORY) return@withLock
            val before = LinkedHashMap(records)
            var removed = false
            for ((slot, revision) in revisions) {
                val previous = records[slot] ?: continue
                if (previous.committed && previous.token == revision) {
                    records.remove(slot)
                    removed = true
                }
            }
            if (!removed) return@withLock
            persistOrRollback(before, nextToken, nextToken)
        }
    }

    private fun persistOrRollback(before: Map<String, Entry>, beforeNext: Long, newNext: Long) {
        if (!AtomicFiles.writeText(file, serialize(records, newNext))) {
            records.clear()
            records.putAll(before)
            nextToken = beforeNext
            throw IOException("保存历史删除同步记录失败：${file.name}")
        }
        nextToken = newNext
    }

    private fun loadLocked() {
        if (loaded) return
        if (!file.exists()) {
            nextToken = 1L
            loaded = true
            return
        }
        val parsed = LinkedHashMap<String, Entry>()
        var parsedNext: Long? = null
        var lineNo = 0
        for (line in file.readText().lineSequence()) {
            lineNo++
            if (line.isBlank()) continue
            if (line.startsWith("#")) {
                if (parsedNext != null || parsed.isNotEmpty()) {
                    throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
                }
                val parts = line.split('\t')
                if (parts.size != 3 || parts[0] != HEADER_PREFIX || parts[1] != FORMAT_VERSION) {
                    throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
                }
                val counter = parts[2].toLongOrNull()
                if (counter == null || counter < 1) {
                    throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
                }
                parsedNext = counter
                continue
            }
            val parts = line.split('\t')
            if (parts.size !in 2..4) {
                throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
            }
            val slot = parts[0]
            val time = parts[1].toLongOrNull()
            val committed: Boolean
            val token: Long
            when (parts.size) {
                2 -> {
                    // 最早版本的两列格式没有状态位，按已确认读取。
                    committed = true
                    token = 0L
                }
                3 -> {
                    // 上一版的 `slot\ttime\tI|C` 没有 token，旧格式记录统一沿用 0。
                    committed = parseState(parts[2], lineNo)
                    token = 0L
                }
                else -> {
                    token = parts[2].toLongOrNull() ?: throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
                    if (token < 0) throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
                    committed = parseState(parts[3], lineNo)
                }
            }
            if (!slot.startsWith(HISTORY_PREFIX) || time == null || time <= 0) {
                throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
            }
            val previous = parsed[slot]
            val next = Entry(time = time, token = token, committed = committed)
            if (previous == null ||
                next.time > previous.time ||
                (
                    next.time == previous.time && (
                        (next.committed && !previous.committed) ||
                            (next.committed == previous.committed && next.token > previous.token)
                        )
                    )
            ) {
                parsed[slot] = next
            }
        }
        val maxToken = parsed.values.maxOfOrNull { it.token } ?: 0L
        nextToken = if (parsedNext != null) {
            if (parsedNext <= maxToken) {
                throw IOException("历史删除同步记录损坏（token 计数器不大于记录值）：${file.name}")
            }
            parsedNext
        } else {
            // 旧格式没有独立计数器：首次加载按现存记录最大值初始化，后续写入会立刻落盘计数器。
            maxOf(1L, maxToken + 1)
        }
        records.clear()
        records.putAll(parsed)
        loaded = true
    }

    private fun parseState(raw: String, lineNo: Int): Boolean = when (raw) {
        "C" -> true
        "I" -> false
        else -> throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
    }

    private fun serialize(values: Map<String, Entry>, nextToken: Long): String = buildString {
        append(HEADER_PREFIX).append('\t').append(FORMAT_VERSION).append('\t').append(nextToken)
        values.entries.sortedBy { it.key }.forEach { (slot, entry) ->
            append('\n')
            append(slot).append('\t').append(entry.time).append('\t').append(entry.token).append('\t')
            append(if (entry.committed) "C" else "I")
        }
    }

    companion object {
        private const val HISTORY_PREFIX = "${SyncEntity.HISTORY}|"
        private const val HEADER_PREFIX = "#HW-HISTORY-DELETE-JOURNAL"
        private const val FORMAT_VERSION = "1"

        val shared: HistoryDeleteJournal by lazy {
            HistoryDeleteJournal(File(appCtx.filesDir, "sync/history-deletes.tsv"))
        }
    }
}
