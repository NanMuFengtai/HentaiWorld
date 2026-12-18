package com.hippo.ehviewer.sync

import com.ehviewer.core.database.model.ProgressInfo
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.picacg.PicacgId
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.jm.JmHistory
import com.hippo.ehviewer.jm.JmProgressUpdate
import com.hippo.ehviewer.nhentai.NhentaiHistory
import com.hippo.ehviewer.nhentai.NhentaiProgressUpdate
import com.hippo.ehviewer.picacg.PicacgHistory
import com.hippo.ehviewer.picacg.PicacgProgressUpdate
import com.hippo.ehviewer.progress.ProgressStore
import kotlinx.serialization.json.JsonObject

/**
 * WebDAV 同步 PROGRESS 与本地续读口径的桥（12-18 清单 ③）。
 *
 * 同步键仍是 `site:gid`（Room 主键），但本地续读优先读 [ProgressStore]（以及
 * nhentai/哔咔/禁漫的 history JSON 兜底）。所以：
 * - 快照：Room PROGRESS 打底，再用 ProgressStore 中已有 GALLERIES 行的条目覆盖（带 total/chapter）；
 * - 应用远端：写 Room 同时写 ProgressStore + 对应源历史，详情页立刻按同一页续读；
 * - 删除墓碑：Room 删除、ProgressStore 移除、历史条目页码清零（历史条目本身保留）。
 * 旧远端 payload 只有 `page`，解析时 total/chapter 缺省，写 ProgressStore 时保留本地上次值。
 */
internal object SyncProgressMirror {
    /** 一次同步里先收集各源 history 变更，结束后每源只落一次盘。 */
    sealed interface HistoryOp {
        data class NhentaiProgress(val id: Long, val page: Int, val pages: Int) : HistoryOp
        data class NhentaiClear(val id: Long) : HistoryOp
        data class JmProgress(val albumId: Long, val page: Int, val chapterId: Long?) : HistoryOp
        data class JmClear(val albumId: Long) : HistoryOp
        data class PicacgProgress(val id: String, val chapter: String?, val page: Int) : HistoryOp
        data class PicacgClear(val ids: Set<String>) : HistoryOp
    }

    data class Entry(val page: Int, val total: Int = 0, val chapter: String? = null) {
        fun payload(): Map<String, Any?> = buildMap {
            put("page", page)
            if (total > 0) put("total", total)
            if (!chapter.isNullOrBlank()) put("chapter", chapter)
        }
    }

    /** 纯映射：ProgressStore 的 `site:id` → sync 主键用的数值 gid；非法返回 null。 */
    internal fun gidOf(site: String, id: String): Long? {
        if (site !in SiteKey.all) return null
        val gid = when (site) {
            SiteKey.PICACG -> runCatching { PicacgId.toLongGid(id) }.getOrNull()
            else -> id.toLongOrNull()
        } ?: return null
        return gid.takeIf { it > 0 }
    }

    internal fun parsePayload(payload: JsonObject?): Entry = Entry(
        page = payload.longOf("page").toInt().coerceAtLeast(0),
        total = payload.longOf("total").toInt().coerceAtLeast(0),
        chapter = payload.stringOf("chapter")?.takeIf { it.isNotBlank() },
    )

    /**
     * 纯合并：Room 行打底，ProgressStore 覆盖同键条目（并带出 total/chapter）；
     * 只保留 GALLERIES 里真实存在的 (site,gid)（PROGRESS 有外键，否则远端 apply 也会跳过）。
     */
    internal fun mergeSnapshot(
        roomRows: List<ProgressInfo>,
        unified: Map<String, ProgressStore.Entry>,
        galleryKeys: Set<Pair<String, Long>>,
    ): Map<Pair<String, Long>, Entry> {
        val result = LinkedHashMap<Pair<String, Long>, Entry>()
        roomRows.forEach { row ->
            if (SiteKey.isValid(row.site) && row.gid > 0 && (row.site to row.gid) in galleryKeys) {
                result[row.site to row.gid] = Entry(row.page)
            }
        }
        unified.forEach { (key, entry) ->
            val sep = key.indexOf(':')
            if (sep <= 0 || sep >= key.lastIndex) return@forEach
            val site = key.substring(0, sep)
            val id = key.substring(sep + 1)
            if (!SiteKey.isValid(site)) return@forEach
            val gid = gidOf(site, id) ?: return@forEach
            if ((site to gid) !in galleryKeys) return@forEach
            result[site to gid] = Entry(entry.page.coerceAtLeast(0), entry.total, entry.chapter)
        }
        return result
    }

    suspend fun progressSnapshot(): Map<Pair<String, Long>, Entry> {
        val roomRows = EhDB.syncProgressRows()
        val unified = ProgressStore.snapshot()
        val candidates = LinkedHashSet<Pair<String, Long>>()
        roomRows.forEach { row -> if (SiteKey.isValid(row.site) && row.gid > 0) candidates += row.site to row.gid }
        unified.keys.forEach { key ->
            val sep = key.indexOf(':')
            if (sep <= 0 || sep >= key.lastIndex) return@forEach
            val site = key.substring(0, sep)
            val gid = gidOf(site, key.substring(sep + 1)) ?: return@forEach
            candidates += site to gid
        }
        val existing = HashSet<Pair<String, Long>>()
        candidates.groupBy({ it.first }, { it.second }).forEach { (site, gids) ->
            EhDB.syncGalleryExistingGids(site, gids).forEach { existing += site to it }
        }
        return mergeSnapshot(roomRows, unified, existing)
    }

