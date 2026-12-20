package com.hippo.ehviewer.progress

import com.hippo.ehviewer.util.AppLog
import com.hippo.ehviewer.util.AtomicFiles
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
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
 *
 * 数据安全边界：
 * - 未成功加载（[loaded] 为 false）或没有改动（[dirty] 为 false）时，[flush] 不序列化、不写盘；
 * - 读/解析失败先把原文件改名为 `<name>.corrupt-<时间戳>` 保留原字节，再以空表继续；
 *   改名失败时阻止后续写入，直到能保住原文件为止；
 * - 写失败不吞：保留 dirty，[flush] 返回 [FlushResult.FAILED]，下一次可重试；
 * - 每份绑定文件有独立代次与写盘序号，切换文件后旧文件的在途写盘不会写进新文件，
 *   旧快照也不会盖住新快照。
 */
object ProgressStore {

    /** [flush] 的结果：无改动/未加载不写、已持久化、写盘失败（已保留 dirty 可重试）。 */
    enum class FlushResult {
        NO_CHANGES,
        WRITTEN,
        FAILED,
    }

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

    private enum class WriteOutcome {
        WRITTEN,
        ALREADY_WRITTEN,
        FAILED,
        STALE,
    }

    /** 某次 bind 的独立文件代次：写盘锁与已写序号只属于这一个文件，切文件后互不干扰。 */
    private class FileState(
        val file: File,
        val generation: Long,
    ) {
        val writeLock = Any()
        var writtenSeq = 0L

        /** 已 prepare 但尚未得出写盘结果的请求；受 [lock] 保护。 */
        val inFlight = LinkedHashSet<WriteTicket>()
    }

    /** 一次已 prepare 写请求的完成凭证：flush 等待它拿到真实的 WRITTEN/FAILED。 */
    private class WriteTicket(
        val seq: Long,
        val generation: Long,
        val fileState: FileState,
    ) {
        val done = CountDownLatch(1)

        @Volatile
        var outcome: WriteOutcome? = null
    }

    private data class WriteRequest(
        val fileState: FileState,
        val generation: Long,
        val seq: Long,
        val snapshot: Snapshot,
        val ticket: WriteTicket,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }
    private val lock = Any()

