package com.hippo.ehviewer.favorites

import com.ehviewer.core.model.BaseGalleryInfo
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.Settings
import com.hippo.ehviewer.client.EhEngine
import com.hippo.ehviewer.client.data.FavListUrlBuilder
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.CancellationException

private const val TAG = "FavoriteSync"

/**
 * 从各站的「站内收藏」拉一遍，写进本地镜像，让合并收藏页看到历史收藏。
 *
 * 为什么要它：双写只对**新**收藏生效，用户之前收藏的几百本还躺在站内；
 * 合并页如果只读本地镜像，老账号点进去是空的——那就不叫合并了。
 *
 * 口径：
 * - E 站：走网络收藏夹（`EhEngine.getFavorites`），按服务器返回的 `next` 游标翻到结束，
 *   不再经过下面 `SourceFavorites` 的循环（`EhSourceFavorites` 读的是同一张本地表，
 *   否则会把刚写进去的条目重复读一遍、重复计数）；
 * - nhentai / 哔咔 / 禁漫：走 `SourceFavorites.fetchPage(page)`，各源按自己的结束信号翻页
 *   （nhentai 的 `num_pages`、哔咔的 `SourcePage.hasMore`、禁漫的 `total`），
 *   不再按固定条数或固定页数硬停；
 * - 每源保留 [MAX_PAGES_PER_SOURCE] 页的安全上限，防服务端分页异常导致死循环；达到上限
 *   视为该源未完整同步（计入 `failedSources`），已写入的条目仍计入 `imported`；
 * - 未登录的源跳过、不算失败；某个源中途失败**只跳过这个源**，其它源照常同步，
 *   之前页已经写入的条数照样计入结果；未登录或列表为空不算失败；
 * - 只写本地，不反向改站内（避免把本地测试数据灌回账号）。
 */
object FavoriteSync {

    /** 单源分页安全上限（E 站 50 条/页、nhentai 25 条/页、禁漫 20 条/页；够覆盖上万条收藏）。 */
    const val MAX_PAGES_PER_SOURCE = 200

    data class Result(
        val imported: Int,
        val failedSources: List<String>,
    )

    internal enum class SourceStatus {
        COMPLETE,
        SKIPPED,
        INCOMPLETE,
    }

    internal data class SourceOutcome(
        val source: String,
        val imported: Int,
        val status: SourceStatus,
        val error: Throwable? = null,
    )

    internal data class EhPage(
        val entries: List<BaseGalleryInfo>,
        val next: String?,
    )

    suspend fun syncAll(): Result {
        val isHidden: suspend (String, Long) -> Boolean = { site, gid ->
            FavoriteHiddenMarks.isHidden(site, gid)
        }
        val ehOutcome = if (Settings.hasSignedIn.value) {
            syncEh(mirror = ::mirrorEh, fetchPage = ::fetchEhPage, isHidden = isHidden)
        } else {
            SourceOutcome(SiteKey.EH, imported = 0, status = SourceStatus.SKIPPED)
        }
        return syncAll(
            sources = SourceFavoritesRegistry.all(),
            syncEh = { ehOutcome },
            syncRemote = { syncRemote(it, isHidden = isHidden, mirror = ::mirrorRemote) },
        )
    }

    internal suspend fun syncAll(
        sources: List<SourceFavorites>,
        syncEh: suspend () -> SourceOutcome,
        syncRemote: suspend (SourceFavorites) -> SourceOutcome,
    ): Result {
        val outcomes = mutableListOf<SourceOutcome>()
        outcomes += syncEh()
        sources.forEach { favorites ->
            if (favorites.source == SiteKey.EH) return@forEach
            outcomes += syncRemote(favorites)
        }
        return Result(
            imported = outcomes.sumOf { it.imported },
            failedSources = outcomes.filter { it.status == SourceStatus.INCOMPLETE }.map { it.source },
        )
    }