    /**
     * 哔咔的完整 id：优先 GALLERIES.GID_TEXT；旧同步数据没带 gidText 时，按 60 bit 前缀
     * 去已有 ProgressStore / PicacgHistory 里找 24 位完整 id，找不到返回 null（别拿 15 位
     * 前缀当 key 写进去，详情页按完整 id 读不到）。
     */
    internal fun resolvePicacgId(gid: Long, gidText: String?, knownIds: Collection<String>): String? {
        val exact = gidText?.trim()?.takeIf { it.isNotEmpty() }
        if (exact != null) return exact
        val prefix = PicacgId.prefixOf(gid).lowercase()
        return knownIds.asSequence()
            .map { it.trim() }
            .filter { it.length == PicacgId.FULL_HEX_LENGTH && it.lowercase().startsWith(prefix) }
            .distinct()
            .firstOrNull()
    }

    private fun picacgKnownIds(): Set<String> {
        val ids = LinkedHashSet<String>()
        ProgressStore.snapshot().keys.forEach { key ->
            if (key.startsWith("${SiteKey.PICACG}:")) {
                ids += key.substring(SiteKey.PICACG.length + 1)
            }
        }
        PicacgHistory.entries.value.forEach { ids += it.id }
        return ids
    }

    private suspend fun unifiedId(site: String, gid: Long): String? = if (site == SiteKey.PICACG) {
        resolvePicacgId(gid, EhDB.gidTextOf(site, gid), picacgKnownIds())
    } else {
        gid.toString()
    }

    suspend fun applyLive(site: String, gid: Long, payload: JsonObject?): HistoryOp? {
        val entry = parsePayload(payload)
        EhDB.syncPutProgress(site, gid, entry.page)
        val id = unifiedId(site, gid) ?: return null
        ProgressStore.set(site, id, entry.page, entry.total, entry.chapter)
        return when (site) {
            SiteKey.NHENTAI -> HistoryOp.NhentaiProgress(gid, entry.page, entry.total)
            SiteKey.JM -> HistoryOp.JmProgress(gid, entry.page, entry.chapter?.toLongOrNull())
            SiteKey.PICACG -> HistoryOp.PicacgProgress(id, entry.chapter, entry.page)
            else -> null
        }
    }

    suspend fun applyDelete(site: String, gid: Long): HistoryOp? {
        EhDB.syncDeleteProgress(site, gid)
        if (site == SiteKey.PICACG) {
            val prefix = PicacgId.prefixOf(gid).lowercase()
            val ids = LinkedHashSet<String>()
            ids += prefix
            EhDB.gidTextOf(site, gid)?.takeIf { it.isNotBlank() }?.let(ids::add)
            ProgressStore.snapshot().keys.forEach { key ->
                if (key.startsWith("${SiteKey.PICACG}:")) {
                    val id = key.substring(SiteKey.PICACG.length + 1)
                    if (id.lowercase().startsWith(prefix)) ids += id
                }
            }
            PicacgHistory.entries.value.forEach { entry ->
                if (entry.id.lowercase().startsWith(prefix)) ids += entry.id
            }
            ids.forEach { ProgressStore.remove(site, it) }
            return HistoryOp.PicacgClear(ids)
        }
        val id = gid.toString()
        ProgressStore.remove(site, id)
        return when (site) {
            SiteKey.NHENTAI -> HistoryOp.NhentaiClear(gid)
            SiteKey.JM -> HistoryOp.JmClear(gid)
            else -> null
        }
    }

    /** 一次同步收集到的各源 history 变更：每源合并后只加载/落盘一次。 */
    suspend fun applyHistoryOps(ops: List<HistoryOp>) {
        if (ops.isEmpty()) return
        val nhentaiUpdates = LinkedHashMap<Long, NhentaiProgressUpdate>()
        val nhentaiClears = LinkedHashSet<Long>()
        val jmUpdates = LinkedHashMap<Long, JmProgressUpdate>()
        val jmClears = LinkedHashSet<Long>()
        val picacgUpdates = LinkedHashMap<String, PicacgProgressUpdate>()
        val picacgClears = LinkedHashSet<String>()
        for (op in ops) {
            when (op) {
                is HistoryOp.NhentaiProgress -> nhentaiUpdates[op.id] = NhentaiProgressUpdate(op.page, op.pages)
                is HistoryOp.NhentaiClear -> nhentaiClears += op.id
                is HistoryOp.JmProgress -> jmUpdates[op.albumId] = JmProgressUpdate(op.page, op.chapterId)
                is HistoryOp.JmClear -> jmClears += op.albumId
                is HistoryOp.PicacgProgress -> picacgUpdates[op.id] = PicacgProgressUpdate(op.chapter, op.page)
                is HistoryOp.PicacgClear -> picacgClears += op.ids
            }
        }
        if (nhentaiUpdates.isNotEmpty() || nhentaiClears.isNotEmpty()) {
            NhentaiHistory.applyProgressBatch(nhentaiUpdates, nhentaiClears)
        }
        if (jmUpdates.isNotEmpty() || jmClears.isNotEmpty()) {
            JmHistory.applyProgressBatch(jmUpdates, jmClears)
        }
        if (picacgUpdates.isNotEmpty() || picacgClears.isNotEmpty()) {
            PicacgHistory.applyProgressBatch(picacgUpdates, picacgClears)
        }
    }
}
