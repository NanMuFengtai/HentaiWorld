package com.hippo.ehviewer.ui.screen.unified

import androidx.annotation.StringRes
import com.ehviewer.core.i18n.R
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.favorites.FavoriteRemoval
import com.hippo.ehviewer.ui.common.sourceNameRes

/** 统一收藏取消弹窗的两个动作；安全默认永远是 [LocalOnly]。 */
internal enum class UnifiedFavoriteRemoveMode {
    LocalOnly,
    LocalAndRemote,
}

/** 来源可选的取消方式，安全默认在前；只有 nhentai / 禁漫 / 哔咔多出站内次选项。 */
internal fun unifiedFavoriteRemoveModes(site: String): List<UnifiedFavoriteRemoveMode> = if (FavoriteRemoval.canRemoveRemote(site)) {
    listOf(UnifiedFavoriteRemoveMode.LocalOnly, UnifiedFavoriteRemoveMode.LocalAndRemote)
} else {
    listOf(UnifiedFavoriteRemoveMode.LocalOnly)
}

/** 同时取消站内账号收藏的次选项文案；[sourceNameRes] 用作按钮里的来源名。 */
internal data class UnifiedFavoriteRemoveRemoteOption(
    @StringRes val actionRes: Int,
    @StringRes val sourceNameRes: Int,
    @StringRes val descriptionRes: Int,
)

/** 弹窗正文只依赖来源：仅本地说明 + 可选的站内次选项。 */
internal data class UnifiedFavoriteRemoveDialogPlan(
    @StringRes val localOnlyActionRes: Int,
    @StringRes val localOnlyExplanationRes: Int,
    val remoteOption: UnifiedFavoriteRemoveRemoteOption?,
)

internal fun unifiedFavoriteRemoveDialogPlan(site: String): UnifiedFavoriteRemoveDialogPlan {
    val synced = FavoriteRemoval.hidesFromSync(site)
    return UnifiedFavoriteRemoveDialogPlan(
        localOnlyActionRes = R.string.unified_favorites_remove_local_only,
        localOnlyExplanationRes = if (synced) {
            R.string.unified_favorites_remove_local_only_sync_explain
        } else {
            R.string.unified_favorites_remove_local_only_plain_explain
        },
        remoteOption = if (FavoriteRemoval.canRemoveRemote(site)) {
            UnifiedFavoriteRemoveRemoteOption(
                actionRes = R.string.unified_favorites_remove_remote_action,
                sourceNameRes = sourceNameRes(Sites.indexOf(site)),
                descriptionRes = R.string.unified_favorites_remove_remote_desc,
            )
        } else {
            null
        },
    )
}

/** 同时取消站内收藏时传给站点的附加标识：优先完整 gidText（哔咔 24 位 id），其次非空 token。 */
internal fun unifiedFavoriteRemoteExtra(gidText: String?, token: String?): String? = gidText ?: token?.takeIf { it.isNotBlank() }

/** 结果 → 列表是否刷新 + 顶部提示（资源 + 参数）。 */
internal data class UnifiedFavoriteRemoveDecision(
    val refresh: Boolean,
    @StringRes val messageRes: Int,
    val messageArgs: List<String> = emptyList(),
)

internal fun unifiedFavoriteRemoveDecision(
    title: String,
    result: FavoriteRemoval.Result,
): UnifiedFavoriteRemoveDecision = when (result) {
    is FavoriteRemoval.Result.LocalOnly -> UnifiedFavoriteRemoveDecision(
        refresh = true,
        messageRes = if (result.hiddenFromSync) {
            R.string.unified_favorites_removed_local_only
        } else {
            R.string.unified_favorites_removed
        },
        messageArgs = listOf(title),
    )
    FavoriteRemoval.Result.RemoteAndLocal -> UnifiedFavoriteRemoveDecision(
        refresh = true,
        messageRes = R.string.unified_favorites_removed,
        messageArgs = listOf(title),
    )
    is FavoriteRemoval.Result.Failed -> if (result.remoteCanceled) {
        // 站内已取消、本地清理未完成：刷新列表显示真实状态，不谎称完全成功，之后仍可长按重试。
        UnifiedFavoriteRemoveDecision(
            refresh = true,
            messageRes = R.string.unified_favorites_remove_remote_canceled_local_failed,
            messageArgs = listOf(title),
        )
    } else {
        val messageRes = when (result.kind) {
            FavoriteRemoval.FailureKind.UNSUPPORTED -> R.string.unified_favorites_remove_unsupported
            FavoriteRemoval.FailureKind.NOT_SIGNED_IN -> R.string.unified_favorites_remove_not_signed_in
            FavoriteRemoval.FailureKind.SITE_NOT_REMOVED -> R.string.unified_favorites_site_not_removed
            FavoriteRemoval.FailureKind.REQUEST_FAILED -> R.string.unified_favorites_remove_request_failed
            FavoriteRemoval.FailureKind.LOCAL_REMOVE_FAILED -> R.string.unified_favorites_remove_local_failed
            FavoriteRemoval.FailureKind.HIDDEN_MARK_FAILED -> R.string.unified_favorites_remove_hidden_mark_failed
        }
        UnifiedFavoriteRemoveDecision(refresh = false, messageRes = messageRes)
    }
}
