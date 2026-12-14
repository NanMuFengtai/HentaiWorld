package com.hippo.ehviewer.util

import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 网络与图片加载诊断。
 *
 * 为什么要单独有这个：阅读器"翻到二十几页就不动了"这类问题，光看图片显示结果
 * 判断不了是「没发请求」「请求在飞但很慢」「请求全失败」还是「请求被取消」。
 * 这里把每一次图片/接口请求都记下来——用途、目标、结果、耗时、字节数——
 * 再按用途汇总，日志里就能直接看出卡在哪一环。
 *
 * 统计只放内存（不落盘、不占空间），由阅读器的定时快照写进日志文件；
 * 设置页里的「网络诊断」直接读这里。
 */
object NetStats {
    private const val MAX_EVENTS = 240

    /** 图片原图。 */
    const val KIND_NHENTAI_IMAGE = "N站原图"

    /** 图片缩略图（阅读器预览）。 */
    const val KIND_NHENTAI_THUMB = "N站缩略图"

    /** 详情页封面。 */
    const val KIND_NHENTAI_COVER = "N站封面"

    /** 接口：详情、列表、评论、cdn 列表。 */
    const val KIND_NHENTAI_API = "N站接口"

    const val KIND_JM_IMAGE = "禁漫原图"
    const val KIND_JM_API = "禁漫接口"
    const val KIND_EH_IMAGE = "E站原图"
    const val KIND_EH_API = "E站接口"

    class Bucket(private val kind: String) {
        val requests = AtomicLong(0)
        val succeeded = AtomicLong(0)
        val failed = AtomicLong(0)

        /** 被取消（翻页翻走了、退出阅读器）的请求，不算失败，但会中断下载。 */
        val interrupted = AtomicLong(0)
        val bytes = AtomicLong(0)
        val totalMillis = AtomicLong(0)
        val slowestMillis = AtomicLong(0)

        @Volatile
        private var lastError: String? = null

        @Volatile
        private var lastErrorAt = 0L

        fun markLastError(message: String) {
            lastError = message
            lastErrorAt = System.currentTimeMillis()
        }

        fun line(): String {
            val total = requests.get()
            if (total == 0L) return ""
            val ms = totalMillis.get()
            val avg = if (total > 0) ms / total else 0
            return buildString {
                append(kind).append("：")
                append(succeeded.get()).append('/').append(total).append(" 成功")
                if (failed.get() > 0) append("，").append(failed.get()).append(" 失败")
                if (interrupted.get() > 0) append("，").append(interrupted.get()).append(" 中断")
                append("，").append(formatBytes(bytes.get()))
                append("，平均 ").append(formatMillis(avg))
                if (slowestMillis.get() > 0) append("，最慢 ").append(formatMillis(slowestMillis.get()))
                lastError?.let { append("，最后错误：").append(it) }
            }
        }
    }

    private val buckets = ConcurrentHashMap<String, Bucket>()
    private val events = ArrayDeque<String>()
    private val bootAt = SystemClock.elapsedRealtime()
    private val totalBytes = AtomicLong(0)

    /**
     * 近期字节采样 `(elapsedRealtime, bytes)`，只看最近 [SPEED_WINDOW_MS]。
     *
     * 为什么不用累计平均（[averageBytesPerSecond]）：它被「刚开机那会儿很快」一直拖着，
     * 用户从 Wi-Fi 换到 2G 之后它还显示几十 KB/s 以上，阅读器分档就会判错。
     * 这里只留最近几秒的成功请求，测出来才是「现在这条网有多快」。
     */
    private class SpeedSample(val at: Long, val bytes: Long)

    private val samples = ArrayDeque<SpeedSample>()

    /**
     * 测速窗口只取最近 2 秒：慢网下 6 秒的窗口会被「刚进来的那点流量」拉长，
     * 读出来的数字比实际更慢；2 秒 + 相邻两次同一量级的读数足够判断档位。
     */
    private const val SPEED_WINDOW_MS = 2_000L

    /** 窗口里至少要有这么多字节才算「测到了」，否则返回 0 = 不知道网速。 */
    private const val SPEED_MIN_BYTES = 16_384L

    /** 至少要成功这么多次，避免「只下了一张缩略图」就下结论。 */
    private const val SPEED_MIN_SAMPLES = 2

    fun bucketOf(kind: String): Bucket = buckets.computeIfAbsent(kind) { Bucket(it) }

    /** 请求开始：返回一个起点句柄，结束时要原样传回。 */
    fun begin(): Long = SystemClock.elapsedRealtime()

    fun request(kind: String, url: String) {
        bucketOf(kind).requests.incrementAndGet()
        push("→ $kind ${shortUrl(url)}")
    }

    fun success(kind: String, url: String, bytes: Long, startedAt: Long) {
        val bucket = bucketOf(kind)
        val cost = elapsed(startedAt)
        bucket.succeeded.incrementAndGet()
        bucket.bytes.addAndGet(bytes)
        bucket.totalMillis.addAndGet(cost)
        bucket.slowestMillis.updateAndGet { if (cost > it) cost else it }
        totalBytes.addAndGet(bytes)
        synchronized(samples) {
            val now = SystemClock.elapsedRealtime()
            samples.addLast(SpeedSample(now, bytes))
            while (samples.isNotEmpty() && now - samples.first().at > SPEED_WINDOW_MS) {
                samples.removeFirst()
            }
        }
        push("✓ $kind ${shortUrl(url)} ${formatBytes(bytes)} ${formatMillis(cost)}")
    }

