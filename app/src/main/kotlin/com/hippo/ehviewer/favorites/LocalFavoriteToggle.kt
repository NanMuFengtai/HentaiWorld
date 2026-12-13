package com.hippo.ehviewer.favorites

import com.ehviewer.core.source.SourceGallery
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.download.source.sourceGalleryEntity
import com.hippo.ehviewer.util.AppLog

private const val TAG = "LocalFavoriteToggle"

/**
 * 「没有账号体系」的源（hitomi、绅士漫画）的收藏开关。
 *
 * 它们没有站内收藏接口，所以只落本地那张 `LOCAL_FAVORITES` 表；合并收藏页读的也是本地镜像，
 * 点了就能出现在「全部收藏」里，重进还在。
 *
 * 为什么单独写一处：两个详情页以前各自弹一句「暂时不能收藏」，用户点了等于什么都没发生。
 * 现在两边共用这一份，行为一致，也好在真机上验一次管两处。
 *
 * 写库前先把标题/页数落进 `GALLERIES`（外键要求）：`LOCAL_FAVORITES` 和它 JOIN 才出列表，
 * 缺这行的话收藏页会「收藏成功但列表空白」，比报错更难查。
 */
object LocalFavoriteToggle {

    /** 合并收藏页的取消收藏也用这个判断：没有站内收藏的源只删本地。 */
    fun supportsSiteFavorites(site: String): Boolean = SourceFavoritesRegistry.of(site) != null

    /** 现在是不是已收藏（本地）。id 不是数字的源按未收藏处理，不抛。 */
    suspend fun isFavorited(site: String, galleryId: String): Boolean {
        val gid = galleryId.toLongOrNull() ?: return false
        return runCatching { EhDB.containLocalFavorites(site, gid) }.getOrDefault(false)
    }

    sealed interface Result {
        /** 变成已收藏；[localOnly] 说明只是本地那份（这些源本来就没有站内收藏）。 */
        data class On(val localOnly: Boolean) : Result

        /** 变成未收藏。 */
        data object Off : Result

        /** 没改成，[reason] 直接给 snackbar 用。 */
        data class Failed(val reason: String) : Result
    }

    /**
     * 收藏 ↔ 取消收藏。
     *
     * 任何一步失败都返回 [Result.Failed] 并把真因写日志，不吞成「已收藏」——按钮状态
     * 要跟着库走，不能自己猜。
     */
    suspend fun toggle(site: String, gallery: SourceGallery, pages: Int): Result {
        val gid = gallery.id.toLongOrNull()
            ?: return Result.Failed("这本的 id 不是数字，暂时不能收藏")
        return runCatching {
            if (EhDB.containLocalFavorites(site, gid)) {
                EhDB.unmirrorLocalFavorite(site, gid)
                Result.Off
            } else {
                // 已有元数据就别覆盖：那行可能带着下载/标签等更全的字段
                if (!EhDB.syncGalleryExists(site, gid)) {
                    sourceGalleryEntity(site, gallery, pages)?.let { EhDB.putGalleryInfo(it) }
                }
                EhDB.mirrorLocalFavorite(
                    site = site,
                    gid = gid,
                    gidText = gallery.id,
                    title = gallery.title.ifBlank { "$site #$gid" },
                    thumbKey = null,
                )
                Result.On(localOnly = true)
            }
        }.getOrElse { error ->
            AppLog.w(TAG, "收藏切换失败 site=$site id=${gallery.id}", error)
            Result.Failed(error.message ?: "收藏失败")
        }
    }

    /** 只删本地那份（合并收藏页用；站内那侧由调用方先处理）。 */
    suspend fun removeLocal(site: String, gid: Long): Boolean = runCatching {
        EhDB.unmirrorLocalFavorite(site, gid)
        true
    }.onFailure { AppLog.w(TAG, "删除本地收藏失败 site=$site gid=$gid", it) }.getOrDefault(false)
}
