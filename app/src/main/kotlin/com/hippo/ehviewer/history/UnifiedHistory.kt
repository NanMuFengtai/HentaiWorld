package com.hippo.ehviewer.history

import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.picacg.PicacgId
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.jm.JmApi
import com.hippo.ehviewer.jm.JmHistory
import com.hippo.ehviewer.jm.JmHistoryEntry
import com.hippo.ehviewer.nhentai.NhentaiCdn
import com.hippo.ehviewer.nhentai.NhentaiHistory
import com.hippo.ehviewer.nhentai.NhentaiHistoryEntry
import com.hippo.ehviewer.picacg.PicacgHistory
import com.hippo.ehviewer.picacg.PicacgHistoryEntry
import com.hippo.ehviewer.progress.ProgressStore
import com.hippo.ehviewer.util.AppLog
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import splitties.init.appCtx

private const val TAG = "UnifiedHistory"

/**
 * 统一历史条目：五源的阅读记录在 UI 上合成一张列表，每行带上它来自哪个源。
 *
 * **只读聚合**：所有源都读它自己原本那份存储（E 站 `HISTORY` 表、另外三家各自的
 * `history.json`），不搬家、不改表、不做迁移。老数据一个字节都不动，这一层只负责
 * 「读出来、拼一起、排好序、分好页」。
 *
 * 字段口径：
 * - [source] 用 [SiteKey] 的字符串（`eh` / `nhentai` / `jm` / `picacg`），跨端稳定；
 * - [siteIndex] 是 app 里的 [Sites] 常量，UI 切源/回详情用它；
 * - [galleryId] 是**原样可回详情**的 id 文本：E 站 / nhentai / 禁漫是数字串，
 *   哔咔是 24 位十六进制 ObjectId 原文（它的 `GID` 只存前 15 位，反推不回来）；
 * - [gid] 是数据库 `(SITE, GID)` 口径的值，哔咔是 id 前 15 位转成的 Long，
 *   拿不到就是 0（UI 别拿它当唯一键）；
 * - [page] 是**已读到第几页（0 基）**，没有进度记录就是 0；[total] 未知就是 0。
 */
data class UnifiedHistoryEntry(
    val source: String,
    val siteIndex: Int,
    val galleryId: String,
    val gid: Long,
    val title: String,
    val page: Int = 0,
    val total: Int = 0,
    val updatedAt: Long = 0,
    val coverUrl: String? = null,
    /** E 站的缩略图 key（不是 URL）：UI 用 `keyToUrl` 拼，别直接当 URL 用。 */
    val thumbKey: String? = null,
    val token: String? = null,
    val chapterId: String? = null,
    /** 是否有阅读进度（E/漫游进度行存在，或 JSON 历史记到了第 1 页之后）。 */
    val hasProgress: Boolean = false,
    /** 多话本的章节序号（第几话）；没有章节信息时为 null。 */
    val chapterNumber: Int? = null,
) {
    /** 去重键：同一个源里同一个 id 只能留一条。 */
    val key: String get() = "$source:$galleryId"
}

/** 一个能吐出历史条目的源。夹具可以塞任意实现，生产用下面四个。 */
interface UnifiedHistorySource {
    val source: String

    /** 最多取最近 [limit] 条，按时间倒序。 */
    suspend fun entries(limit: Int): List<UnifiedHistoryEntry>
}

/**
 * E 站历史的读取 SQL。
 *
 * 放常量是为了让 hostTest 能用**同一条 SQL** 在真实 SQLite 夹具上核对——Room 的
 * `@Query` 在 JVM 单测里跑不起来，但 SQL 与映射是同一份，验的东西才作数。
 */
internal const val EH_HISTORY_SQL: String = """
    SELECT H.SITE AS SITE,
           H.GID AS GID,
           H.TIME AS TIME,
           IFNULL(P.PAGE, 0) AS PAGE,
           IFNULL(G.PAGES, 0) AS PAGES,
           G.TITLE AS TITLE,
           G.TOKEN AS TOKEN,
            G.THUMB AS THUMB,
            G.GID_TEXT AS GID_TEXT,
            CASE WHEN P.PAGE IS NOT NULL THEN 1 ELSE 0 END AS HAS_PROGRESS
    FROM HISTORY H
    JOIN GALLERIES G ON G.SITE = H.SITE AND G.GID = H.GID
    LEFT JOIN PROGRESS P ON P.SITE = H.SITE AND P.GID = H.GID
    ORDER BY H.TIME DESC, H.SITE ASC, H.GID DESC
    LIMIT ?
"""

