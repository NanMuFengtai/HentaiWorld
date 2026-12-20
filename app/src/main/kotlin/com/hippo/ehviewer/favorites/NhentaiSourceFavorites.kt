package com.hippo.ehviewer.favorites

import com.ehviewer.core.model.SiteKey
import com.hippo.ehviewer.nhentai.NhentaiApi
import com.hippo.ehviewer.nhentai.NhentaiSession
import kotlinx.coroutines.CancellationException

/**
 * nhentai 的站内收藏。
 *
 * 鉴权是 `Authorization: User <access_token>`（不是 Bearer），`POST` 收藏 / `DELETE` 取消，
 * 两个接口都回 `{"favorited": bool}`，所以「现在到底收没收」以响应为准，不靠本地猜。
 * token 过期由 [NhentaiApi.authedText] 内部 refresh 一次，这里不重试。
 */
class NhentaiSourceFavorites(
    private val gateway: NhentaiFavoritesGateway = LiveNhentaiFavoritesGateway,
    private val signedIn: () -> Boolean = { NhentaiSession.isSignedIn },
) : SourceFavorites {

    override val source: String = SiteKey.NHENTAI

    override suspend fun isFavorite(galleryId: Long, extra: String?): Boolean {
        requireSignedIn()
        return call { gateway.state(galleryId) }
    }

    override suspend fun add(galleryId: Long, title: String, extra: String?): Boolean {
        requireSignedIn()
        return call { gateway.set(galleryId, favorited = true) }
    }

    override suspend fun remove(galleryId: Long, extra: String?): Boolean {
        requireSignedIn()
        // 接口回的是「现在是否已收藏」，取反才是「现在是否已移出」
        return call { !gateway.set(galleryId, favorited = false) }
    }

    override suspend fun list(page: Int): List<FavoriteItem> {
        requireSignedIn()
        val safePage = page.coerceAtLeast(1)
        return call {
            gateway.page(safePage).map { (id, title) -> FavoriteItem(galleryId = id, title = title) }
        }
    }

    override suspend fun fetchPage(page: Int): FavoriteBatch {
        requireSignedIn()
        val safePage = page.coerceAtLeast(1)
        val result = call { gateway.pageInfo(safePage) }
        return FavoriteBatch(
            items = result.items.map { (id, title) -> FavoriteItem(galleryId = id, title = title) },
            hasMore = result.hasMore ?: result.items.isNotEmpty(),
        )
    }

    private fun requireSignedIn() {
        if (!signedIn()) throw FavoritesNotSignedInException(source, "nhentai 还没登录")
    }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: FavoritesNotSignedInException) {
        throw e
    } catch (e: Throwable) {
        throw FavoritesRequestException(source, "nhentai 收藏请求失败：${e.message ?: e.javaClass.simpleName}", e)
    }
}

/** 收藏接口缝：生产走 [NhentaiApi]，单测塞假的。 */
interface NhentaiFavoritesGateway {
    suspend fun state(galleryId: Long): Boolean

    /** @return 操作后是否已收藏 */
    suspend fun set(galleryId: Long, favorited: Boolean): Boolean

    /** @return (galleryId, 标题) */
    suspend fun page(page: Int): List<Pair<Long, String>>

    /**
     * 带结束信号的一页。默认实现复用 [page] 但 `hasMore = null`（未知），
     * 由调用方按「非空即可能还有」兜底；生产实现用 `num_pages` 给出准确值。
     */
    suspend fun pageInfo(page: Int): NhentaiFavoritesPage = NhentaiFavoritesPage(items = page(page), hasMore = null)
}

/** nhentai 收藏的一页；[hasMore] 为 null 表示网关没提供结束信号。 */
data class NhentaiFavoritesPage(
    val items: List<Pair<Long, String>>,
    val hasMore: Boolean?,
)

/** nhentai 返回 `num_pages` 时以它为准；没有元数据时只要还有条就继续翻，空页自然结束。 */
internal fun nhentaiFavoritesHasMore(page: Int, numPages: Int, itemCount: Int): Boolean = when {
    itemCount == 0 -> false
    numPages > 0 -> page < numPages
    else -> true
}

object LiveNhentaiFavoritesGateway : NhentaiFavoritesGateway {

    override suspend fun state(galleryId: Long): Boolean = NhentaiApi.favoriteState(galleryId).favorited

    override suspend fun set(galleryId: Long, favorited: Boolean): Boolean = NhentaiApi.setFavorite(galleryId, favorited).favorited

    override suspend fun page(page: Int): List<Pair<Long, String>> = NhentaiApi.favorites(page).result.map {
        it.id to it.english_title.ifBlank { it.japanese_title.orEmpty() }
    }

    override suspend fun pageInfo(page: Int): NhentaiFavoritesPage {
        val paged = NhentaiApi.favorites(page)
        val items = paged.result.map { it.id to it.english_title.ifBlank { it.japanese_title.orEmpty() } }
        return NhentaiFavoritesPage(
            items = items,
            hasMore = nhentaiFavoritesHasMore(page, paged.num_pages, items.size),
        )
    }
}
