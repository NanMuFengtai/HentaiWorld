package com.hippo.ehviewer.util

import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.ehviewer.core.files.exists
import com.ehviewer.core.files.openFileDescriptor
import com.ehviewer.core.files.toOkioPath
import com.hippo.ehviewer.BuildConfig
import com.hippo.ehviewer.Settings
import java.io.File
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import okio.Path
import splitties.init.appCtx

private const val LOG_DIR_NAME = "logs"
private const val CRASH_DIR_NAME = "crash"
private const val DAY_MS = 24L * 60 * 60 * 1000
private const val LOG_RETENTION_MS = 7L * DAY_MS

/**
 * 文件日志。
 *
 * 两份落盘：
 * 1. 应用内 `filesDir/logs/hentaiworld-yyyyMMdd.log`（日志开关打开时写入）；
 * 2. 用户在设置里自选的文件夹（SAF 目录树），选了就把同一份内容同步过去，
 *    方便直接用文件管理器把日志发出来。
 *
 * 普通日志（log_enabled）：Logcat / 内存环 / pending / 内部文件 / 外部镜像（SAF 目录）。
 * 关闭后不写这些，并丢弃尚未镜像的缓冲、停掉镜像定时刷新，重新打开也不会补写关闭期间的内容。
 *
 * 崩溃诊断（save_crash_log，独立于 log_enabled）：未捕获异常时写应用内 `crash-<时间>.log`
 * （含设备信息和异常栈；RecentLog 仅在 log_enabled 开启时附上），外部 crash 文件与 OOM hprof
 * 由 CrashHandler 写。SAF 镜像目录按普通日志输出处理：只在 log_enabled 开启时才写镜像。
 */
object AppLog {
    private const val TAG = "AppLog"
    private const val MEMORY_LINES = 500
    private const val MIRROR_DELAY_MS = 700L