    private val io = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "progress-store") }

    /** 当前绑定文件与代次；测试 resetForTest 后会为 null。 */
    private var state: FileState? = null
    private var generation = 0L
    private var loaded = false
    private val entries = HashMap<String, Entry>()
    private var pendingFlush: ScheduledFuture<*>? = null
    private var drainToken = 0L
    private var snapshotSeq = 0L

    /** 内存里有还没落到磁盘的改动。写盘期间又翻页时靠它决定要不要再写一次。 */
    private var dirty = false

    /** 读失败但原文件还没成功改名备份；在保住证据前拒绝覆盖目标文件。 */
    private var needsQuarantine = false

    /**
     * 测试注入的写盘函数（默认走 [AtomicFiles.writeText]）；生产代码始终为 null。
     * 只用于稳定复现写失败/在途写盘切文件，不改变生产路径。
     */
    @Volatile
    internal var writeTextForTest: ((File, String) -> Boolean)? = null

    /** 测试注入：快照 prepare 完成后在锁内回调（只做非阻塞信号）；生产恒为 null。 */
    @Volatile
    internal var onWritePreparedForTest: (() -> Unit)? = null

    /** UI 订阅用：每次内存里的进度变了就 +1，详情页据此重读 [entryOf]。 */
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private fun keyOf(site: String, id: String) = "$site:$id"

    /** 绑定文件；App 启动时调用一次，测试里指到临时文件。 */
    fun bind(file: File) {
        synchronized(lock) {
            pendingFlush?.cancel(false)
            pendingFlush = null
            drainToken += 1
            generation += 1
            state = FileState(file = file, generation = generation)
            loaded = false
            entries.clear()
            dirty = false
            snapshotSeq = 0L
            needsQuarantine = false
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
        val changed = synchronized(lock) {
            ensureLoadedLocked()
            val key = keyOf(site, id)
            val old = entries[key]
            if (old != null && old.page == page && (total <= 0 || old.total == total) && old.chapter == chapter) {
                return@synchronized false
            }
            entries[key] = Entry(
                page = page,
                total = total.takeIf { it > 0 } ?: old?.total ?: 0,
                chapter = chapter ?: old?.chapter,
                updatedAt = System.currentTimeMillis(),
            )
            dirty = true
            true
        }
        if (!changed) return
        _version.value += 1
        scheduleFlush()
    }

    /** 删掉一本的进度（同步墓碑 / 重置已下载画廊进度用）；有改动才会落盘并通知订阅者。 */
    fun remove(site: String, id: String): Boolean {
        val removed = synchronized(lock) {
            ensureLoadedLocked()
            if (entries.remove(keyOf(site, id)) != null) {
                dirty = true
                true
            } else {
                false
            }
        }
        if (removed) {
            _version.value += 1
            scheduleFlush()
        }
        return removed
    }

    /**
     * 立刻落盘（退出阅读器、进后台时用）。
     *
     * - 尚未加载或没有未落盘改动且无在途写：不序列化、不碰文件，返回 [FlushResult.NO_CHANGES]；
     * - 写成功：返回 [FlushResult.WRITTEN]；
     * - 写失败：保留 dirty，返回 [FlushResult.FAILED]，下一次 flush 会重试；
     * - 若本线程进入时其他线程已经 prepare 了写盘（同步 flush 或后台 drain），
     *   必须等这些在途写完成，再按其真实结果返回 WRITTEN / FAILED，不能因 dirty 暂时为
     *   false 就提前返回 NO_CHANGES / WRITTEN。失败的在途写不会在这里被自动重试。
     */
    fun flush(): FlushResult {
        var waitedForWrite = false
        while (true) {
            var ownRequest: WriteRequest? = null
            var waitTickets: List<WriteTicket> = emptyList()
            synchronized(lock) {
                if (!loaded) return FlushResult.NO_CHANGES
                if (dirty) {
                    pendingFlush?.cancel(false)
                    pendingFlush = null
                    drainToken += 1
                    if (state == null) return FlushResult.NO_CHANGES
                    ownRequest = prepareWriteLocked()
                    if (ownRequest == null) return FlushResult.FAILED
                } else {
                    val current = state ?: return FlushResult.NO_CHANGES
                    val inflight = current.inFlight.toList()
                    if (inflight.isEmpty()) {
                        return if (waitedForWrite) FlushResult.WRITTEN else FlushResult.NO_CHANGES
                    }
                    waitTickets = inflight
                }
            }
            val request = ownRequest
            if (request != null) {
                return completeFlushWrite(request, writeRequest(request))
            }

            waitTickets.forEach { ticket -> runCatching { ticket.done.await() } }
            val latestTicket = waitTickets.maxByOrNull { it.seq } ?: continue
            var loopAgain = false
            val result = synchronized(lock) {
                if (state !== latestTicket.fileState || latestTicket.generation != generation) {
                    return@synchronized FlushResult.NO_CHANGES
                }
                val outcome = latestTicket.outcome
                if (outcome == WriteOutcome.FAILED && snapshotSeq == latestTicket.seq) {
                    // 写者已恢复 dirty；等待方直接回报失败，不替它自动重试，由调用方显式重试。
                    dirty = true
                    FlushResult.FAILED
                } else if (dirty || snapshotSeq > latestTicket.seq || state?.inFlight?.isNotEmpty() == true) {
                    loopAgain = true
                    FlushResult.NO_CHANGES
                } else {
                    when (outcome) {
                        WriteOutcome.WRITTEN, WriteOutcome.ALREADY_WRITTEN -> FlushResult.WRITTEN
                        WriteOutcome.FAILED -> {
                            dirty = true
                            FlushResult.FAILED
                        }
                        WriteOutcome.STALE, null -> FlushResult.NO_CHANGES
                    }
                }
            }
            if (loopAgain) {
                waitedForWrite = true
                continue
            }
            return result
        }
    }

    /**
     * 排一次异步落盘。
     *
     * 延迟 0：强退丢页的窗口就是这几十毫秒到几毫秒，越短越好。写盘期间又翻了页，
     * drain 会把 `dirty` 再写一轮，所以不会漏。
     */
    private fun scheduleFlush() {
        synchronized(lock) {
            scheduleFlushLocked()
        }
    }

    private fun scheduleFlushLocked() {
        if (!dirty || pendingFlush != null || state == null) return
        val gen = generation
        val token = ++drainToken
        pendingFlush = io.schedule({ drain(gen, token) }, FLUSH_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    private fun drain(gen: Long, token: Long) {
        while (true) {
            val request = synchronized(lock) {
                if (gen != generation || token != drainToken) return
                if (!dirty) {
                    pendingFlush = null
                    return
                }
                if (state == null) {
                    pendingFlush = null
                    return
                }
                val prepared = prepareWriteLocked()
                if (prepared == null) {
                    pendingFlush = null
                    return
                }
                prepared
            }
            when (val outcome = writeRequest(request)) {
                WriteOutcome.WRITTEN, WriteOutcome.ALREADY_WRITTEN -> {
                    synchronized(lock) {
                        finishWriteLocked(request, outcome)
                        if (gen != generation || token != drainToken) return
                        if (dirty) {
                            return@synchronized
                        } else {
                            pendingFlush = null
                            return
                        }
                    }
                }
                WriteOutcome.FAILED -> {
                    synchronized(lock) {
                        var reschedule = false
                        if (request.generation == generation && snapshotSeq == request.seq) {
                            // 写盘期间又有新改动：旧请求失败时仍要保留 dirty，并排一次重试；
                            // 若没有新改动则等下一次 flush/set 触发，避免磁盘持续失败时空转。
                            reschedule = dirty
                            dirty = true
                        }
                        finishWriteLocked(request, WriteOutcome.FAILED)
                        if (gen == generation && token == drainToken) {
                            pendingFlush = null
                            if (reschedule) scheduleFlushLocked()
                        }
                    }
                    return
                }
                WriteOutcome.STALE -> {
                    synchronized(lock) { finishWriteLocked(request, WriteOutcome.STALE) }
                    return
                }
            }
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val target = state?.file ?: return
        if (!target.exists()) return
        if (target.isFile && target.length() == 0L) {
            AppLog.i(TAG, "loaded 0 entries from empty ${target.name}")
            return
        }
        try {
            val snapshot = json.decodeFromString<Snapshot>(target.readText())
            entries.putAll(snapshot.entries)
            AppLog.i(TAG, "loaded ${entries.size} entries from ${target.name}")
        } catch (t: Throwable) {
            AppLog.w(TAG, "read failed, preserving ${target.name}", t)
            needsQuarantine = true
            quarantineTargetLocked(target)
        }
    }

    /**
     * 把读不出来的原文件整份移到同目录的 `<name>.corrupt-<时间戳>`。
     * 移动成功才允许后续新快照写回原路径；移动失败则保留 [needsQuarantine]，
     * 写入前会再次尝试，保不住原文件就拒绝覆盖。
     */
    private fun quarantineTargetLocked(target: File): Boolean {
        val parent = target.absoluteFile.parentFile
        val stamp = System.currentTimeMillis()
        var suffix = 0
        var backup = File(parent, "${target.name}.corrupt-$stamp")
        while (backup.exists()) {
            suffix += 1
            backup = File(parent, "${target.name}.corrupt-$stamp-$suffix")
        }
        val moved = runCatching { Files.move(target.toPath(), backup.toPath()) }.isSuccess
        val preserved = moved || (!target.exists() && backup.exists())
        return if (preserved) {
            needsQuarantine = false
            AppLog.w(TAG, "preserved unreadable progress as ${backup.name}")
            true
        } else {
            needsQuarantine = true
            AppLog.w(TAG, "failed to preserve unreadable progress; writes blocked")
            false
        }
    }

    private fun ensureQuarantineLocked(current: FileState): Boolean {
        if (!needsQuarantine) return true
        val target = current.file
        if (!target.exists()) {
            needsQuarantine = false
            return true
        }
        return quarantineTargetLocked(target)
    }

    private fun prepareWriteLocked(): WriteRequest? {
        val current = state ?: return null
        if (!ensureQuarantineLocked(current)) return null
        snapshotSeq += 1
        val ticket = WriteTicket(seq = snapshotSeq, generation = generation, fileState = current)
        val request = WriteRequest(
            fileState = current,
            generation = generation,
            seq = snapshotSeq,
            snapshot = Snapshot(entries = HashMap(entries)),
            ticket = ticket,
        )
        current.inFlight.add(ticket)
        dirty = false
        onWritePreparedForTest?.invoke()
        return request
    }

    private fun writeRequest(request: WriteRequest): WriteOutcome {
        val fileState = request.fileState
        val activeBeforeEncode = synchronized(lock) {
            request.generation == generation && state === fileState
        }
        if (!activeBeforeEncode) return WriteOutcome.STALE
        val text = try {
            json.encodeToString(request.snapshot)
        } catch (t: Throwable) {
            AppLog.w(TAG, "encode failed", t)
            return WriteOutcome.FAILED
        }
        synchronized(fileState.writeLock) {
            val active = synchronized(lock) {
                request.generation == generation && state === fileState
            }
            if (!active) return WriteOutcome.STALE
            if (request.seq <= fileState.writtenSeq) return WriteOutcome.ALREADY_WRITTEN
            val ok = try {
                writeTextForTest?.invoke(fileState.file, text) ?: AtomicFiles.writeText(fileState.file, text)
            } catch (t: Throwable) {
                AppLog.w(TAG, "write failed for ${fileState.file.name}", t)
                return WriteOutcome.FAILED
            }
            if (!ok) {
                AppLog.w(TAG, "write failed for ${fileState.file.name}")
                return WriteOutcome.FAILED
            }
            fileState.writtenSeq = request.seq
            return WriteOutcome.WRITTEN
        }
    }

    private fun completeFlushWrite(request: WriteRequest, outcome: WriteOutcome): FlushResult {
        synchronized(lock) {
            if (outcome == WriteOutcome.FAILED && request.generation == generation && snapshotSeq == request.seq) {
                dirty = true
            }
            finishWriteLocked(request, outcome)
            return when (outcome) {
                WriteOutcome.WRITTEN, WriteOutcome.ALREADY_WRITTEN -> FlushResult.WRITTEN
                WriteOutcome.FAILED -> FlushResult.FAILED
                WriteOutcome.STALE -> FlushResult.NO_CHANGES
            }
        }
    }

    private fun finishWriteLocked(request: WriteRequest, outcome: WriteOutcome) {
        request.fileState.inFlight.remove(request.ticket)
        request.ticket.outcome = outcome
        request.ticket.done.countDown()
    }

    /**
     * 测试用：清理所有内存状态、取消待写任务并解绑文件，不删除也不改写磁盘上的文件。
     * 等已经进入写盘临界区的旧请求收尾，避免它在 cleanup 之后继续写文件。
     */
    internal fun resetForTest() {
        var previous: FileState? = null
        var previousTickets: List<WriteTicket> = emptyList()
        synchronized(lock) {
            pendingFlush?.cancel(false)
            pendingFlush = null
            drainToken += 1
            generation += 1
            previous = state
            previousTickets = state?.inFlight?.toList().orEmpty()
            state = null
            loaded = false
            entries.clear()
            dirty = false
            snapshotSeq = 0L
            needsQuarantine = false
            writeTextForTest = null
            onWritePreparedForTest = null
        }
        previous?.let { synchronized(it.writeLock) { } }
        previousTickets.forEach { ticket -> runCatching { ticket.done.await() } }
    }

    /** 落盘调度延迟（毫秒）。0 = 翻完立刻写，强退窗口只剩一次写盘的时间。 */
    private const val FLUSH_DELAY_MS = 0L
}
