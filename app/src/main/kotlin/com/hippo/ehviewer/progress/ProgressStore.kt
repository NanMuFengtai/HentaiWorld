package com.hippo.ehviewer.progress

import com.hippo.ehviewer.util.AppLog
import com.hippo.ehviewer.util.AtomicFiles
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val TAG = "ProgressStore"

/**
 * 六个源共用的阅读进度表：`site:id -> 看到第几页`。
 *
 * 为什么要有：六个源的进度以前各存各的——E 站写 Room 的 progress 表、nhentai 写自己的
 * history.json、禁漫长历史文件、hitomi/绅士漫画只在内存或半途，而用户（砖家 12-13）
 * 点出的硬指标是「异常退出重新打开，阅读进度不丢失」。那就要有一个所有源都写、
 * 所有页面都能读的地方。
 *
 * 设计取舍：
 * - 单文件 JSON（`files/progress.json`），不引 Room：这里存的是「最近看到的页」，
 *   不需要事务；一本一条，体量很小。
 * - **id 是字符串**：哔咔的本子 id 是 24 位十六进制、hitomi 是数字串，之前用 Long
 *   装不下，导致这两个源压根没写进统一表（质检 12-13 查出来的）。
 * - **多话本连「哪一话」一起记**（[Entry.chapter]）：禁漫/哔咔一话一条，详情页续读
 *   才知道回哪一话，而不是只回第几页。
 * - 内存里先更新、**立刻**异步落盘（0 延迟 + dirty 合并）：以前是 500ms 防抖，
 *   翻页后强退就丢一页（质检实测 419ms 还是旧值）。现在窗口缩到一次写盘（几毫秒），
 *   强退基本来不及卡进去。
 * - **所有读写都走同一把锁**：调用方是阅读器和详情页，suspend + 协程排队反而会让
 *   「翻页写进度」和「退出时 flush」互相插队。但序列化与写盘移到锁外，避免写文件时
 *   卡住主线程的翻页回调。
 * - 老的四套机制继续保留（不丢用户已有进度），这里是叠加写入、统一读取。
 */
object ProgressStore {

    @Serializable
    data class Entry(
        val page: Int,
        /** 总页数：知道时写上，用来判断「读完了」。 */
        val total: Int = 0,
        /** 多话本的「哪一话」（禁漫 chapterId / 哔咔 chapterId）；单话本为 null。 */
        val chapter: String? = null,
        val updatedAt: Long = 0L,
    )

    @Serializable
    private data class Snapshot(
        val version: Int = 1,
        val entries: Map<String, Entry> = emptyMap(),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }
    private val lock = Any()

