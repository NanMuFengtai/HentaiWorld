package com.hippo.ehviewer.favorites

import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.EhDB
import com.hippo.ehviewer.util.AppLog
import kotlinx.coroutines.CancellationException

private const val TAG = "FavoriteRemoval"

/** 会被站内收藏同步重新拉回本地的源（需要隐藏标记）；hitomi / 绅士漫画是纯本地。 */
private val SYNCED_FAVORITE_SOURCES = setOf(SiteKey.EH, SiteKey.NHENTAI, SiteKey.PICACG, SiteKey.JM)

/** 有站内取消接口的源；E 站的「站内」就是本地表，没有可调用的站内取消接口。 */
private val REMOTE_CANCEL_SOURCES = setOf(SiteKey.NHENTAI, SiteKey.PICACG, SiteKey.JM)

/** 领域层依赖的本地收藏操作；单测用假实现替换，生产走 [EhDB]。 */
internal interface FavoriteRemovalBackend {
    suspend fun removeLocalFavorite(site: String, gid: Long)

    suspend fun sourceFavorites(site: String): SourceFavorites?
}

private object EhDbFavoriteRemovalBackend : FavoriteRemovalBackend {
    override suspend fun removeLocalFavorite(site: String, gid: Long) {
        EhDB.unmirrorLocalFavorite(site, gid)
    }

    override suspend fun sourceFavorites(site: String): SourceFavorites? = SourceFavoritesRegistry.of(site)
}

/**
 * 统一收藏移除的领域实现（可注入临时隐藏文件与假本地方）。
 *
 * 失败语义：
 * - 仅移除本地：先把隐藏标记落盘，再删本地收藏；删本地失败时，如果标记是本次新加的会回滚标记，
 *   原本就有的标记保持原样。若进程恰好在「标记已落盘、本地还没删」之间被杀，最坏是本地收藏
 *   仍可见但被隐藏标记挡住站内同步；不丢其它收藏数据，用户可重试。
 * - 同时取消站内：先调用站内取消；站内失败/未登录时不碰本地与标记。站内成功后先删本地、
 *   再清隐藏标记；删本地失败保持在「站内已取消、本地仍在、标记未清」的可重试状态；
 *   清标记失败时本地已删除，返回失败并保留标记（下次明确收藏会清掉）。
 */
