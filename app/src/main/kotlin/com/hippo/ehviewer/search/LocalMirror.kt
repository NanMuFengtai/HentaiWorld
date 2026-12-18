package com.hippo.ehviewer.search

import com.ehviewer.core.database.model.DownloadInfo
import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.picacg.PicacgId
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.download.DownloadManager
import com.hippo.ehviewer.util.AppLog
import com.hippo.ehviewer.util.FavouriteStatusRouter
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "LocalMirror"

/**
 * 一条内容的身份：`(站点, gid)`，和数据库主键一个口径。
 *
 * 为什么不是单一字符串：E 站和 hitomi 迟早会撞号，搜索结果是六源混在一页里的，
 * 只按 gid 判「收藏过没有」会串味（E 站的 100 号被 hitomi 的 100 号认领）。
 */
data class GalleryKey(val site: String, val gid: Long) {
    val text: String get() = "$site:$gid"
}

/**
 * 一条搜索结果在**本机**的状态。
 *
 * [favorited] = 在 `LOCAL_FAVORITES` 里（本地收藏，不是站内收藏夹）；
 * [downloaded] = `DOWNLOADS` 里有记录且状态不是 `STATE_INVALID`
 * （下载失败后留下的失效记录不该让条目显示「已下载」）。
 */
data class LocalMirrorState(
    val favorited: Boolean = false,
    val downloaded: Boolean = false,
) {
    val marked: Boolean get() = favorited || downloaded
}

/**
 * 观察流的原始信号：收藏事件没有 [downloaded]（null）；下载事件带上「本机当前是否算已下载」，
 * 用来把每页成功/失败、测速、总页数这类不改下载归属的 notify 过滤掉。
 */
internal data class MirrorSignal(
    val key: GalleryKey,
    val downloaded: Boolean? = null,
)

/**
 * 跨源搜索结果的「本地收藏 / 已下载」标记。
 *
 * **只读**：只查 `LOCAL_FAVORITES` 与 `DOWNLOADS`，不写、不改表结构、不碰迁移。
 * 收藏的真相在 `LOCAL_FAVORITES` 表（`GALLERIES.LOCAL_FAVORITED` 只是给列表行用的镜像列，
 * 写入口统一在 EhDB），所以这里读表而不是读列。
 */
object LocalMirror {
    /** 一次批量查完（搜索结果一页 20~40 条，一次查完比分条查省 40 次往返）。 */
    suspend fun lookup(keys: Collection<GalleryKey>): Map<GalleryKey, LocalMirrorState> = lookupFrom(keys) { site, gids ->
        val favorites = EhDB.localFavoriteGids(site, gids)
        val downloads = EhDB.downloadedGids(site, gids)
        favorites to downloads
    }

    /**
     * 会自己更新的版本：收藏状态变了（`FavouriteStatusRouter`）或下载状态变了
     * （`DownloadManager.notifyFlow`）就重查一次。搜索结果页在用户点收藏/起下载之后
     * 要立刻看到标记变化，不能等重新进页面。
     */
    fun observe(keys: Collection<GalleryKey>): Flow<Map<GalleryKey, LocalMirrorState>> = observeFrom(
        keys = keys,
        signals = merge(
            FavouriteStatusRouter.globalFlow.map { info -> MirrorSignal(GalleryKey(info.site, info.gid)) },
            DownloadManager.notifyFlow.map { info ->
                MirrorSignal(
                    key = GalleryKey(info.site, info.gid),
                    downloaded = DownloadManager.getDownloadState(info.site, info.gid) != DownloadInfo.STATE_INVALID,
                )
            },
        ),
    )

    private fun observeFrom(
        keys: Collection<GalleryKey>,
        signals: Flow<MirrorSignal>,
    ): Flow<Map<GalleryKey, LocalMirrorState>> = observeFromSignals(keys, signals) { lookup(it) }

    /**
     * 从「站点 + id 文本」造 key。
     *
     * 哔咔的 id 是 24 位 ObjectId，要按 `PicacgId.toLongGid` 转成数据库用的 gid；
     * 其它源的 id 就是数字。转不出来（格式不对）返回 null——调用方按「不知道」处理，
     * 别拿 0 当 gid 去查，那会撞到一堆无关键。
     */
    fun keyOf(site: String, idText: String): GalleryKey? {
        val text = idText.trim()
        if (text.isEmpty()) return null
        val gid = if (site == SiteKey.PICACG) {
            runCatching { PicacgId.toLongGid(text) }.getOrNull()
        } else {
            text.toLongOrNull()
        } ?: return null
        if (gid <= 0) return null
        return GalleryKey(site, gid)
    }

    internal suspend fun lookupFrom(
        keys: Collection<GalleryKey>,
        query: suspend (site: String, gids: List<Long>) -> Pair<Set<Long>, Set<Long>>,
    ): Map<GalleryKey, LocalMirrorState> {
        val grouped = groupBySite(keys)
        if (grouped.isEmpty()) return emptyMap()
        val result = LinkedHashMap<GalleryKey, LocalMirrorState>(keys.size)
        grouped.forEach { (site, gids) ->
            val (favorites, downloads) = runCatching { query(site, gids) }.getOrElse { error ->
                // 一个站点查失败只让那几本没标记，别让整页结果跟着崩
                AppLog.w(TAG, "本地状态查询失败：$site（${gids.size} 条），按未标记处理", error)
                emptySet<Long>() to emptySet()
            }
            gids.forEach { gid ->
                result[GalleryKey(site, gid)] = LocalMirrorState(
                    favorited = gid in favorites,
                    downloaded = gid in downloads,
                )
            }
        }
        return result
    }

