package com.hippo.ehviewer.favorites

import com.hippo.ehviewer.util.AppLog
import com.hippo.ehviewer.util.AtomicFiles
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import splitties.init.appCtx

private const val TAG = "FavoriteHidden"
private const val HEADER = "#HW-FAVORITE-HIDDEN\t1"

/** 被本地隐藏的收藏键（按站点 + 数字 gid，与 `LOCAL_FAVORITES` 主键一致）。 */
data class FavoriteKey(
    val site: String,
    val gid: Long,
)

/** 一次隐藏标记写入的结果；区分「确实改写了文件」与「原本已是目标状态」，供失败回滚判断。 */
internal enum class MarkerChange {
    CHANGED,
    UNCHANGED,
    FAILED,
}

/**
 * 「移除本地收藏但保留站内」的隐藏标记文件。
 *
 * 独立于 `eh.db` 的原子文本文件（`files/favorites/hidden.tsv`）：
 * - 不进 Room schema，升级不需要 DB 迁移，也不会碰坏其它收藏/历史数据；
 * - 每行 `site<TAB>gid`，头部带格式版本；写入走 [AtomicFiles]（临时文件 + 原子替换），
 *   失败时保持旧文件和内存集合都不变；
 * - 加载发现损坏（头/行/编码不对）时，把原文件隔离为 `<name>.corrupt-<时间戳>` 并记录日志，
 *   随后按空集合运行；若隔离失败则暂停写入以保留现场，读取不抛异常、不阻塞收藏页；
 * - 现有 DB 导出/导入只处理 `eh.db`，不包含本文件的隐藏标记（备份/恢复范围外）。
 */
internal class FavoriteHiddenStore(
    private val file: File,
    private val writeText: (File, String) -> Boolean = { target, text -> AtomicFiles.writeText(target, text) },
    private val now: () -> Long = System::currentTimeMillis,
    private val log: (String, Throwable?) -> Unit = { message, error -> AppLog.w(TAG, message, error) },
) {
    private val mutex = Mutex()
    private var loaded = false
    private var writeBlocked = false
    private val hidden = HashSet<FavoriteKey>()

    suspend fun isHidden(site: String, gid: Long): Boolean = mutex.withLock {
        loadLocked()
        FavoriteKey(site, gid) in hidden
    }

    suspend fun snapshot(): Set<FavoriteKey> = mutex.withLock {
        loadLocked()
        hidden.toSet()
    }

    suspend fun markHidden(site: String, gid: Long): MarkerChange = mutex.withLock {
        loadLocked()
        val key = FavoriteKey(site, gid)
        if (!valid(key)) {
            log("收藏隐藏标记键无效 site=$site gid=$gid", null)
            return@withLock MarkerChange.FAILED
        }
        if (key in hidden) return@withLock MarkerChange.UNCHANGED
        if (!canWriteLocked()) return@withLock MarkerChange.FAILED
        val next = hidden + key
        if (!persistLocked(next, "写入隐藏标记失败 site=$site gid=$gid")) return@withLock MarkerChange.FAILED
        hidden.add(key)
        MarkerChange.CHANGED
    }

    suspend fun clearHidden(site: String, gid: Long): MarkerChange = mutex.withLock {
        loadLocked()
        val key = FavoriteKey(site, gid)
        if (!valid(key)) {
            log("收藏隐藏标记键无效 site=$site gid=$gid", null)
            return@withLock MarkerChange.FAILED
        }
        if (key !in hidden) return@withLock MarkerChange.UNCHANGED
        if (!canWriteLocked()) return@withLock MarkerChange.FAILED
        val next = hidden - key
        if (!persistLocked(next, "清除隐藏标记失败 site=$site gid=$gid")) return@withLock MarkerChange.FAILED
        hidden.remove(key)
        MarkerChange.CHANGED
    }

    private fun loadLocked() {
        if (loaded) return
        loaded = true
        if (!file.exists()) return
        if (!file.isFile) {
            writeBlocked = true
            log("收藏隐藏标记路径不是普通文件，暂停写入：${file.name}", null)
            return
        }
        val parsed = runCatching { parse(file.readLines(Charsets.UTF_8)) }.getOrNull()
        if (parsed != null) {
            hidden.addAll(parsed)
            return
        }
        val backup = quarantineLocked()
        if (backup == null) {
            writeBlocked = true
            log("收藏隐藏标记文件损坏且无法隔离，暂停写入以保留现场：${file.name}", null)
        } else {
            log("收藏隐藏标记文件损坏，已隔离为 ${backup.name}，按空集合继续", null)
        }
    }

    /** 隔离损坏文件；只有原文件已安全改名或复制到备份后才算成功。 */
    private fun quarantineLocked(): File? {
        if (!file.exists()) return null
        val parent = file.parentFile
        val stamp = now()
        var target = File(parent, "${file.name}.corrupt-$stamp")
        var suffix = 1
        while (target.exists()) {
            target = File(parent, "${file.name}.corrupt-$stamp-${suffix++}")
        }
        val renamed = runCatching { file.renameTo(target) }.getOrDefault(false)
        if (renamed) return target
        val copied = runCatching {
            parent?.mkdirs()
            file.copyTo(target, overwrite = false)
            true
        }.getOrDefault(false)
        if (!copied) return null
        // 备份已经落盘；原文件删不掉也不影响证据留存，后续原子替换会覆盖它
        runCatching { file.delete() }
        return target
    }

    private fun canWriteLocked(): Boolean {
        if (!writeBlocked) return true
        val backup = quarantineLocked()
        if (backup == null) return false
        writeBlocked = false
        log("已隔离损坏的收藏隐藏标记文件 ${backup.name}，恢复写入", null)
        return true
    }

    private fun persistLocked(values: Set<FavoriteKey>, failureMessage: String): Boolean {
        val ok = runCatching { writeText(file, serialize(values)) }.getOrDefault(false)
        if (!ok) log(failureMessage, null)
        return ok
    }

    private fun parse(lines: List<String>): Set<FavoriteKey>? {
        if (lines.firstOrNull() != HEADER) return null
        val result = LinkedHashSet<FavoriteKey>()
        for (line in lines.drop(1)) {
            if (line.isEmpty()) continue
            val parts = line.split('\t')
            if (parts.size != 2) return null
            val key = FavoriteKey(parts[0], parts[1].toLongOrNull() ?: return null)
            if (!valid(key)) return null
            result.add(key)
        }
        return result
    }

    private fun serialize(values: Set<FavoriteKey>): String = buildString {
        append(HEADER).append('\n')
        values.sortedWith(compareBy<FavoriteKey>({ it.site }, { it.gid })).forEach { key ->
            append(key.site).append('\t').append(key.gid).append('\n')
        }
    }

    private fun valid(key: FavoriteKey): Boolean = key.site.isNotBlank() &&
        key.gid >= 0 &&
        key.site.none { it == '\t' || it == '\n' || it == '\r' }
}