/** [EH_HISTORY_SQL] 的一行。 */
data class UnifiedHistoryRow(
    val site: String,
    val gid: Long,
    val time: Long,
    val page: Int,
    val pages: Int,
    val title: String?,
    val token: String?,
    val thumb: String?,
    val gidText: String?,
    val hasProgress: Boolean = false,
)

/** 行 → 统一条目。[gallery] 留作扩展位：以后要从 GALLERIES 拿更多字段时不用改签名。 */
internal fun ehHistoryEntry(row: UnifiedHistoryRow): UnifiedHistoryEntry {
    // E 站的 THUMB 是图片 key 不是完整 URL：单独给 key，UI 用 keyToUrl 拼；
    // hitomi / 绅士漫画写入的是完整封面 URL（hitomi 还需要 Referer，UI 按来源补头）。
    val thumb = row.thumb?.trim()?.takeIf { it.isNotEmpty() }
    val fullUrl = thumb?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    return UnifiedHistoryEntry(
        source = row.site,
        siteIndex = siteIndexOf(row.site),
        galleryId = row.gidText ?: row.gid.toString(),
        gid = row.gid,
        title = row.title.orEmpty(),
        page = row.page.coerceAtLeast(0),
        total = row.pages.coerceAtLeast(0),
        updatedAt = row.time,
        coverUrl = fullUrl,
        thumbKey = thumb?.takeIf { fullUrl == null },
        token = row.token,
        hasProgress = row.hasProgress,
    )
}

internal fun nhentaiCoverUrl(thumbnail: String?): String? {
    val path = thumbnail?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (path.startsWith("https://") || path.startsWith("http://")) path else NhentaiCdn.thumb(path)
}

internal fun jmCoverUrl(albumId: Long): String? = JmApi.coverCandidates(albumId).firstOrNull()

internal fun nhentaiHistoryEntry(entry: NhentaiHistoryEntry): UnifiedHistoryEntry = UnifiedHistoryEntry(
    source = SiteKey.NHENTAI,
    siteIndex = Sites.NHENTAI,
    galleryId = entry.id.toString(),
    gid = entry.id,
    title = entry.title,
    page = entry.lastPage.coerceAtLeast(0),
    total = entry.pages.coerceAtLeast(0),
    updatedAt = entry.timestamp,
    coverUrl = nhentaiCoverUrl(entry.thumbnail),
    hasProgress = entry.lastPage > 0,
)

internal fun jmHistoryEntry(entry: JmHistoryEntry): UnifiedHistoryEntry = UnifiedHistoryEntry(
    source = SiteKey.JM,
    siteIndex = Sites.JM,
    galleryId = entry.albumId.toString(),
    gid = entry.albumId,
    title = entry.title,
    page = entry.lastPage.coerceAtLeast(0),
    total = entry.pages.coerceAtLeast(0),
    updatedAt = entry.timestamp,
    chapterId = entry.chapterId.takeIf { it > 0 }?.toString(),
    coverUrl = jmCoverUrl(entry.albumId),
    hasProgress = entry.lastPage > 0,
    chapterNumber = entry.chapterSort.takeIf { entry.chapters > 1 && it > 0 },
)

internal fun picacgHistoryEntry(entry: PicacgHistoryEntry): UnifiedHistoryEntry = UnifiedHistoryEntry(
    source = SiteKey.PICACG,
    siteIndex = Sites.PICACG,
    galleryId = entry.id,
    gid = runCatching { PicacgId.toLongGid(entry.id) }.getOrDefault(0L),
    title = entry.title,
    page = entry.lastPage.coerceAtLeast(0),
    total = entry.pages.coerceAtLeast(0),
    updatedAt = entry.timestamp,
    chapterId = entry.chapter.takeIf { it.isNotBlank() },
    hasProgress = entry.lastPage > 0,
    chapterNumber = entry.chapter.toIntOrNull()?.takeIf { it > 1 },
)

/** [SiteKey] → app 的源序号。移到了 [Sites.indexOf]，两处聚合共用一份。 */
internal fun siteIndexOf(source: String): Int = Sites.indexOf(source)

/**
 * 合并 + 去重 + 过滤 + 排序 + 分页（纯函数）。
 *
 * 规则：
 * - [sources] 为 null 表示全要；给集合就只留这些源（集合里出现不存在的源不算错，直接少几条）；
 * - 去重按 [UnifiedHistoryEntry.key]，同一条留 [UnifiedHistoryEntry.updatedAt] 最大的那条
 *   （同一本可能被记过多次，例如 nhentai 打开详情和翻页各写一次）；
 * - 排序按 `updatedAt` 倒序；时间一样时用 `key` 兜底，保证**分页稳定**
 *   （不稳定排序会让第二页重复/漏条，这个坑在合并列表上一定会踩）；
 * - 分页在排序之后做，`offset` 超出长度返回空列表，不抛。
 */