internal class FavoriteRemovalService(
    private val hidden: FavoriteHiddenStore,
    private val backend: FavoriteRemovalBackend,
) {
    suspend fun removeLocalOnly(site: String, gid: Long): FavoriteRemoval.Result {
        if (!FavoriteRemoval.hidesFromSync(site)) {
            return try {
                backend.removeLocalFavorite(site, gid)
                FavoriteRemoval.Result.LocalOnly(hiddenFromSync = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                AppLog.w(TAG, "移除本地收藏失败 site=$site gid=$gid", e)
                FavoriteRemoval.Result.Failed(
                    kind = FavoriteRemoval.FailureKind.LOCAL_REMOVE_FAILED,
                    reason = "移除本地收藏失败：${e.readableMessage()}",
                    cause = e,
                )
            }
        }

        val marker = try {
            hidden.markHidden(site, gid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLog.w(TAG, "写入收藏隐藏标记异常 site=$site gid=$gid", e)
            MarkerChange.FAILED
        }
        if (marker == MarkerChange.FAILED) {
            return FavoriteRemoval.Result.Failed(
                kind = FavoriteRemoval.FailureKind.HIDDEN_MARK_FAILED,
                reason = "无法保存隐藏标记，本地收藏未改动",
            )
        }

        try {
            backend.removeLocalFavorite(site, gid)
        } catch (e: CancellationException) {
            // 删除可能已部分执行；保留标记比清掉后让站内同步把条目拉回来更安全
            throw e
        } catch (e: Throwable) {
            val rollbackFailed = if (marker == MarkerChange.CHANGED) {
                try {
                    hidden.clearHidden(site, gid) == MarkerChange.FAILED
                } catch (rollbackError: CancellationException) {
                    throw rollbackError
                } catch (_: Throwable) {
                    true
                }
            } else {
                false
            }
            AppLog.w(TAG, "移除本地收藏失败 site=$site gid=$gid rollbackFailed=$rollbackFailed", e)
            return FavoriteRemoval.Result.Failed(
                kind = FavoriteRemoval.FailureKind.LOCAL_REMOVE_FAILED,
                reason = if (rollbackFailed) {
                    "移除本地收藏失败，且隐藏标记回滚失败：${e.readableMessage()}"
                } else {
                    "移除本地收藏失败：${e.readableMessage()}"
                },
                cause = e,
            )
        }
        return FavoriteRemoval.Result.LocalOnly(hiddenFromSync = true)
    }

    suspend fun removeWithRemote(
        site: String,
        gid: Long,
        extra: String? = null,
    ): FavoriteRemoval.Result {
        if (!FavoriteRemoval.canRemoveRemote(site)) {
            return FavoriteRemoval.Result.Failed(
                kind = FavoriteRemoval.FailureKind.UNSUPPORTED,
                reason = "这个源不支持同时取消站内收藏",
            )
        }
        val favorites = try {
            backend.sourceFavorites(site)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLog.w(TAG, "获取站内收藏实现失败 site=$site gid=$gid", e)
            null
        }
        if (favorites == null) {
            return FavoriteRemoval.Result.Failed(
                kind = FavoriteRemoval.FailureKind.UNSUPPORTED,
                reason = "这个源不支持同时取消站内收藏",
            )
        }

        val removedRemote = try {
            favorites.remove(gid, extra)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FavoritesNotSignedInException) {
            return FavoriteRemoval.Result.Failed(
                kind = FavoriteRemoval.FailureKind.NOT_SIGNED_IN,
                reason = e.message ?: "还没登录",
                cause = e,
            )
        } catch (e: Throwable) {
            AppLog.w(TAG, "站内取消收藏失败 site=$site gid=$gid", e)
            return FavoriteRemoval.Result.Failed(
                kind = FavoriteRemoval.FailureKind.REQUEST_FAILED,
                reason = "站内收藏取消失败：${e.readableMessage()}",
                cause = e,
            )
        }
        if (!removedRemote) {
            AppLog.w(TAG, "站内收藏未取消成功 site=$site gid=$gid")
            return FavoriteRemoval.Result.Failed(
                kind = FavoriteRemoval.FailureKind.SITE_NOT_REMOVED,
                reason = "站内收藏没有取消成功，本地收藏未改动",
            )
        }

        try {
            backend.removeLocalFavorite(site, gid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLog.w(TAG, "站内已取消但移除本地收藏失败 site=$site gid=$gid", e)
            return FavoriteRemoval.Result.Failed(
                kind = FavoriteRemoval.FailureKind.LOCAL_REMOVE_FAILED,
                reason = "站内收藏已取消，但移除本地收藏失败：${e.readableMessage()}",
                remoteCanceled = true,
                cause = e,
            )
        }

        val cleared = try {
            hidden.clearHidden(site, gid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLog.w(TAG, "清除收藏隐藏标记异常 site=$site gid=$gid", e)
            MarkerChange.FAILED
        }
        if (cleared == MarkerChange.FAILED) {
            AppLog.w(TAG, "站内与本地收藏已移除但清除隐藏标记失败 site=$site gid=$gid")
            return FavoriteRemoval.Result.Failed(
                kind = FavoriteRemoval.FailureKind.HIDDEN_MARK_FAILED,
                reason = "站内收藏与本地收藏已移除，但清除隐藏标记失败",
                remoteCanceled = true,
            )
        }
        return FavoriteRemoval.Result.RemoteAndLocal
    }

    private fun Throwable.readableMessage(): String = message?.takeIf { it.isNotBlank() } ?: javaClass.simpleName
}

/**
 * 统一收藏取消的数据/领域入口（UI 接线用；不碰 UI 状态）。
 *
 * 供 UI 调用：
 * - [canRemoveRemote]：是否展示「同时取消站内账号收藏」；
 * - [removeLocalOnly]：默认「仅移除本地」，同步源会写隐藏标记，下次站内同步不会拉回；
 * - [removeWithRemote]：仅 nhentai / 禁漫 / 哔咔可用，先取消站内成功后才移除本地并清标记。
 */
object FavoriteRemoval {
    sealed interface Result {
        /** 仅移除本地成功；[hiddenFromSync] 表示已写入隐藏标记，站内同步不会拉回。 */
        data class LocalOnly(val hiddenFromSync: Boolean) : Result

        /** 站内取消成功，并已移除本地收藏、清除隐藏标记。 */
        data object RemoteAndLocal : Result

        /**
         * 失败。[remoteCanceled] 为 true 表示站内已经取消，但后续本地清理/清标记失败；
         * 其余失败下本地收藏与隐藏标记保持操作前状态。
         */
        data class Failed(
            val kind: FailureKind,
            val reason: String,
            val remoteCanceled: Boolean = false,
            val cause: Throwable? = null,
        ) : Result
    }

    enum class FailureKind {
        UNSUPPORTED,
        NOT_SIGNED_IN,
        SITE_NOT_REMOVED,
        REQUEST_FAILED,
        LOCAL_REMOVE_FAILED,
        HIDDEN_MARK_FAILED,
    }

    /** 仅 nhentai / 禁漫 / 哔咔支持同时取消站内收藏；E 站/hitomi/绅士漫画为 false。 */
    fun canRemoveRemote(site: String): Boolean = site in REMOTE_CANCEL_SOURCES

    /** 会被站内同步拉回的源（写隐藏标记）；hitomi / 绅士漫画为 false。 */
    internal fun hidesFromSync(site: String): Boolean = site in SYNCED_FAVORITE_SOURCES

    suspend fun removeLocalOnly(site: String, gid: Long): Result = service().removeLocalOnly(site, gid)

    suspend fun removeWithRemote(site: String, gid: Long, extra: String? = null): Result = service().removeWithRemote(site, gid, extra)

    private fun service(): FavoriteRemovalService = FavoriteRemovalService(FavoriteHiddenMarks.currentStore(), EhDbFavoriteRemovalBackend)
}
