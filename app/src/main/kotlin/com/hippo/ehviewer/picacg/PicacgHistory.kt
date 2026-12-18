package com.hippo.ehviewer.picacg

import com.hippo.ehviewer.util.AppLog
import com.hippo.ehviewer.util.AtomicFiles
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import splitties.init.appCtx

private const val TAG = "PicacgHistory"

/**
 * 哔咔的阅读历史/进度。
 *
 * 进度按 **(本子 id, 话)** 记：同一本读到第 2 话第 5 页，和第 1 话的页码互不影响。
 * 和 nhentai 一样不进 Room——哔咔的 id 是字符串，塞进 (SITE, GID) 主键要改迁移，
 * 先单独存 JSON，等数据层真要做「统一历史」再收编。
 */
@Serializable
data class PicacgHistoryEntry(
    val id: String,
    /** 话标识，和 `SourceChapter.id` 一致（"1".."n"）。 */
    val chapter: String,
    val title: String = "",
    val pages: Int = 0,
    val timestamp: Long = 0,
    /** 上次看到第几页（0 基）。 */
    val lastPage: Int = 0,
) {
    val key: String get() = "$id#$chapter"
}

/** 同步批量写一条进度：chapter 为空时写该本最近读过的一话。 */
internal data class PicacgProgressUpdate(val chapter: String?, val lastPage: Int)

object PicacgHistory {

    private const val MAX = 500

    private val json = Json { ignoreUnknownKeys = true }
    private val file = File(appCtx.filesDir, "picacg/history.json")
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableEntries = MutableStateFlow<List<PicacgHistoryEntry>>(emptyList())

    @Volatile
    private var loaded = false

    val entries: StateFlow<List<PicacgHistoryEntry>> = mutableEntries

    suspend fun load() {
        mutex.withLock { loadLocked() }
    }

    fun record(entry: PicacgHistoryEntry) {
        scope.launch {
            mutex.withLock {
                loadLocked()
                val merged = mutableListOf(entry)
                merged += mutableEntries.value.filter { it.key != entry.key }
                mutableEntries.value = merged.take(MAX)
                saveLocked()
            }
        }
    }

    /** 只更新这一话的页码，不动时间戳顺序以外的字段。 */
    fun saveProgress(id: String, chapter: String, lastPage: Int) {
        scope.launch {
            mutex.withLock {
                loadLocked()
                val existing = mutableEntries.value.firstOrNull { it.key == "$id#$chapter" }
                val updated = existing?.copy(lastPage = lastPage, timestamp = System.currentTimeMillis())
                    ?: PicacgHistoryEntry(
                        id = id,
                        chapter = chapter,
                        timestamp = System.currentTimeMillis(),
                        lastPage = lastPage,
                    )
                mutableEntries.value = (listOf(updated) + mutableEntries.value.filter { it.key != updated.key }).take(MAX)
                saveLocked()
            }
        }
    }

    fun progressOf(id: String, chapter: String): Int = mutableEntries.value.firstOrNull { it.key == "$id#$chapter" }?.lastPage ?: 0

    /**
     * 这本**最近读过**的是哪一话（按时间戳）。
     *
     * 详情页主按钮用它决定续读哪一话：原来固定进第一话，读到第 2 话再回详情会被送回去。
     * 没有记录返回 null。
     */
    fun latestChapter(id: String): String? = mutableEntries.value.filter { it.id == id }.maxByOrNull { it.timestamp }?.chapter

    /** 清掉一本所有话的页码（保留历史条目；重置已下载/同步删除进度用）。 */
    suspend fun clearProgress(id: String) = applyProgressBatch(emptyMap(), setOf(id))

    /**
     * 挂起版清空：用于统一历史按源清空（#28）。先把磁盘文件原子写成 `[]`，
     * 成功后才清内存；写失败会抛异常，内存与磁盘都不动。
     */
    suspend fun clearAll() {
        mutex.withLock {
            if (file.exists() &&
                !AtomicFiles.writeText(file, json.encodeToString(emptyList<PicacgHistoryEntry>()))
            ) {
                throw IOException("清空哔咔历史失败")
            }
            loaded = true
            mutableEntries.value = emptyList()
        }
    }

    /** 异步清空（现有 UI 便利入口）；失败只记日志，清空结果以 [clearAll] 为准。 */
    fun clear() {
        scope.launch {
            runCatching { clearAll() }.onFailure { AppLog.w(TAG, "清空历史失败", it) }
        }
    }

    /**
     * 同步进度写到已有条目：带 chapter 就写那一话，否则写这本最近读的那一话。
     * 不新建条目（远端没有标题/话名）。
     */
    suspend fun syncProgress(id: String, chapter: String?, lastPage: Int) = applyProgressBatch(mapOf(id to PicacgProgressUpdate(chapter, lastPage)), emptySet())

    /**
     * 同步批量：同一把锁里合完再落一次盘，避免每条进度重写整个 history.json。
     * 先应用更新再清页（墓碑优先）；没有变化不写盘，失败异常照常交给调用方。
     */
    internal suspend fun applyProgressBatch(updates: Map<String, PicacgProgressUpdate>, clears: Set<String>) {
        if (updates.isEmpty() && clears.isEmpty()) return
        mutex.withLock {
            loadLocked()
            var current = mutableEntries.value
            var changed = false
            if (updates.isNotEmpty()) {
                val targets = HashMap<String, PicacgProgressUpdate>()
                for ((id, update) in updates) {
                    val target = if (!update.chapter.isNullOrBlank()) {
                        current.firstOrNull { it.id == id && it.chapter == update.chapter }
                    } else {
                        current.filter { it.id == id }.maxByOrNull { it.timestamp }
                    } ?: continue
                    targets[target.key] = update
                }
                current = current.map { entry ->
                    val update = targets[entry.key] ?: return@map entry
                    val merged = entry.copy(lastPage = update.lastPage.coerceAtLeast(0))
                    if (merged != entry) {
                        changed = true
                        merged
                    } else {
                        entry
                    }
                }
            }
            if (clears.isNotEmpty()) {
                current = current.map { entry ->
                    if (entry.id in clears && entry.lastPage != 0) {
                        changed = true
                        entry.copy(lastPage = 0)
                    } else {
                        entry
                    }
                }
            }
            if (!changed) return@withLock
            mutableEntries.value = current
            saveLocked()
        }
    }

    private fun loadLocked() {
        if (loaded) return
        loaded = true
        runCatching {
            if (!file.isFile) return@runCatching
            mutableEntries.value = json.decodeFromString<List<PicacgHistoryEntry>>(file.readText())
        }.onFailure { AppLog.w(TAG, "读取历史失败", it) }
    }

    private fun saveLocked() {
        if (!AtomicFiles.writeText(file, json.encodeToString(mutableEntries.value))) {
            AppLog.w(TAG, "保存历史失败")
        }
    }
}