    fun failure(kind: String, url: String, error: String, startedAt: Long) {
        val bucket = bucketOf(kind)
        val cost = elapsed(startedAt)
        bucket.failed.incrementAndGet()
        bucket.totalMillis.addAndGet(cost)
        bucket.markLastError(error)
        push("✗ $kind ${shortUrl(url)} ${formatMillis(cost)} $error")
    }

    /** 请求被取消：这是「图片加载中断」的主要来源，必须单独看见。 */
    fun interrupted(kind: String, url: String, startedAt: Long) {
        val bucket = bucketOf(kind)
        bucket.interrupted.incrementAndGet()
        bucket.totalMillis.addAndGet(elapsed(startedAt))
        push("⊘ $kind ${shortUrl(url)} 已中断 ${formatMillis(elapsed(startedAt))}")
    }

    /** 还没到网络层就放弃的情况（比如图床地址为空、进度被跳过）。 */
    fun skipped(kind: String, reason: String) {
        bucketOf(kind).apply {
            requests.incrementAndGet()
            failed.incrementAndGet()
            markLastError(reason)
        }
        push("⊘ $kind 跳过：$reason")
    }

    fun summary(): String = buildString {
        val uptime = (SystemClock.elapsedRealtime() - bootAt) / 1000
        append("运行 ").append(uptime / 60).append(" 分 ").append(uptime % 60).append(" 秒\n")
        val ok = buckets.values.sumOf { it.succeeded.get() }
        val bad = buckets.values.sumOf { it.failed.get() }
        val cut = buckets.values.sumOf { it.interrupted.get() }
        append("总流量 ").append(formatBytes(totalBytes.get()))
        append("（成功 ").append(ok).append("，失败 ").append(bad).append("，中断 ").append(cut).append("）\n")
        append("平均速率 ").append(formatBytes(averageBytesPerSecond())).append("/s\n")
        val lines = buckets.values.map { it.line() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) {
            append("\n还没有记录到任何请求。")
        } else {
            append('\n')
            lines.forEach { append(it).append('\n') }
        }
    }

    /** 最近的请求流水，最新的在最后。 */
    fun recentEvents(count: Int = 120): String = synchronized(events) {
        if (events.isEmpty()) return "还没有记录到任何请求。"
        events.toList().takeLast(count.coerceIn(1, MAX_EVENTS)).joinToString("\n")
    }

    fun reset() {
        buckets.clear()
        synchronized(events) { events.clear() }
        totalBytes.set(0)
        synchronized(samples) { samples.clear() }
    }

    /** 汇总压成一行，给阅读器定时快照用。 */
    fun briefLine(): String {
        val ok = buckets.values.sumOf { it.succeeded.get() }
        val bad = buckets.values.sumOf { it.failed.get() }
        val cut = buckets.values.sumOf { it.interrupted.get() }
        val seconds = ((SystemClock.elapsedRealtime() - bootAt) / 1000).coerceAtLeast(1)
        val rate = formatBytes(totalBytes.get() / seconds) + "/s"
        return "net: 流量 ${formatBytes(totalBytes.get())} 平均 $rate 成功 $ok 失败 $bad 中断 $cut"
    }

    /** 平均下载速率（字节/秒），用来判断到底是不是带宽卡住了。 */
    fun averageBytesPerSecond(): Long {
        val seconds = ((SystemClock.elapsedRealtime() - bootAt) / 1000).coerceAtLeast(1)
        return totalBytes.get() / seconds
    }

    /**
     * 最近 [SPEED_WINDOW_MS] 的下载速率（字节/秒）；样本不足返回 0。
     *
     * 返回 0 表示「还不知道网速」（刚进阅读器、页面全走缓存），调用方**不能**当成
     * 「网速极慢」——那会把正常网络误判到弱网档，预热被无谓地砍掉。
     */
    fun recentBytesPerSecond(): Long = synchronized(samples) {
        if (samples.isEmpty()) return 0
        var bytes = 0L
        samples.forEach { bytes += it.bytes }
        if (bytes < SPEED_MIN_BYTES || samples.size < SPEED_MIN_SAMPLES) return 0
        bytes * 1000 / SPEED_WINDOW_MS
    }

    private fun push(line: String) {
        synchronized(events) {
            events.addLast(line)
            while (events.size > MAX_EVENTS) events.removeFirst()
        }
    }

    private fun elapsed(startedAt: Long): Long = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0)

    private fun shortUrl(url: String): String = runCatching {
        val host = url.substringAfter("://").substringBefore('/')
        val path = url.substringAfter("://").substringAfter('/', "")
        val name = path.substringAfterLast('/', "")
        if (name.isEmpty()) host else "$host/$name"
    }.getOrDefault(url.take(60))

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024 -> String.format("%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    private fun formatMillis(ms: Long): String = if (ms >= 1000) String.format("%.1fs", ms / 1000.0) else "${ms}ms"
}