    private val lock = Any()
    private val mirrorLock = Any()
    private val dayFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyyMMdd", Locale.US) }
    private val stampFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US) }
    private val timeFormat = ThreadLocal.withInitial { SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US) }
    private val memory = ArrayList<String>(MEMORY_LINES)
    private val pending = StringBuilder()

    /** 已经建好当天文件的目录（同一秒内并发写不会重复建文件）。 */
    private val mirroredDays = HashSet<String>()

    @Volatile
    private var lastFlushAt = 0L

    @Volatile
    private var ready = false

    private val mirrorTimerLock = Any()

    @Volatile
    private var mirrorTimer: ScheduledFuture<*>? = null

    private val writer = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "app-log").apply { isDaemon = true }
    }

    /** 应用内日志目录，永远可用。 */
    val internalDir: File
        get() = File(appCtx.filesDir, LOG_DIR_NAME).apply { if (!exists()) mkdirs() }

    /** 应用内崩溃目录，永远可用。 */
    val backupDir: File
        get() = File(appCtx.filesDir, CRASH_DIR_NAME).apply { if (!exists()) mkdirs() }

    fun install() {
        ready = true
        runCatching {
            writer.execute {
                runCatching {
                    // 过期清理与普通日志开关解耦：只处理已经存在的目录，不调用会 mkdirs 的 getter。
                    // 否则 log_enabled=false、save_crash_log=true 时 files/crash 会无限增长。
                    pruneOldLogs(
                        logsDir = File(appCtx.filesDir, LOG_DIR_NAME),
                        crashDir = File(appCtx.filesDir, CRASH_DIR_NAME),
                    )
                    if (isEnabled()) {
                        internalDir
                        backupDir
                    }
                }
            }
            ensureMirrorTimer()
        }.onFailure { if (isEnabled()) Log.w(TAG, "install failed", it) }
        i("AppLog", "start v${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE}) sdk=${Build.VERSION.SDK_INT} ${Build.MANUFACTURER} ${Build.MODEL}")
    }

    fun isEnabled(): Boolean = runCatching { Settings.logEnabled.value }.getOrDefault(false)

    /** 设置页切换日志开关时立即生效：关闭时丢弃未镜像缓冲并停掉定时刷新。 */
    fun onLoggingEnabledChanged(enabled: Boolean) {
        DeviceLogGate.update(enabled)
        if (!enabled) {
            discardDisabled()
        } else if (ready) {
            ensureMirrorTimer()
        }
    }

    fun i(tag: String, message: String) = write("I", tag, message, null)

    fun w(tag: String, message: String, throwable: Throwable? = null) = write("W", tag, message, throwable)

    fun e(tag: String, message: String, throwable: Throwable? = null) = write("E", tag, message, throwable)

    /**
     * 未捕获异常。
     *
     * 在默认异常处理器里调用，这里必须自己吞掉所有异常，否则会把原始崩溃盖掉。
     */
    fun crash(throwable: Throwable, thread: Thread? = null) {
        runCatching {
            val saveCrashLog = runCatching { Settings.saveCrashLog.value }.getOrDefault(false)
            if (!LogPolicy.crashLogAllowed(saveCrashLog)) return
            val logEnabled = isEnabled()
            val stamp = stampFormat.get()!!.format(Date())
            val text = buildString {
                append("======== Crash ========\n")
                append("TIME=").append(stamp).append('\n')
                append("THREAD=").append(thread?.name ?: Thread.currentThread().name).append('\n')
                append('\n')
                val info = StringWriter()
                runCatching { CrashHandler.collectInfo(info) }
                append(info.toString())
                append("======== CrashInfo ========\n")
                append(throwable.stackTraceToString())
                append('\n')
                if (logEnabled) {
                    // 只读内存快照，不走 recent() 的开关/清理路径，避免读日志失败把崩溃诊断搭进去
                    val recent = runCatching { memorySnapshot(200) }.getOrNull()
                    if (recent != null) {
                        append("======== RecentLog ========\n")
                        append(recent)
                        append('\n')
                    }
                }
            }
            // 应用内崩溃诊断固定落到 files/crash/（backupDir，和普通日志目录分开）
            File(backupDir, "crash-$stamp.log").writeText(text, Charsets.UTF_8)
            // SAF 镜像目录属于普通日志输出：只在 log_enabled 开启时刷新/镜像，崩溃文件本身不受它控制
            if (logEnabled) {
                // 把还在缓冲里的行立刻刷出去，否则崩溃现场最后几行会丢
                runCatching { flushNow() }
                if (mirrorDir() != null) {
                    mirrorFile("crash-$stamp.log", text)
                    appendMirror(text)
                }
            }
        }
    }

    /** 最近 [lines] 行日志，用于设置页里直接查看。 */
    fun recent(lines: Int = 200): String {
        if (!isEnabled()) {
            discardDisabled()
            return ""
        }
        return memorySnapshot(lines)
    }

    /** 只读内存里的最近日志；不读设置、不触发清理，供崩溃诊断安全调用。 */
    private fun memorySnapshot(lines: Int): String = synchronized(lock) {
        val count = lines.coerceIn(1, MEMORY_LINES).coerceAtMost(memory.size)
        if (count == 0) "" else memory.subList(memory.size - count, memory.size).joinToString("\n")
    }

    /** 应用内日志与崩溃诊断占用（KB）；只统计已存在的目录，不为统计创建目录。 */
    fun internalSizeKb(): Long = runCatching {
        listOf(File(appCtx.filesDir, LOG_DIR_NAME), File(appCtx.filesDir, CRASH_DIR_NAME))
            .sumOf { dir -> dir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L } / 1024
    }.getOrDefault(0)

    /** 立即把缓冲内容写到用户选的文件夹。 */
    fun flushNow() {
        if (!isEnabled()) {
            discardDisabled()
            return
        }
        ensureMirrorTimer()
        val text = synchronized(lock) {
            if (pending.isEmpty()) return
            pending.toString().also { pending.setLength(0) }
        }
        appendMirror(text)
    }

    /** 用户换了目录后，把当前完整日志补写一份到新目录。 */
    fun seedMirror() {
        if (!isEnabled()) {
            discardDisabled()
            return
        }
        ensureMirrorTimer()
        synchronized(mirrorLock) {
            runCatching {
                val dir = mirrorDir() ?: return
                val day = today()
                if (day in mirroredDays) return
                val file = dir / fileNameOfDay()
                if (file.exists()) {
                    mirroredDays.add(day)
                    return
                }
                mirrorFile(fileNameOfDay(), header() + recent(2000) + "\n")
                mirroredDays.add(day)
            }.onFailure { if (isEnabled()) Log.w(TAG, "seed mirror failed", it) }
        }
    }

    /** 用户换了目录：忘掉「当天文件已创建」的标记，下次写入重新判断。 */
    fun resetMirrorCache() = synchronized(mirrorLock) { mirroredDays.clear() }

    fun clear() {
        runCatching { internalDir.listFiles()?.forEach { it.delete() } }
        runCatching { backupDir.listFiles()?.forEach { it.delete() } }
        synchronized(lock) {
            memory.clear()
            pending.setLength(0)
        }
        resetMirrorCache()
        i("AppLog", "logs cleared by user")
    }

    /** 用户选中的文件夹（没选时为 null）。 */
    fun mirrorDir(): Path? = runCatching {
        val uri = Settings.logFolderUri.value
        if (uri.isBlank()) return null
        Uri.parse(uri).toOkioPath()
    }.getOrNull()

    fun mirrorName(): String = runCatching { Settings.logFolderName.value }.getOrDefault("")

    fun fileNameOfDay(): String = "hentaiworld-${today()}.log"

    private fun today(): String = dayFormat.get()!!.format(Date())

    private fun write(level: String, tag: String, message: String, throwable: Throwable?) {
        if (!LogPolicy.active(ready, isEnabled())) {
            if (!isEnabled()) discardDisabled()
            return
        }
        val line = buildString {
            append(timeFormat.get()!!.format(Date())).append(' ').append(level).append('/').append(tag).append(": ").append(message)
            if (throwable != null) {
                append('\n')
                append(throwable.stackTraceToString())
            }
        }
        runCatching {
            when (level) {
                "E" -> Log.e(tag, message, throwable)
                "W" -> Log.w(tag, message, throwable)
                else -> Log.i(tag, message)
            }
        }
        synchronized(lock) {
            memory.add(line)
            while (memory.size > MEMORY_LINES) memory.removeAt(0)
            pending.append(line).append('\n')
        }
        ensureMirrorTimer()
        // 落盘放到单独线程，主线程不碰磁盘（否则 StrictMode 会判定为主线程 IO）
        runCatching {
            writer.execute {
                runCatching {
                    if (isEnabled()) {
                        File(internalDir, fileNameOfDay()).appendText("$line\n", Charsets.UTF_8)
                    } else {
                        discardDisabled()
                    }
                }
            }
        }
        scheduleFlush()
    }

    private fun scheduleFlush() {
        if (!isEnabled()) {
            discardDisabled()
            return
        }
        if (runCatching { Settings.logFolderUri.value }.getOrDefault("").isBlank()) return
        val now = System.currentTimeMillis()
        if (now - lastFlushAt < MIRROR_DELAY_MS) return
        lastFlushAt = now
        runCatching { writer.execute { runCatching { flushNow() } } }
    }

    /**
     * 追加到用户目录里的当天日志。
     *
     * 整个流程串行化：选目录时补写的那份和定时刷新的那份如果同时判断「文件还没建」，
     * SAF 会建出 `名字 (1).log` 这样的重复文件。
     */
    private fun appendMirror(text: String) {
        if (!isEnabled()) {
            discardDisabled()
            return
        }
        synchronized(mirrorLock) {
            runCatching {
                val dir = mirrorDir() ?: return
                val day = today()
                val file = dir / fileNameOfDay()
                if (day !in mirroredDays) {
                    if (!file.exists()) {
                        mirrorFile(fileNameOfDay(), header() + text + "\n")
                        mirroredDays.add(day)
                        return
                    }
                    mirroredDays.add(day)
                }
                file.openFileDescriptor("wa").let { fd ->
                    ParcelFileDescriptor.AutoCloseOutputStream(fd).use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    }
                }
            }.onFailure { if (isEnabled()) Log.w(TAG, "mirror write failed", it) }
        }
    }

    private fun ensureMirrorTimer() {
        if (!isEnabled()) {
            discardDisabled()
            return
        }
        synchronized(mirrorTimerLock) {
            val task = mirrorTimer
            if (task == null || task.isCancelled || task.isDone) {
                mirrorTimer = runCatching {
                    writer.scheduleWithFixedDelay(
                        { runCatching { flushNow() } },
                        MIRROR_DELAY_MS,
                        MIRROR_DELAY_MS,
                        TimeUnit.MILLISECONDS,
                    )
                }.getOrNull()
            }
        }
    }

    private fun cancelMirrorTimer() {
        synchronized(mirrorTimerLock) {
            mirrorTimer?.cancel(false)
            mirrorTimer = null
        }
    }

    /** 关闭开关时的即时清理：缓冲/内存/镜像标记全部丢弃，不触发任何落盘或 Logcat。 */
    private fun discardDisabled() {
        synchronized(lock) {
            memory.clear()
            pending.setLength(0)
            lastFlushAt = 0L
        }
        synchronized(mirrorLock) { mirroredDays.clear() }
        cancelMirrorTimer()
    }

    private fun mirrorFile(name: String, text: String) {
        val dir = mirrorDir() ?: return
        with((dir / name).openFileDescriptor("wt")) {
            ParcelFileDescriptor.AutoCloseOutputStream(this).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            }
        }
    }

    private fun header(): String = buildString {
        append("======== HentaiWorld 日志 ========\n")
        append("VERSION=").append(BuildConfig.VERSION_NAME).append('(').append(BuildConfig.VERSION_CODE).append(")\n")
        append("COMMIT=").append(BuildConfig.COMMIT_SHA).append('\n')
        append("ANDROID=").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
        append("DEVICE=").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
        append("ABI=").append(Build.SUPPORTED_ABIS.joinToString()).append('\n')
        append("START=").append(timeFormat.get()!!.format(Date())).append('\n')
        append("================================\n")
    }
}

/**
 * 清理已有日志目录里超过保留期的普通文件，返回实际删除数量。
 *
 * - 不创建目录：目录不存在直接跳过；[File.listFiles] 只读已存在目录；
 * - 保留 `lastModified >= nowMillis - retentionMillis` 的文件（与既有 7 天口径一致，
 *   当前/未来时间点文件不会误删）；
 * - 只删普通文件，不递归进子目录；删除失败不抛异常。
 *
 * 抽成顶层函数便于主机单测覆盖；生产由 [AppLog.install] 在写线程里无论日志/崩溃开关
 * 都调用，覆盖 `files/logs` 与 `files/crash` 两处已有目录。
 */
internal fun pruneOldLogs(
    logsDir: File,
    crashDir: File,
    nowMillis: Long = System.currentTimeMillis(),
    retentionMillis: Long = LOG_RETENTION_MS,
): Int {
    val deadline = nowMillis - retentionMillis
    var deleted = 0
    listOf(logsDir, crashDir).forEach { dir ->
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < deadline && runCatching { file.delete() }.getOrDefault(false)) {
                deleted++
            }
        }
    }
    return deleted
}