internal fun mergeHistory(
    entries: List<UnifiedHistoryEntry>,
    sources: Set<String>?,
    offset: Int,
    limit: Int,
    keyword: String = "",
): List<UnifiedHistoryEntry> {
    val filtered = if (sources == null) entries else entries.filter { it.source in sources }
    val latest = LinkedHashMap<String, UnifiedHistoryEntry>(filtered.size)
    filtered.forEach { entry ->
        val existing = latest[entry.key]
        if (existing == null || entry.updatedAt > existing.updatedAt) latest[entry.key] = entry
    }
    val tokens = historyKeywordTokens(keyword)
    val matched = if (tokens.isEmpty()) latest.values else latest.values.filter { historyMatchesKeyword(it, tokens) }
    val sorted = matched.sortedWith(
        compareByDescending<UnifiedHistoryEntry> { it.updatedAt }.thenBy { it.key },
    )
    if (limit <= 0) return emptyList()
    return sorted.drop(offset.coerceAtLeast(0)).take(limit)
}

private val HISTORY_KEYWORD_SPLIT = Regex("""\s+""")

internal fun historyKeywordTokens(keyword: String): List<String> = keyword.trim().split(HISTORY_KEYWORD_SPLIT).filter { it.isNotEmpty() }

/**
 * 统一历史的关键词匹配：标题包含全部词（大小写不敏感，多词 AND），或 galleryId
 * 与某个词相等（哔咔是 24 位 ObjectId，其余源是数字 id）。
 *
 * 与 E 站旧 FTS 的差别：不搜标签/作者（统一条目里没有这些字段）。
 */
internal fun historyMatchesKeyword(entry: UnifiedHistoryEntry, tokens: List<String>): Boolean = tokens.all { token ->
    entry.title.contains(token, ignoreCase = true) || entry.galleryId.equals(token, ignoreCase = true)
}

/** 过滤 + 去重之后的总条数（分页总数用）。 */
internal fun historyCount(entries: List<UnifiedHistoryEntry>, sources: Set<String>?): Int {
    val filtered = if (sources == null) entries else entries.filter { it.source in sources }
    return filtered.map { it.key }.toSet().size
}

/**
 * 统一历史（只读）。
 *
 * 每源的读取都是独立的，一个源读失败（文件坏了、JSON 格式不对）只会少那几条，
 * **不会把整张列表拖崩**——合并页是用户的主入口，它不能因为一个源的历史文件写坏就白屏。
 */
object UnifiedHistory {
    /** 每个源默认最多取这么远。超过这个量的历史在合并页里也翻不到，属于合理上限。 */
    const val MAX_PER_SOURCE = 500

    /**
     * 没有自己历史存储、只有阅读进度的源。
     *
     * hitomi / 绅士漫画没有账号体系也没有本地历史文件，读到第几页只落在 `PROGRESS`；
     * 阅读器现在翻页会补写 `HISTORY`，这里兜的是「这一版之前就读过」的那批老记录。
     */
    private val PROGRESS_ONLY_SOURCES = setOf(SiteKey.HITOMI, SiteKey.HTMANGA)

    private val ALL_SOURCES = setOf(
        SiteKey.EH,
        SiteKey.NHENTAI,
        SiteKey.HITOMI,
        SiteKey.HTMANGA,
        SiteKey.PICACG,
        SiteKey.JM,
    )

    /** 清空标记文件只在真正调用清空/回填时才触碰 appCtx，主机单测可直接测纯函数。 */
    private val clearMarks by lazy {
        HistoryClearMarks(File(appCtx.filesDir, "history/clear-marks.tsv"))
    }

    /**
     * 用统一进度表给上面这些源补 `HISTORY` 行（幂等）。
     *
     * 时间用进度表自己记的 `updatedAt`，所以重复调用不会把老记录顶到最前面；
     * 库里有这本的元数据才写（`HISTORY` 与 `GALLERIES` 是 JOIN 关系，缺元数据写了也看不见）。
     * 任何一条失败只跳过它自己，不能让历史页打不开。
     */
    suspend fun backfillProgressHistory() = withContext(Dispatchers.IO) {
        for ((key, entry) in ProgressStore.snapshot()) {
            val site = key.substringBefore(':')
            if (site !in PROGRESS_ONLY_SOURCES) continue
            val gid = key.substringAfter(':', "").toLongOrNull() ?: continue
            try {
                // 用户在历史页清空过这个源：清空前已有的进度不再回填历史（进度本身保留在 ProgressStore）。
                if (!clearMarks.shouldBackfill(site, entry.updatedAt)) continue
                if (!EhDB.syncGalleryExists(site, gid)) continue
                EhDB.syncPutHistory(site, gid, entry.updatedAt.takeIf { it > 0 } ?: System.currentTimeMillis())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                AppLog.w(TAG, "补历史失败 $key", e)
            }
        }
    }

