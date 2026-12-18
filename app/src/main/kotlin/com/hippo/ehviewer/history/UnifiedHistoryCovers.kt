package com.hippo.ehviewer.history

import com.ehviewer.core.model.SiteKey
import com.ehviewer.core.source.SourceImage
import com.hippo.ehviewer.hitomi.HitomiRepository
import com.hippo.ehviewer.htmanga.HtmangaRepository
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.CancellationException

private const val TAG = "UnifiedHistoryCover"

/**
 * 给没有落盘封面的旧历史行补一次封面。
 *
 * 只处理 hitomi / 绅士漫画：
 * - 新数据在阅读/收藏写 `GALLERIES` 时已把封面 URL 落进 THUMB，不会走到这里；
 * - 旧数据 THUMB 为空，统一历史行懒加载时回源一次详情拿封面（hitomi 带 Referer 头）。
 *
 * 失败/离线/取消都按无封面处理（取消原样向上抛，避免协程取消被吞）；不写数据库。
 */
suspend fun resolveHistoryCover(entry: UnifiedHistoryEntry): SourceImage? {
    if (!entry.coverUrl.isNullOrBlank() || !entry.thumbKey.isNullOrBlank()) return null
    return try {
        when (entry.source) {
            SiteKey.HITOMI -> HitomiRepository.detail(entry.galleryId).gallery.cover
            SiteKey.HTMANGA -> HtmangaRepository.detail(entry.galleryId).gallery.cover
            else -> null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        AppLog.w(TAG, "补 ${entry.source}:${entry.galleryId} 封面失败", e)
        null
    }
}
