package com.hippo.ehviewer.nhentai

import android.os.SystemClock
import com.ehviewer.core.source.RateLimit
import com.hippo.ehviewer.EhApplication.Companion.ktorClient
import com.hippo.ehviewer.error.HttpRateLimitException
import com.hippo.ehviewer.util.AppLog
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import java.io.IOException
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val nJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

/**
 * nhentai 的 v2 接口。
 *
 * 旧接口 /api/gallery/{id} 已废弃（返回 403 + "Use new API .../api/v2/docs"），
 * 新接口是 /api/v2/ 路径下的一套 REST，OpenAPI 在 https://nhentai.net/api/v2/openapi.json。
 *
 * 和 E 站最大的不同：详情接口一次就把全部页表和图片路径给全了，
 * 不需要 pToken、不需要逐页解析 HTML，图片 URL 直接拼出来。
 */
object NhentaiApi {
    const val BASE = "https://nhentai.net"
    const val PER_PAGE = 25

    const val MODE_LATEST = "latest"
    const val MODE_POPULAR = "popular"
    const val MODE_TAGGED = "tagged"
    const val MODE_SEARCH = "search"
    const val MODE_FAVORITES = "favorites"

    const val SORT_DATE = "date"
    const val SORT_POPULAR = "popular"

    /**
     * 热门的时间窗。v2 接口直接吃这三个值（2026-12-13 实测：
     * `sort=popular-today` 返回 total=500、首条与 `date` 不同；week/month 同理），
     * 所以不用像旧接口那样自己算时间段。
     */
    const val SORT_POPULAR_TODAY = "popular-today"
    const val SORT_POPULAR_WEEK = "popular-week"
    const val SORT_POPULAR_MONTH = "popular-month"

    /** 搜索结果页可选的排序（和 PicaComic 的 chips 一一对应，按显示顺序排）。 */
    val searchSorts = listOf(
        "最近" to SORT_DATE,
        "热门 | 今天" to SORT_POPULAR_TODAY,
        "热门 | 一周" to SORT_POPULAR_WEEK,
        "热门 | 本月" to SORT_POPULAR_MONTH,
        "热门 | 所有时间" to SORT_POPULAR,
    )

    /**
     * 请求令牌桶。
     *
     * 原来用的是「每两个请求至少隔 500ms」的硬间隔，防住了 429，但把正常翻页也一起拖慢了——
     * 用户点下一页要干等半秒。改成令牌桶：桶里常备 4 个令牌，用完按 3 个/秒补充。
     * 这样普通翻页（一秒一两个请求）完全无感，时间筛选那种一次连发十几个的会被压到安全速率。
     */
    private const val BUCKET_CAPACITY = 4
    private const val TOKENS_PER_SECOND = 3.0

    private val throttleLock = Mutex()
    private var tokens = BUCKET_CAPACITY.toDouble()
    private var lastRefillAt = 0L

    private suspend fun throttle() = throttleLock.withLock {
        var now = SystemClock.elapsedRealtime()
        if (lastRefillAt == 0L) lastRefillAt = now
        tokens = (tokens + (now - lastRefillAt) * TOKENS_PER_SECOND / 1000.0)
            .coerceAtMost(BUCKET_CAPACITY.toDouble())
        lastRefillAt = now
        while (tokens < 1.0) {
            delay(80)
            now = SystemClock.elapsedRealtime()
            tokens = (tokens + (now - lastRefillAt) * TOKENS_PER_SECOND / 1000.0)
                .coerceAtMost(BUCKET_CAPACITY.toDouble())
            lastRefillAt = now
        }
        tokens -= 1.0
    }

    private suspend fun getText(
        url: String,
        page: Int? = null,
        params: Map<String, String> = emptyMap(),
    ): String {
        var attempt = 0
        while (true) {
            throttle()
            val response = ktorClient.get(url) {
                page?.let { parameter("page", it) }
                params.forEach { (name, value) -> parameter(name, value) }
            }
            val text = response.bodyAsText()
            if (response.status == HttpStatusCode.TooManyRequests) {
                val retryAfterSeconds = nhentaiRetryAfterSeconds(
                    retryAfterHeader = response.headers["Retry-After"],
                    rateLimitResetHeader = response.headers["X-RateLimit-Reset"],
                    nowEpochSeconds = Clock.System.now().toEpochMilliseconds() / 1000,
                )
                if (attempt >= 2) throw nhentaiRateLimitException(retryAfterSeconds, text)
                // Retry-After 有的服务器不给，就按 2s / 4s 退避
                val wait = nhentaiRateLimitWaitMs(attempt, retryAfterSeconds)
                AppLog.w("NhentaiApi", "429 限流，${wait}ms 后重试（第 ${attempt + 1} 次）")
                delay(wait)
                attempt++
                continue
            }
            if (!response.status.isSuccess()) {
                throw IOException("HTTP ${response.status.value}: ${text.take(160)}")
            }
            return text
        }
    }

    suspend fun list(page: Int, perPage: Int = PER_PAGE): PagedGalleries = nJson.decodeFromString(getText("$BASE/api/v2/galleries", page, mapOf("per_page" to "$perPage")))

