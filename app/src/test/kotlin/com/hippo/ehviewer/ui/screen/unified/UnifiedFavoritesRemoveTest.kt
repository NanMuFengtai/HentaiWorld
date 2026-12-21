package com.hippo.ehviewer.ui.screen.unified

import com.ehviewer.core.i18n.R
import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.Sites
import com.hippo.ehviewer.favorites.FavoriteRemoval
import com.hippo.ehviewer.favorites.FavoriteRemoval.FailureKind
import com.hippo.ehviewer.favorites.FavoriteRemoval.Result
import com.hippo.ehviewer.ui.common.sourceNameRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 统一收藏取消：六源选项矩阵、纯本地/同步源说明、结果消息与刷新决策。 */
class UnifiedFavoritesRemoveTest {

    private val pureLocal = listOf(SiteKey.HITOMI, SiteKey.HTMANGA)
    private val syncOnly = listOf(SiteKey.EH)
    private val remoteCapable = listOf(SiteKey.NHENTAI, SiteKey.JM, SiteKey.PICACG)
    private val allSources = pureLocal + syncOnly + remoteCapable

    @Test
    fun `六源选项矩阵只有三个可站内取消的源多出次选项`() {
        allSources.forEach { site ->
            // 安全默认动作永远存在且排第一。
            assertEquals(UnifiedFavoriteRemoveMode.LocalOnly, unifiedFavoriteRemoveModes(site).first())
            assertEquals(site in remoteCapable, UnifiedFavoriteRemoveMode.LocalAndRemote in unifiedFavoriteRemoveModes(site))
            // 与数据层公开口径一致。
            assertEquals(site in remoteCapable, FavoriteRemoval.canRemoveRemote(site))
        }
        remoteCapable.forEach { site ->
            assertEquals(
                listOf(UnifiedFavoriteRemoveMode.LocalOnly, UnifiedFavoriteRemoveMode.LocalAndRemote),
                unifiedFavoriteRemoveModes(site),
            )
        }
        (pureLocal + syncOnly).forEach { site ->
            assertEquals(listOf(UnifiedFavoriteRemoveMode.LocalOnly), unifiedFavoriteRemoveModes(site))
        }
    }

    @Test
    fun `弹窗说明区分同步源与纯本地并把来源名带进次选项`() {
        (syncOnly + remoteCapable).forEach { site ->
            val plan = unifiedFavoriteRemoveDialogPlan(site)
            assertEquals(R.string.unified_favorites_remove_local_only, plan.localOnlyActionRes)
            assertEquals(R.string.unified_favorites_remove_local_only_sync_explain, plan.localOnlyExplanationRes)
        }
        pureLocal.forEach { site ->
            val plan = unifiedFavoriteRemoveDialogPlan(site)
            assertEquals(R.string.unified_favorites_remove_local_only, plan.localOnlyActionRes)
            assertEquals(R.string.unified_favorites_remove_local_only_plain_explain, plan.localOnlyExplanationRes)
            assertNull(plan.remoteOption)
        }
        syncOnly.forEach { site -> assertNull(unifiedFavoriteRemoveDialogPlan(site).remoteOption) }

        val expectedNames = mapOf(
            SiteKey.NHENTAI to sourceNameRes(Sites.NHENTAI),
            SiteKey.JM to sourceNameRes(Sites.JM),
            SiteKey.PICACG to sourceNameRes(Sites.PICACG),
        )
        remoteCapable.forEach { site ->
            val option = unifiedFavoriteRemoveDialogPlan(site).remoteOption
            assertNotNull(site, option)
            assertEquals(R.string.unified_favorites_remove_remote_action, option?.actionRes)
            assertEquals(expectedNames[site], option?.sourceNameRes)
            assertEquals(R.string.unified_favorites_remove_remote_desc, option?.descriptionRes)
        }
        assertEquals(R.string.search_source_nhentai, expectedNames[SiteKey.NHENTAI])
        assertEquals(R.string.search_source_jm, expectedNames[SiteKey.JM])
        assertEquals(R.string.search_source_picacg, expectedNames[SiteKey.PICACG])
    }

    @Test
    fun `站内取消额外标识优先完整gid再非空token`() {
        assertEquals("0001363528", unifiedFavoriteRemoteExtra("0001363528", "token-ignored"))
        assertEquals("token", unifiedFavoriteRemoteExtra(null, "token"))
        assertNull(unifiedFavoriteRemoteExtra(null, "   "))
        assertNull(unifiedFavoriteRemoteExtra(null, null))
    }

    @Test
    fun `仅本地成功消息按是否同步源区分且刷新`() {
        val synced = unifiedFavoriteRemoveDecision("作品A", Result.LocalOnly(hiddenFromSync = true))
        assertTrue(synced.refresh)
        assertEquals(R.string.unified_favorites_removed_local_only, synced.messageRes)
        assertEquals(listOf("作品A"), synced.messageArgs)

        val plain = unifiedFavoriteRemoveDecision("作品B", Result.LocalOnly(hiddenFromSync = false))
        assertTrue(plain.refresh)
        assertEquals(R.string.unified_favorites_removed, plain.messageRes)
        assertEquals(listOf("作品B"), plain.messageArgs)
    }

    @Test
    fun `站内同时取消成功消息与仅本地成功区分`() {
        val decision = unifiedFavoriteRemoveDecision("作品C", Result.RemoteAndLocal)
        assertTrue(decision.refresh)
        assertEquals(R.string.unified_favorites_removed, decision.messageRes)
        assertEquals(listOf("作品C"), decision.messageArgs)
    }

    @Test
    fun `普通失败按原因映射人话且不刷新`() {
        val expected = mapOf(
            FailureKind.UNSUPPORTED to R.string.unified_favorites_remove_unsupported,
            FailureKind.NOT_SIGNED_IN to R.string.unified_favorites_remove_not_signed_in,
            FailureKind.SITE_NOT_REMOVED to R.string.unified_favorites_site_not_removed,
            FailureKind.REQUEST_FAILED to R.string.unified_favorites_remove_request_failed,
            FailureKind.LOCAL_REMOVE_FAILED to R.string.unified_favorites_remove_local_failed,
            FailureKind.HIDDEN_MARK_FAILED to R.string.unified_favorites_remove_hidden_mark_failed,
        )
        FailureKind.entries.forEach { kind ->
            val decision = unifiedFavoriteRemoveDecision(
                "作品D",
                Result.Failed(kind = kind, reason = "数据层原因"),
            )
            assertFalse(kind.name, decision.refresh)
            assertEquals(kind.name, expected.getValue(kind), decision.messageRes)
            assertTrue(kind.name, decision.messageArgs.isEmpty())
        }
    }

    @Test
    fun `站内已取消但本地清理失败要求刷新且不谎称完全成功`() {
        listOf(FailureKind.LOCAL_REMOVE_FAILED, FailureKind.HIDDEN_MARK_FAILED).forEach { kind ->
            val decision = unifiedFavoriteRemoveDecision(
                "作品E",
                Result.Failed(kind = kind, reason = "清理失败", remoteCanceled = true),
            )
            assertTrue(kind.name, decision.refresh)
            assertEquals(
                kind.name,
                R.string.unified_favorites_remove_remote_canceled_local_failed,
                decision.messageRes,
            )
            assertEquals(listOf("作品E"), decision.messageArgs)
        }
    }
}
