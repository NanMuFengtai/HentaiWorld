package com.hippo.ehviewer.history

import com.hippo.ehviewer.util.AtomicFiles
import java.io.File
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 「该来源历史何时被清空」的持久标记。
 *
 * hitomi / 绅士漫画没有独立历史文件，历史页会把 `ProgressStore` 里的旧阅读进度补写进
 * `HISTORY`（[UnifiedHistory.backfillProgressHistory]）。清空历史按设计要求**不动阅读进度**，
 * 所以必须记住清空时刻：之后回填只允许补 `updatedAt` 晚于该时刻的新进度，旧进度不会被
 * 重新写回历史；清空后重新阅读产生的进度时间更新，仍能正常出现在历史里。
 *
 * 文本一行一条 `source<TAB>epochMillis`，经 [AtomicFiles] 原子替换；文件损坏或读失败
 * 按「没有标记」处理（最坏只是回填旧数据，不阻止页面打开）。
 */
internal class HistoryClearMarks(private val file: File) {
    private val mutex = Mutex()
    private var loaded = false
    private val marks = HashMap<String, Long>()

    /** 记录这些来源在 [at] 被清空；只增不减。落盘失败抛异常，调用方不会继续删除历史。 */
    suspend fun markCleared(sources: Collection<String>, at: Long) = mutex.withLock {
        loadLocked()
        val next = HashMap(marks)
        for (source in sources) {
            next[source] = maxOf(next[source] ?: 0L, at)
        }
        if (next != marks) {
            if (!AtomicFiles.writeText(file, serialize(next))) {
                throw IOException("保存历史清空标记失败：${file.name}")
            }
            marks.clear()
            marks.putAll(next)
        }
    }

    /** [updatedAt] 不晚于该来源最近一次清空时刻的进度，不再回填进历史。 */
    suspend fun shouldBackfill(source: String, updatedAt: Long): Boolean = mutex.withLock {
        loadLocked()
        val clearedAt = marks[source] ?: 0L
        clearedAt == 0L || updatedAt > clearedAt
    }

    private fun loadLocked() {
        if (loaded) return
        loaded = true
        runCatching {
            if (!file.isFile) return
            file.readLines().forEach { line ->
                val sep = line.indexOf('\t')
                if (sep <= 0) return@forEach
                val source = line.substring(0, sep).trim()
                val time = line.substring(sep + 1).trim().toLongOrNull() ?: return@forEach
                if (source.isNotEmpty() && time > 0) {
                    marks[source] = maxOf(marks[source] ?: 0L, time)
                }
            }
        }
    }

    private fun serialize(values: Map<String, Long>): String = values.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}\t${it.value}" }
}
