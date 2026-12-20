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
 * 真正删除时在这里先写一条待同步记录，[com.ehviewer.core.sync.SyncLocalLog] 只从这里生成 DEL 墓碑。
 * 文件损坏或读失败必须抛出，不能当空表（否则删除记录丢失或错误覆盖）；提交成功前不删记录。
 */
internal class HistoryDeleteJournal(private val file: File) {
    private val mutex = Mutex()
    private var loaded = false
    private val pending = LinkedHashMap<String, Long>()

    suspend fun record(slots: Collection<String>, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            val valid = slots.filter { it.startsWith(HISTORY_PREFIX) }
            if (valid.isEmpty()) return@withLock
            val before = LinkedHashMap(pending)
            for (slot in valid) {
                val previous = pending[slot]
                if (previous == null || now > previous) pending[slot] = now
            }
            if (pending == before) return@withLock
            if (!AtomicFiles.writeText(file, serialize(pending))) {
                pending.clear()
                pending.putAll(before)
                throw IOException("保存历史删除同步记录失败：${file.name}")
            }
        }
    }

    suspend fun pending(entity: String): Map<String, Long> = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            if (entity != SyncEntity.HISTORY) emptyMap() else LinkedHashMap(pending)
        }
    }

    suspend fun consume(slots: Collection<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            loadLocked()
            val before = LinkedHashMap(pending)
            var removed = false
            for (slot in slots) {
                if (pending.remove(slot) != null) removed = true
            }
            if (!removed) return@withLock
            if (!AtomicFiles.writeText(file, serialize(pending))) {
                pending.clear()
                pending.putAll(before)
                throw IOException("确认历史删除同步记录失败：${file.name}")
            }
        }
    }

    private fun loadLocked() {
        if (loaded) return
        if (!file.exists()) {
            loaded = true
            return
        }
        val parsed = LinkedHashMap<String, Long>()
        var lineNo = 0
        for (line in file.readText().lineSequence()) {
            lineNo++
            if (line.isBlank()) continue
            val sep = line.lastIndexOf('\t')
            if (sep <= 0 || sep >= line.length - 1) {
                throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
            }
            val slot = line.substring(0, sep)
            val time = line.substring(sep + 1).toLongOrNull()
            if (!slot.startsWith(HISTORY_PREFIX) || time == null || time <= 0) {
                throw IOException("历史删除同步记录损坏（第 $lineNo 行）：${file.name}")
            }
            parsed[slot] = maxOf(parsed[slot] ?: 0L, time)
        }
        pending.clear()
        pending.putAll(parsed)
        loaded = true
    }

    private fun serialize(values: Map<String, Long>): String = values.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}\t${it.value}" }

    companion object {
        private const val HISTORY_PREFIX = "${SyncEntity.HISTORY}|"

        val shared: HistoryDeleteJournal by lazy {
            HistoryDeleteJournal(File(appCtx.filesDir, "sync/history-deletes.tsv"))
        }
    }
}