    internal fun observeFrom(
        keys: Collection<GalleryKey>,
        signals: Flow<Unit>,
        query: suspend (Collection<GalleryKey>) -> Map<GalleryKey, LocalMirrorState>,
    ): Flow<Map<GalleryKey, LocalMirrorState>> {
        // 快照一份 key：调用方传进来的多半是个 List，别让它在收集期间被改
        val snapshot = keys.toList()
        return signals
            .onStart { emit(Unit) }
            .mapLatest { query(snapshot) }
            .distinctUntilChanged()
    }

    /**
     * 按 key 增量刷新 + 150ms 合窗节流：
     * - 只处理当前结果页里的 key，事件与结果页无关直接忽略；
     * - 下载事件只有「已下载」归属变化才查库（每页成功/测速通知不再触发查询）；
     * - 只重查变动的那几条 key，而不是把整页/所有站点重新查一遍；
     * - 短窗口内多个 key 合并成一次批量查询；结果与上次相同不发。
     */
    internal fun observeFromSignals(
        keys: Collection<GalleryKey>,
        signals: Flow<MirrorSignal>,
        windowMs: Long = 150L,
        query: suspend (Collection<GalleryKey>) -> Map<GalleryKey, LocalMirrorState>,
    ): Flow<Map<GalleryKey, LocalMirrorState>> = flow {
        val snapshot = keys.distinct().toList()
        val wanted = snapshot.toSet()
        coroutineScope {
            val inbox = Channel<MirrorSignal>(Channel.UNLIMITED)
            // 先订阅再查初始状态：初始 query 期间的收藏/下载事件也要进 inbox，
            // 不能因为订阅晚一步就被 replay=0 的 SharedFlow 丢掉。
            val feeder = launch(start = CoroutineStart.UNDISPATCHED) {
                signals.collect { if (it.key in wanted) inbox.send(it) }
            }
            feeder.invokeOnCompletion { inbox.close() }
            try {
                var current = LinkedHashMap(query(snapshot))
                emit(current)
                while (true) {
                    val first = inbox.receiveCatching().getOrNull() ?: break
                    val dirty = LinkedHashSet<MirrorSignal>()
                    dirty += first
                    if (windowMs <= 0L) {
                        while (true) {
                            val next = inbox.tryReceive().getOrNull() ?: break
                            dirty += next
                        }
                    } else {
                        withTimeoutOrNull(windowMs) {
                            while (true) {
                                val next = inbox.receiveCatching().getOrNull() ?: break
                                dirty += next
                            }
                        }
                    }
                    val queryKeys = dirty.asSequence()
                        .filter { sig ->
                            if (sig.key !in wanted) return@filter false
                            if (sig.downloaded == null) return@filter true
                            current[sig.key]?.downloaded != sig.downloaded
                        }
                        .map { it.key }
                        .distinct()
                        .toList()
                    if (queryKeys.isEmpty()) continue
                    val patch = query(queryKeys)
                    val next = LinkedHashMap(current)
                    next.putAll(patch)
                    if (next != current) {
                        current = next
                        emit(next)
                    }
                }
            } finally {
                feeder.cancel()
                inbox.close()
            }
        }
    }
}

/**
 * 按站点分组：丢掉 gid <= 0 的、同站点内去重。
 *
 * 保序（LinkedHashMap + 保持首次出现顺序），这样单测和日志都能按调用方给的顺序看。
 */
internal fun groupBySite(keys: Collection<GalleryKey>): Map<String, List<Long>> {
    val grouped = LinkedHashMap<String, LinkedHashSet<Long>>()
    keys.forEach { key ->
        if (key.gid <= 0) return@forEach
        grouped.getOrPut(key.site) { LinkedHashSet() } += key.gid
    }
    return grouped.mapValues { it.value.toList() }
}

/** `SELECT ... IN (?,?,?)` 的占位符部分。SQL 里只有表名和问号是拼的，值一律走参数。 */
internal fun inPlaceholders(count: Int): String = List(count) { "?" }.joinToString(",")

/** 本地收藏批量查询的 SQL 前缀（后半截是 [inPlaceholders]）。 */
internal const val LOCAL_FAVORITE_GIDS_SQL = "SELECT GID FROM LOCAL_FAVORITES WHERE SITE = ? AND GID IN ("

/** 已下载批量查询的 SQL 前缀；同时取 STATE，好把失效记录排除掉。 */
internal const val DOWNLOADED_GIDS_SQL = "SELECT GID, STATE FROM DOWNLOADS WHERE SITE = ? AND GID IN ("

/** 下载状态的判定：记录在、且不是 `STATE_INVALID`。 */
internal fun countsAsDownloaded(state: Int): Boolean = state != DownloadInfo.STATE_INVALID