/**
 * 生产隐藏标记入口：文件固定为 `files/favorites/hidden.tsv`。
 *
 * 测试可通过 [useStoreForTest] 绑定临时文件仓储；生产恒为 null。
 */
internal object FavoriteHiddenMarks {
    private val defaultStore: FavoriteHiddenStore by lazy {
        FavoriteHiddenStore(File(appCtx.filesDir, "favorites/hidden.tsv"))
    }

    @Volatile
    private var storeForTest: FavoriteHiddenStore? = null

    internal fun useStoreForTest(store: FavoriteHiddenStore?) {
        storeForTest = store
    }

    internal fun currentStore(): FavoriteHiddenStore = storeForTest ?: defaultStore

    suspend fun isHidden(site: String, gid: Long): Boolean = currentStore().isHidden(site, gid)

    suspend fun hiddenKeys(): Set<FavoriteKey> = currentStore().snapshot()

    suspend fun markHidden(site: String, gid: Long): MarkerChange = currentStore().markHidden(site, gid)

    suspend fun clearHidden(site: String, gid: Long): MarkerChange = currentStore().clearHidden(site, gid)

    /**
     * 用户明确收藏（或站内收藏镜像成功）时清掉隐藏标记；写失败只记日志，不阻止本地收藏写入。
     * 返回结果供单测与调用方判断。
     */
    suspend fun clearForExplicitFavorite(site: String, gid: Long): MarkerChange {
        val result = currentStore().clearHidden(site, gid)
        if (result == MarkerChange.FAILED) {
            AppLog.w(TAG, "清除收藏隐藏标记失败 site=$site gid=$gid")
        }
        return result
    }
}