    /** 保护写盘顺序：快照在 [lock] 里取号，磁盘写入按号单调，旧快照不能盖住新快照。 */
    private val fileLock = Any()
    private val io = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "progress-store") }

    private var file: File? = null
    private var loaded = false
    private val entries = HashMap<String, Entry>()
    private var pendingFlush: ScheduledFuture<*>? = null
    private var snapshotSeq = 0L
    private var writtenSeq = 0L

    /** 内存里有还没落到磁盘的改动。写盘期间又翻页时靠它决定要不要再写一次。 */
    private var dirty = false

    /** UI 订阅用：每次内存里的进度变了就 +1，详情页据此重读 [entryOf]。 */
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private fun keyOf(site: String, id: String) = "$site:$id"

    /** 绑定文件；App 启动时调用一次，测试里指到临时文件。 */
    fun bind(file: File) {
        synchronized(lock) {
            this.file = file
            loaded = false
            entries.clear()
            dirty = false
            snapshotSeq = 0L
            synchronized(fileLock) { writtenSeq = 0L }
        }
    }

    /** 读一本的进度；没有记录返回 null。 */
    fun pageOf(site: String, id: String): Int? = synchronized(lock) {
        ensureLoadedLocked()
        entries[keyOf(site, id)]?.page
    }

    /** 详情页要「读到 x/y」和「上次是哪一话」，一起给。 */
    fun entryOf(site: String, id: String): Entry? = synchronized(lock) {
        ensureLoadedLocked()
        entries[keyOf(site, id)]
    }

    /**
     * 全量只读快照（键是 `site:id`）。
     *
     * 只给「没有自己历史存储的源」补历史用：hitomi / 绅士漫画以前只写进度不写历史，
     * 抽屉历史页里永远找不到读过的那本。这里不改任何状态，快照拿走随便读。
     */
    fun snapshot(): Map<String, Entry> = synchronized(lock) {
        ensureLoadedLocked()
        entries.toMap()
    }

    /**
     * 记一页。翻页会连续触发，所以只动内存 + 立刻排一次异步落盘（写盘期间的新改动会合并）。
     *
     * 同一本往回翻也写：退出去再进来应该回到最后停留的位置，而不是最远读到的地方。
     */
    fun set(site: String, id: String, page: Int, total: Int = 0, chapter: String? = null) {
        if (id.isBlank() || page < 0) return
        synchronized(lock) {
            ensureLoadedLocked()
            val key = keyOf(site, id)
            val old = entries[key]
            if (old != null && old.page == page && (total <= 0 || old.total == total) && old.chapter == chapter) return
            entries[key] = Entry(
                page = page,
                total = total.takeIf { it > 0 } ?: old?.total ?: 0,
                chapter = chapter ?: old?.chapter,
                updatedAt = System.currentTimeMillis(),
            )
        }
        _version.value += 1
        scheduleFlush()
    }

    /** 删掉一本的进度（同步墓碑 / 重置已下载画廊进度用）；有改动才会落盘并通知订阅者。 */
    fun remove(site: String, id: String): Boolean {
        val removed = synchronized(lock) {
            ensureLoadedLocked()
            entries.remove(keyOf(site, id)) != null
        }
        if (removed) {
            _version.value += 1
            scheduleFlush()
        }
        return removed
    }

    /** 立刻落盘（退出阅读器、进后台时用）：把当前内存状态同步写到磁盘。 */
    fun flush() {
        val (seq, snapshot) = synchronized(lock) {
            pendingFlush?.cancel(false)
            pendingFlush = null
            dirty = false
            nextSnapshotLocked()
        }
        writeSnapshot(seq, snapshot)
    }

    /**
     * 排一次异步落盘。
     *
     * 延迟 0：强退丢页的窗口就是这几十毫秒到几毫秒，越短越好。写盘期间又翻了页，
     * drain 会把 `dirty` 再写一轮，所以不会漏。
     */
    private fun scheduleFlush() {
        synchronized(lock) {
            dirty = true
            if (pendingFlush != null) return
            pendingFlush = io.schedule({ drain() }, FLUSH_DELAY_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun drain() {
        while (true) {
            val (seq, snapshot) = synchronized(lock) {
                dirty = false
                nextSnapshotLocked()
            }
            writeSnapshot(seq, snapshot)
            val more = synchronized(lock) {
                if (dirty) {
                    true
                } else {
                    pendingFlush = null
                    false
                }
            }
            if (!more) return
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val target = file ?: return
        if (!target.exists()) return
        runCatching {
            val snapshot = json.decodeFromString<Snapshot>(target.readText())
            entries.putAll(snapshot.entries)
            AppLog.i(TAG, "loaded ${entries.size} entries from ${target.name}")
        }.onFailure { AppLog.w(TAG, "read failed, start empty", it) }
    }

    private fun nextSnapshotLocked(): Pair<Long, Snapshot> {
        snapshotSeq += 1
        return snapshotSeq to Snapshot(entries = HashMap(entries))
    }

    private fun writeSnapshot(seq: Long, snapshot: Snapshot) {
        val target = file ?: return
        val text = json.encodeToString(snapshot)
        synchronized(fileLock) {
            // 两个写者（flush 与 drain）可能乱序拿到 fileLock：序号小的晚到了就跳过。
            if (seq <= writtenSeq) return
            if (AtomicFiles.writeText(target, text)) {
                writtenSeq = seq
            } else {
                AppLog.w(TAG, "write failed")
            }
        }
    }

    /** 测试用：清空内存与磁盘，别把上一个用例的数据带进来。 */
    internal fun resetForTest() {
        synchronized(lock) {
            pendingFlush?.cancel(false)
            pendingFlush = null
            loaded = false
            entries.clear()
            dirty = false
            file?.delete()
            snapshotSeq = 0L
            synchronized(fileLock) { writtenSeq = 0L }
        }
    }

    /** 落盘调度延迟（毫秒）。0 = 翻完立刻写，强退窗口只剩一次写盘的时间。 */
    private const val FLUSH_DELAY_MS = 0L
}