    /**
     * 最近的历史，按时间倒序。
     *
     * [sources] 给 `SiteKey` 字符串集合做过滤，null 表示全部。
     * 每个源先取 `offset + limit` 条再合并，保证跨源分页不丢条目。
     */
    suspend fun recent(
        offset: Int,
        limit: Int,
        sources: Set<String>? = null,
    ): List<UnifiedHistoryEntry> = recentFrom(defaultSources(), offset, limit, sources)

    /**
     * 跨源关键词搜索 + 来源过滤 + 分页（标题词 AND / 来源 galleryId 精确匹配）。
     * 关键词为空等价于 [recent][UnifiedHistory.recent]。
     */
    suspend fun search(
        keyword: String,
        offset: Int = 0,
        limit: Int,
        sources: Set<String>? = null,
    ): List<UnifiedHistoryEntry> = searchFrom(defaultSources(), keyword, offset, limit, sources)

    /** 去重后的总条数。 */
    suspend fun count(sources: Set<String>? = null): Int = countFrom(defaultSources(), sources)

    /**
     * 按来源清空历史（#28 只清当前来源）：同时清掉 Room `HISTORY` 里该来源的行和
     * nhentai/禁漫/哔咔各自的 JSON 历史；其它来源、阅读进度、收藏、下载、搜索历史都不动。
     * 失败抛异常（例如 JSON 原子写盘失败），不会静默假装清空成功。
     */
    suspend fun clear(source: String) = clearSources(setOf(source))

    /** 清空全部来源的历史；同样只删历史，不删进度/收藏/下载/搜索历史。 */
    suspend fun clearAll() = clearSources(null)

    private suspend fun clearSources(sources: Set<String>?) = withContext(Dispatchers.IO) {
        val targets = sources?.toSet() ?: ALL_SOURCES
        if (targets.isEmpty()) return@withContext
        // 先写清空标记再删历史：写标记失败就直接抛，历史保持原样。hitomi/绅士漫画否则会被
        // backfillProgressHistory 从旧进度里重新补回来（进度按 #28 要求不清）。
        val progressOnly = targets.filter { it in PROGRESS_ONLY_SOURCES }
        if (progressOnly.isNotEmpty()) {
            clearMarks.markCleared(progressOnly, System.currentTimeMillis())
        }
        if (sources == null) {
            EhDB.clearHistoryRows()
        } else {
            targets.forEach { site -> EhDB.clearHistoryRows(site) }
        }
        if (sources == null || SiteKey.NHENTAI in targets) NhentaiHistory.clearAll()
        if (sources == null || SiteKey.JM in targets) JmHistory.clearAll()
        if (sources == null || SiteKey.PICACG in targets) PicacgHistory.clearAll()
    }

    internal suspend fun recentFrom(
        providers: List<UnifiedHistorySource>,
        offset: Int,
        limit: Int,
        sources: Set<String>? = null,
    ): List<UnifiedHistoryEntry> {
        if (limit <= 0) return emptyList()
        val want = (offset.coerceAtLeast(0) + limit).coerceAtMost(MAX_PER_SOURCE)
        // 按来源筛选时不能只向 provider 要 want 条：E 站 Room 的 HISTORY 混放多个来源，
        // 最新 want 条可能全是别的源，目标来源会整段缺席。筛选时按单源上限取足再过滤。
        val fetchLimit = if (sources == null) want else MAX_PER_SOURCE
        val all = collectEntries(providers, fetchLimit)
        return mergeHistory(all, sources, offset, limit)
    }

    internal suspend fun searchFrom(
        providers: List<UnifiedHistorySource>,
        keyword: String,
        offset: Int,
        limit: Int,
        sources: Set<String>? = null,
    ): List<UnifiedHistoryEntry> {
        if (limit <= 0) return emptyList()
        val all = collectEntries(providers, MAX_PER_SOURCE)
        return mergeHistory(all, sources, offset, limit, keyword)
    }