    suspend fun search(query: String, page: Int, sort: String = SORT_DATE): PagedGalleries = nJson.decodeFromString(
        getText("$BASE/api/v2/search", page, mapOf("query" to query, "sort" to sort)),
    )

    suspend fun tagged(tagId: Long, page: Int, sort: String = SORT_DATE): PagedGalleries = nJson.decodeFromString(
        getText(
            "$BASE/api/v2/galleries/tagged",
            page,
            mapOf("tag_id" to "$tagId", "sort" to sort),
        ),
    )

    /** 热门接口不给分页，一次返回一页。 */
    suspend fun popular(): List<GalleryItem> = nJson.decodeFromString(getText("$BASE/api/v2/galleries/popular"))

    suspend fun detail(id: Long): Detail = nJson.decodeFromString(getText("$BASE/api/v2/galleries/$id"))

    suspend fun tags(type: String = "tag", page: Int = 1, perPage: Int = 100): PagedTags = nJson.decodeFromString(
        getText("$BASE/api/v2/tags/$type", page, mapOf("per_page" to "$perPage")),
    )

    suspend fun cdn(): Cdn = nJson.decodeFromString(getText("$BASE/api/v2/cdn"))

    // ---- 登录相关 ----

    private suspend fun requestText(
        url: String,
        method: HttpMethod = HttpMethod.Get,
        page: Int? = null,
        params: Map<String, String> = emptyMap(),
        token: String? = null,
        body: String? = null,
    ): Pair<Int, String> {
        val response = ktorClient.request(url) {
            this.method = method
            page?.let { parameter("page", it) }
            params.forEach { (name, value) -> parameter(name, value) }
            token?.let { header("Authorization", "User $it") }
            if (body != null) {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
        return response.status.value to response.bodyAsText()
    }

    /**
     * 带登录态的请求。nhentai 用 `Authorization: User <access_token>` 这套 scheme
     * （不是 Bearer，也不是 Key）。
     * access_token 过期会返回 401，这里自动用 refresh_token 换一次再重试。
     */
    private suspend fun authedText(
        url: String,
        method: HttpMethod = HttpMethod.Get,
        page: Int? = null,
        params: Map<String, String> = emptyMap(),
    ): String {
        var token = NhentaiSession.accessToken()
        if (token.isBlank()) throw IOException("Not signed in")
        var result = requestText(url, method, page, params, token)
        if (result.first == 401) {
            token = NhentaiSession.refresh() ?: throw IOException("Session expired, sign in again")
            result = requestText(url, method, page, params, token)
        }
        if (result.first !in 200..299) throw IOException("HTTP ${result.first}: ${result.second.take(160)}")
        return result.second
    }

    suspend fun refresh(refreshToken: String): TokenResponse {
        val body = nJson.encodeToString(RefreshBody(refreshToken))
        val (status, text) = requestText("$BASE/api/v2/auth/refresh", HttpMethod.Post, body = body)
        if (status !in 200..299) throw IOException("HTTP $status: ${text.take(160)}")
        return nJson.decodeFromString(text)
    }

    suspend fun me(token: String? = null): User {
        val text = if (token != null) {
            val (status, body) = requestText("$BASE/api/v2/user", token = token)
            if (status !in 200..299) throw IOException("HTTP $status: ${body.take(120)}")
            body
        } else {
            authedText("$BASE/api/v2/user")
        }
        return nJson.decodeFromString(text)
    }

    suspend fun favorites(page: Int, perPage: Int = PER_PAGE): PagedGalleries = nJson.decodeFromString(
        authedText("$BASE/api/v2/favorites", page = page, params = mapOf("per_page" to "$perPage")),
    )

    suspend fun favoriteState(galleryId: Long): FavoriteState = nJson.decodeFromString(authedText("$BASE/api/v2/galleries/$galleryId/favorite"))

    suspend fun setFavorite(galleryId: Long, favorited: Boolean): FavoriteState = nJson.decodeFromString(
        authedText(
            "$BASE/api/v2/galleries/$galleryId/favorite",
            method = if (favorited) HttpMethod.Post else HttpMethod.Delete,
        ),
    )

    @Serializable
    private data class RefreshBody(val refresh_token: String)

    @Serializable
    data class TokenResponse(
        val access_token: String = "",
        val refresh_token: String = "",
        val user: User? = null,
    )

    @Serializable
    data class User(
        val id: Long = 0,
        val username: String = "",
        val email: String? = null,
        val avatar_url: String? = null,
    )

    @Serializable
    data class FavoriteState(
        val favorited: Boolean = false,
        val num_favorites: Int? = null,
    )

    @Serializable
    data class PagedGalleries(
        val result: List<GalleryItem> = emptyList(),
        val num_pages: Int = 0,
        val per_page: Int = PER_PAGE,
        val total: Long = 0,
    )

    @Serializable
    data class GalleryItem(
        val id: Long,
        val media_id: String = "",
        val english_title: String = "",
        val japanese_title: String? = null,
        val thumbnail: String = "",
        val thumbnail_width: Int = 0,
        val thumbnail_height: Int = 0,
        val num_pages: Int = 0,
        val num_favorites: Int = 0,
    ) {
        val title: String
            get() = english_title.ifBlank { japanese_title.orEmpty() }
    }

    @Serializable
    data class Detail(
        val id: Long,
        val media_id: String = "",
        val title: Title = Title(),
        val cover: Cover = Cover(),
        val thumbnail: Cover = Cover(),
        val scanlator: String? = null,
        val upload_date: Long = 0,
        val tags: List<Tag> = emptyList(),
        val num_pages: Int = 0,
        val num_favorites: Int = 0,
        val pages: List<Page> = emptyList(),
    ) {
        val displayTitle: String
            get() = title.pretty.ifBlank { title.english.ifBlank { title.japanese.orEmpty() } }
    }

    @Serializable
    data class Title(
        val english: String = "",
        val japanese: String? = null,
        val pretty: String = "",
    )

    @Serializable
    data class Cover(
        val path: String = "",
        val width: Int = 0,
        val height: Int = 0,
    )

    @Serializable
    data class Page(
        val number: Int = 0,
        val path: String = "",
        val width: Int = 0,
        val height: Int = 0,
        val thumbnail: String = "",
        val thumbnail_width: Int = 0,
        val thumbnail_height: Int = 0,
    )

    @Serializable
    data class Tag(
        val id: Long = 0,
        val type: String = "",
        val name: String = "",
        val slug: String = "",
        val url: String = "",
        val count: Long = 0,
    )

    @Serializable
    data class PagedTags(
        val result: List<Tag> = emptyList(),
        val num_pages: Int = 0,
        val per_page: Int = 100,
        val total: Long = 0,
    )

    @Serializable
    data class Cdn(
        val image_servers: List<String> = emptyList(),
        val thumb_servers: List<String> = emptyList(),
    )
}

internal fun nhentaiRetryAfterSeconds(
    retryAfterHeader: String?,
    rateLimitResetHeader: String?,
    nowEpochSeconds: Long,
): Long? = RateLimit.parseHeaders(retryAfterHeader, rateLimitResetHeader, nowEpochSeconds)

internal fun nhentaiRateLimitWaitMs(attempt: Int, retryAfterSeconds: Long?): Long {
    val fromHeader = retryAfterSeconds?.let { seconds ->
        if (seconds > Long.MAX_VALUE / 1000) Long.MAX_VALUE else seconds * 1000
    }
    return (fromHeader ?: (2_000L shl attempt.coerceAtMost(20))).coerceIn(1_000L, 15_000L)
}

internal fun nhentaiRateLimitException(retryAfterSeconds: Long?, body: String): HttpRateLimitException = HttpRateLimitException(retryAfterSeconds, "HTTP 429: ${body.take(120)}")

/**
 * 图床域名。
 *
 * 优先用 /api/v2/cdn 返回的列表，拿不到就用官方那四个备用域名。
 * 服务端偶发给出 `1t.webp.webp` 这种双扩展名路径，这里统一规范成单扩展名。
 */
object NhentaiCdn {
    private val defaultImage = listOf(
        "https://i1.nhentai.net",
        "https://i2.nhentai.net",
        "https://i3.nhentai.net",
        "https://i4.nhentai.net",
    )
    private val defaultThumb = listOf(
        "https://t1.nhentai.net",
        "https://t2.nhentai.net",
        "https://t3.nhentai.net",
        "https://t4.nhentai.net",
    )

    @Volatile
    private var imageServers: List<String> = defaultImage

    @Volatile
    private var thumbServers: List<String> = defaultThumb

    @Volatile
    private var refreshed = false

    suspend fun refresh() {
        if (refreshed) return
        runCatching { NhentaiApi.cdn() }.onSuccess { cdn ->
            cdn.image_servers.takeIf { it.isNotEmpty() }?.let { imageServers = it }
            cdn.thumb_servers.takeIf { it.isNotEmpty() }?.let { thumbServers = it }
            refreshed = true
        }
    }

    fun image(path: String) = build(imageServers, path)

    fun thumb(path: String) = build(thumbServers, path)

    /** 按顺序尝试全部图床，前一个挂了就换下一个。 */
    fun imageCandidates(path: String): List<String> = imageServers.map { build(listOf(it), path) }

    fun thumbCandidates(path: String): List<String> = thumbServers.map { build(listOf(it), path) }

    private fun build(servers: List<String>, path: String): String {
        val server = servers.first().trimEnd('/')
        // 路径直接用服务端给的，不要自作聪明去改扩展名：
        // 封面真实路径就是 cover.webp.webp，去掉一层反而 404。
        return "$server/${path.trimStart('/')}"
    }

    /** `galleries/1/2t.webp.webp` -> `galleries/1/2t.webp` */
    fun normalize(path: String): String {
        val parts = path.split('.')
        return if (parts.size >= 3 && parts[parts.size - 1] == parts[parts.size - 2]) {
            parts.dropLast(1).joinToString(".")
        } else {
            path
        }
    }
}
