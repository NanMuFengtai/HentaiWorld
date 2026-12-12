package com.hippo.ehviewer.progress

import com.hippo.ehviewer.util.AppLog
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val TAG = "ProgressStore"

/**
 * 六个源共用的阅读进度表：`site:gid -> 看到第几页`。
 *
 * 为什么要有：六个源的进度以前各存各的——E 站写 Room 的 progress 表、nhentai 写自己的
 * history.json、禁漫长历史文件、hitomi/绅士漫画只在内存或半途，而用户（砖家 12-13）
 * 点出的硬指标是「异常退出重新打开，阅读进度不丢失」。那就要有一个所有源都写、
 * 所有页面都能读的地方。
 *
 * 设计取舍：
 * - 单文件 JSON（`files/progress.json`），不引 Room：这里存的是「最近看到的页」，
 *   不需要事务；一本一条，体量很小。
 * - 内存里先更新、落盘 500ms 防抖：翻页是连续的，每页写盘纯浪费。
 * - **所有读写都走同一把锁、同步完成**（文件很小）：调用方是阅读器和详情页，
 *   suspend + 协程排队反而会让「翻页写进度」和「退出时 flush」互相插队——
 *   第一版就是这么写的，单测里 rebind 之后读到空表，正是 flush 抢在 set 前面执行。
 * - 老的四套机制继续保留（不丢用户已有进度），这里是叠加写入、统一读取。
 */
object ProgressStore {

    @Serializable
    data class Entry(
        val page: Int,
        /** 总页数：知道时写上，用来判断「读完了」。 */
        val total: Int = 0,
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
    private val io = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "progress-store") }

    private var file: File? = null
    private var loaded = false
    private val entries = HashMap<String, Entry>()
    private var pendingFlush: ScheduledFuture<*>? = null

    private fun keyOf(site: String, id: Long) = "$site:$id"

    /** 绑定文件；App 启动时调用一次，测试里指到临时文件。 */
    fun bind(file: File) {
        synchronized(lock) {
            this.file = file
            loaded = false
            entries.clear()
        }
    }

    /** 读一本的进度；没有记录返回 null。 */
    fun pageOf(site: String, id: Long): Int? = synchronized(lock) {
        ensureLoadedLocked()
        entries[keyOf(site, id)]?.page
    }

    /** 详情页要「读到 x/y」，两个数一起给。 */
    fun entryOf(site: String, id: Long): Entry? = synchronized(lock) {
        ensureLoadedLocked()
        entries[keyOf(site, id)]
    }

    /**
     * 记一页。翻页会连续触发，所以只动内存 + 排一次 500ms 后的落盘。
     *
     * 同一本往回翻也写：退出去再进来应该回到最后停留的位置，而不是最远读到的地方。
     */
    fun set(site: String, id: Long, page: Int, total: Int = 0) {
        if (id <= 0L || page < 0) return
        synchronized(lock) {
            ensureLoadedLocked()
            val key = keyOf(site, id)
            val old = entries[key]
            if (old != null && old.page == page && (total <= 0 || old.total == total)) return
            entries[key] = Entry(
                page = page,
                total = total.takeIf { it > 0 } ?: old?.total ?: 0,
                updatedAt = System.currentTimeMillis(),
            )
        }
        scheduleFlush()
    }

    /** 立刻落盘（退出阅读器、进后台时用）。 */
    fun flush() {
        pendingFlush?.cancel(false)
        pendingFlush = null
        synchronized(lock) { writeLocked() }
    }

    private fun scheduleFlush() {
        synchronized(lock) {
            if (pendingFlush != null) return
            pendingFlush = io.schedule({
                synchronized(lock) {
                    pendingFlush = null
                    writeLocked()
                }
            }, 500, TimeUnit.MILLISECONDS)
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

    private fun writeLocked() {
        val target = file ?: return
        val snapshot = Snapshot(entries = HashMap(entries))
        runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(json.encodeToString(snapshot))
            if (!tmp.renameTo(target)) {
                target.writeText(json.encodeToString(snapshot))
                tmp.delete()
            }
        }.onFailure { AppLog.w(TAG, "write failed", it) }
    }

    /** 测试用：清空内存与磁盘，别把上一个用例的数据带进来。 */
    internal fun resetForTest() {
        synchronized(lock) {
            pendingFlush?.cancel(false)
            pendingFlush = null
            loaded = false
            entries.clear()
            file?.delete()
        }
    }
}