    internal suspend fun countFrom(
        providers: List<UnifiedHistorySource>,
        sources: Set<String>? = null,
    ): Int {
        val all = collectEntries(providers, MAX_PER_SOURCE)
        return historyCount(all, sources)
    }

    /**
     * 不按 provider.source 预筛：EhHistorySource 承载的是 Room HISTORY 里所有来源的行
     * （E / hitomi / 绅士漫画等），来源过滤统一在合并/计数阶段按 entry.source 做，
     * 否则筛 hitomi 时会把整个 Room provider 过滤掉。
     */
    private suspend fun collectEntries(
        providers: List<UnifiedHistorySource>,
        limit: Int,
    ): List<UnifiedHistoryEntry> = providers.flatMap { provider ->
        try {
            provider.entries(limit)
        } catch (e: CancellationException) {
            // 切来源/退出页面会取消旧请求；必须原样传出去，不能让旧结果返回空表覆盖新结果。
            throw e
        } catch (e: Throwable) {
            AppLog.w(TAG, "读取 ${provider.source} 历史失败，跳过这个源", e)
            emptyList()
        }
    }

    internal fun defaultSources(): List<UnifiedHistorySource> = listOf(
        EhHistorySource,
        JsonHistorySource.nhentai(),
        JsonHistorySource.jm(),
        JsonHistorySource.picacg(),
    )
}

/** E 站（Room）。查询走 [EH_HISTORY_SQL]，一次 JOIN 拿全，不做 N+1。 */
internal object EhHistorySource : UnifiedHistorySource {
    override val source = SiteKey.EH

    override suspend fun entries(limit: Int): List<UnifiedHistoryEntry> = withContext(Dispatchers.IO) {
        EhDB.unifiedHistoryRows(limit).map(::ehHistoryEntry)
    }
}

/**
 * 三家 JSON 历史的读取。
 *
 * 为什么不复用各自的单例：单例把状态放在内存里（`entries: StateFlow`），
 * 没 `load()` 过就是空的；聚合层不该依赖「那边刚好加载过」，直接读文件更稳，
 * 也方便单测拿临时目录喂假数据。
 */
internal class JsonHistorySource(
    private val file: File,
    override val source: String,
    private val decode: (File) -> List<UnifiedHistoryEntry>,
) : UnifiedHistorySource {
    override suspend fun entries(limit: Int): List<UnifiedHistoryEntry> = withContext(Dispatchers.IO) {
        decode(file)
            .sortedByDescending { it.updatedAt }
            .take(limit.coerceAtLeast(0))
    }

    companion object {
        fun nhentai(): JsonHistorySource = JsonHistorySource(nhentaiHistoryFile(), SiteKey.NHENTAI, ::readNhentaiHistory)
        fun jm(): JsonHistorySource = JsonHistorySource(jmHistoryFile(), SiteKey.JM, ::readJmHistory)
        fun picacg(): JsonHistorySource = JsonHistorySource(picacgHistoryFile(), SiteKey.PICACG, ::readPicacgHistory)
    }
}

private val historyJson = Json { ignoreUnknownKeys = true }

internal fun nhentaiHistoryFile(): File = File(appCtx.filesDir, "nhentai/history.json")
internal fun jmHistoryFile(): File = File(appCtx.filesDir, "jm/history.json")
internal fun picacgHistoryFile(): File = File(appCtx.filesDir, "picacg/history.json")

internal fun readNhentaiHistory(file: File): List<UnifiedHistoryEntry> = readHistoryFile(file) { historyJson.decodeFromString<List<NhentaiHistoryEntry>>(it).map(::nhentaiHistoryEntry) }

internal fun readJmHistory(file: File): List<UnifiedHistoryEntry> = readHistoryFile(file) { historyJson.decodeFromString<List<JmHistoryEntry>>(it).map(::jmHistoryEntry) }

internal fun readPicacgHistory(file: File): List<UnifiedHistoryEntry> = readHistoryFile(file) { historyJson.decodeFromString<List<PicacgHistoryEntry>>(it).map(::picacgHistoryEntry) }

/** 读一份历史 JSON；文件不存在 / 内容坏掉都返回空，不让一个源拖垮合并页。 */
internal inline fun readHistoryFile(file: File, decode: (String) -> List<UnifiedHistoryEntry>): List<UnifiedHistoryEntry> {
    if (!file.isFile) return emptyList()
    return runCatching { decode(file.readText()) }
        .onFailure { AppLog.w(TAG, "历史文件读失败，按空处理：${file.name}", it) }
        .getOrDefault(emptyList())
}