    internal suspend fun syncEh(
        mirror: suspend (BaseGalleryInfo) -> Unit,
        fetchPage: suspend (next: String?) -> EhPage,
        isHidden: suspend (String, Long) -> Boolean = { _, _ -> false },
        maxPages: Int = MAX_PAGES_PER_SOURCE,
    ): SourceOutcome {
        var imported = 0
        val seenItems = HashSet<Long>()
        val seenCursors = HashSet<String>()
        var nextCursor: String? = null
        try {
            for (page in 1..maxPages) {
                val result = fetchPage(nextCursor)
                if (result.entries.isEmpty()) {
                    return SourceOutcome(SiteKey.EH, imported, SourceStatus.COMPLETE)
                }
                result.entries.forEach { info ->
                    if (seenItems.add(info.gid) && !isHidden(SiteKey.EH, info.gid)) {
                        mirror(info)
                        imported++
                    }
                }
                val next = result.next?.takeIf { it.isNotBlank() }
                    ?: return SourceOutcome(SiteKey.EH, imported, SourceStatus.COMPLETE)
                if (!seenCursors.add(next)) {
                    AppLog.w(TAG, "E 站收藏分页游标重复，停止同步")
                    return SourceOutcome(
                        SiteKey.EH,
                        imported,
                        SourceStatus.INCOMPLETE,
                        IllegalStateException("E 站收藏分页游标重复"),
                    )
                }
                nextCursor = next
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLog.w(TAG, "E 站收藏同步失败", e)
            return SourceOutcome(SiteKey.EH, imported, SourceStatus.INCOMPLETE, e)
        }
        AppLog.w(TAG, "E 站收藏同步达到页数上限（$maxPages 页），结果可能不完整")
        return SourceOutcome(
            SiteKey.EH,
            imported,
            SourceStatus.INCOMPLETE,
            IllegalStateException("E 站收藏同步达到页数上限"),
        )
    }

    internal suspend fun syncRemote(
        favorites: SourceFavorites,
        isHidden: suspend (String, Long) -> Boolean = { _, _ -> false },
        maxPages: Int = MAX_PAGES_PER_SOURCE,
        mirror: suspend (String, FavoriteItem) -> Unit,
    ): SourceOutcome {
        var imported = 0
        val seenItems = HashSet<String>()
        try {
            for (page in 1..maxPages) {
                val batch = favorites.fetchPage(page)
                if (batch.items.isEmpty()) {
                    return SourceOutcome(favorites.source, imported, SourceStatus.COMPLETE)
                }
                batch.items.forEach { item ->
                    val key = item.extra?.takeIf { it.isNotBlank() } ?: item.galleryId.toString()
                    if (seenItems.add(key) && !isHidden(favorites.source, item.galleryId)) {
                        mirror(favorites.source, item)
                        imported++
                    }
                }
                if (!batch.hasMore) {
                    return SourceOutcome(favorites.source, imported, SourceStatus.COMPLETE)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FavoritesNotSignedInException) {
            if (imported == 0) {
                AppLog.i(TAG, "${favorites.source} 未登录，跳过收藏同步")
                return SourceOutcome(favorites.source, imported, SourceStatus.SKIPPED, e)
            }
            AppLog.w(TAG, "${favorites.source} 收藏同步途中登录失效，结果不完整", e)
            return SourceOutcome(favorites.source, imported, SourceStatus.INCOMPLETE, e)
        } catch (e: Throwable) {
            AppLog.w(TAG, "${favorites.source} 收藏同步失败", e)
            return SourceOutcome(favorites.source, imported, SourceStatus.INCOMPLETE, e)
        }
        AppLog.w(TAG, "${favorites.source} 收藏同步达到页数上限（$maxPages 页），结果可能不完整")
        return SourceOutcome(
            favorites.source,
            imported,
            SourceStatus.INCOMPLETE,
            IllegalStateException("收藏同步达到页数上限"),
        )
    }

    private suspend fun fetchEhPage(next: String?): EhPage {
        val url = FavListUrlBuilder(favCat = FavListUrlBuilder.FAV_CAT_ALL)
            .apply { if (next != null) setIndex(next, isNext = true) }
            .build()
        val result = EhEngine.getFavorites(url)
        return EhPage(entries = result.galleryInfoList, next = result.next)
    }

    private suspend fun mirrorEh(info: BaseGalleryInfo) {
        EhDB.mirrorSyncedFavorite(
            site = SiteKey.EH,
            gid = info.gid,
            gidText = info.gidText,
            title = info.title.orEmpty(),
            thumbKey = info.thumbKey,
            token = info.token,
        )
    }

    private suspend fun mirrorRemote(site: String, item: FavoriteItem) {
        EhDB.mirrorSyncedFavorite(
            site = site,
            gid = item.galleryId,
            gidText = item.extra,
            title = item.title,
            thumbKey = null,
        )
    }
}
