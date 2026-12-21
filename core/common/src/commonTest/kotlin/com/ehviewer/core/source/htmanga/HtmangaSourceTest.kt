package com.ehviewer.core.source.htmanga

import com.ehviewer.core.source.QueryMode
import com.ehviewer.core.source.SourceCapability
import com.ehviewer.core.source.SourceException
import com.ehviewer.core.source.SourceHttp
import com.ehviewer.core.source.SourceQuery
import com.ehviewer.core.source.SourceResponse
import com.ehviewer.core.source.SourceTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.Instant

/** 记录 URL、按地址返回假 HTML 的 SourceHttp。 */
private class FakeHttp(private val handler: suspend (url: String) -> SourceResponse) : SourceHttp {
    val urls = mutableListOf<String>()

    override suspend fun get(url: String, headers: Map<String, String>, range: LongRange?): SourceResponse {
        urls += url
        return handler(url)
    }
}

private fun htmlResponse(
    text: String,
    status: Int = 200,
): SourceResponse = SourceResponse(
    status = status,
    body = text.encodeToByteArray(),
    headers = mapOf("content-type" to "text/html; charset=utf-8"),
)

private const val BASE = "https://www.wnacg.com"

class HtmangaSourceTest {
    private fun source(handler: suspend (url: String) -> SourceResponse) = HtmangaSource(FakeHttp(handler).also { http = it }, BASE)

    private lateinit var http: FakeHttp

    // ---------- 列表：最新 ----------

    @Test
    fun latestPageParsesGalleriesAndPaging() = runHtmangaTest {
        val source = source { htmlResponse(LIST_HTML) }
        val page = source.list(SourceQuery(mode = QueryMode.LATEST))
        assertEquals(listOf("$BASE/albums-index-page-1.html"), http.urls)
        assertEquals(2, page.galleries.size)
        val first = page.galleries[0]
        assertEquals("410062", first.id)
        assertEquals("(C93) [まりも屋 (もりまりも)] 聖女ジャンヌメイドでご奉仕 (Fate／Grand Order) [中国翻訳]", first.title)
        assertEquals("https://t4.qy0.ru/data/t/4100/62/17964921136819586.webp", first.cover?.primaryUrl)
        assertEquals(26, first.pageCount)
        assertNull(first.chapterCount)
        assertEquals(Instant.parse("2026-12-06T00:00:00Z"), first.publishedAt)
        assertTrue(page.hasMore)
    }

    @Test
    fun latestPageKeepsCollectionChapterCountWithoutInventingPages() = runHtmangaTest {
        val list = """
            <li class="li gallary_item">
              <div class="pic_box"><a href="/photos-index-aid-404191.html"><img src="//t4.qy0.ru/data/t/1.webp" /></a></div>
              <div class="info">
                <div class="title"><a href="/photos-index-aid-404191.html" title="AI-jison">AI-jison</a></div>
                <div class="info_col">6話，更新於2026-12-16</div>
              </div>
            </li>
        """.trimIndent()
        val source = source { htmlResponse(list) }
        val gallery = source.list(SourceQuery(mode = QueryMode.LATEST)).galleries.single()
        assertEquals(0, gallery.pageCount)
        assertEquals(6, gallery.chapterCount)
    }

    @Test
    fun latestNextPageUsesPageNumber() = runHtmangaTest {
        val source = source { htmlResponse(LIST_HTML) }
        source.list(SourceQuery(mode = QueryMode.LATEST, page = 1))
        assertEquals(listOf("$BASE/albums-index-page-2.html"), http.urls)
    }

    // ---------- 搜索 ----------

    @Test
    fun searchEncodesKeywordAndUsesSearchPath() = runHtmangaTest {
        val source = source { htmlResponse(LIST_HTML) }
        val page = source.list(SourceQuery(mode = QueryMode.SEARCH, text = "漢化 test"))
        assertEquals(
            listOf("$BASE/search/?q=%E6%BC%A2%E5%8C%96%20test&f=_all&s=create_time_DESC&syn=yes"),
            http.urls,
        )
        assertEquals(2, page.galleries.size)
    }

    @Test
    fun searchSecondPageUsesIndexPhpWithP() = runHtmangaTest {
        val source = source { htmlResponse(LIST_HTML) }
        source.list(SourceQuery(mode = QueryMode.SEARCH, text = "abc", page = 1))
        assertEquals(
            listOf("$BASE/search/index.php?q=abc&m=&syn=yes&f=_all&s=create_time_DESC&p=2"),
            http.urls,
        )
    }

    @Test
    fun blankSearchDoesNotRequest() = runHtmangaTest {
        val source = source { htmlResponse(LIST_HTML) }
        val page = source.list(SourceQuery(mode = QueryMode.SEARCH, text = "   "))
        assertTrue(page.galleries.isEmpty())
        assertTrue(http.urls.isEmpty())
    }

    // ---------- 分类 ----------

    @Test
    fun categoryFirstPageUsesCatePath() = runHtmangaTest {
        val source = source { htmlResponse(LIST_HTML) }
        source.list(SourceQuery(mode = QueryMode.TAGS, tags = listOf(SourceTag("cate", "1"))))
        assertEquals(listOf("$BASE/albums-index-cate-1.html"), http.urls)
    }

    @Test
    fun categoryNextPageUsesPageCate() = runHtmangaTest {
        val source = source { htmlResponse(LIST_HTML) }
        source.list(SourceQuery(mode = QueryMode.TAGS, tags = listOf(SourceTag("cate", "1")), page = 1))
        assertEquals(listOf("$BASE/albums-index-page-2-cate-1.html"), http.urls)
    }

    @Test
    fun unknownCategoryReturnsEmptyWithoutRequest() = runHtmangaTest {
        val source = source { htmlResponse(LIST_HTML) }
        val page = source.list(SourceQuery(mode = QueryMode.TAGS, tags = listOf(SourceTag("cate", "不存在的分类"))))
        assertTrue(page.galleries.isEmpty())
        assertTrue(http.urls.isEmpty())
    }

    // ---------- 详情 ----------

    @Test
    fun detailMergesDetailMetadataWithImageList() = runHtmangaTest {
        val source = source { url ->
            if (url.contains("photos-gallery-aid-")) htmlResponse(GALLERY_HTML) else htmlResponse(DETAIL_HTML)
        }
        val detail = source.detail("410084")
        assertEquals(
            listOf(
                "$BASE/photos-index-page-1-aid-410084.html",
                "$BASE/photos-gallery-aid-410084.html",
            ),
            http.urls,
        )
        assertEquals("410084", detail.gallery.id)
        assertEquals("[BANANA☆COMIC(プラウドバナナ)]ゴブリン性畜3", detail.gallery.title)
        assertEquals("同人誌／漢化", detail.gallery.kind)
        assertEquals("HonkakuNTR", detail.uploader)
        // 页数以图片表为准
        assertEquals(8, detail.gallery.pageCount)
        assertEquals(8, detail.pages.size)
        assertTrue(detail.pages.all { it.primaryUrl.startsWith("https://img5.qy0.ru/") })
        // 没有防盗链，别给阅读器塞 Referer
        assertTrue(detail.pages.all { it.headers.isEmpty() })
        assertTrue(detail.gallery.tags.any { it.name == "プラウドバナナ" })
    }

    @Test
    fun collectionTotalPagesUsesOneDetailRequest() = runHtmangaTest {
        val source = source { htmlResponse(collectionDetail) }
        assertEquals(4, source.collectionTotalPages("404191"))
        assertEquals(listOf("$BASE/photos-index-page-1-aid-404191.html"), http.urls)
    }

    @Test
    fun collectionTotalPagesIsNullForSingleBook() = runHtmangaTest {
        val source = source { htmlResponse(DETAIL_HTML) }
        assertNull(source.collectionTotalPages("410084"))
        assertEquals(listOf("$BASE/photos-index-page-1-aid-410084.html"), http.urls)
    }

    @Test
    fun detailPicksUpRelatedIds() = runHtmangaTest {
        val relatedBlock = """
            <div class="ar_wrap">
              <a class="ar_item" href="/photos-index-aid-410067.html">A</a>
              <a class="ar_item" href="/photos-index-aid-410069.html">B</a>
              <a class="ar_item" href="/photos-index-aid-410067.html">A dup</a>
            </div>
        """.trimIndent()
        val source = source { url ->
            when {
                url.contains("photos-gallery-aid-") -> htmlResponse(GALLERY_HTML)
                else -> htmlResponse(DETAIL_HTML + relatedBlock)
            }
        }
        val detail = source.detail("410084")
        assertEquals(listOf("410067", "410069"), detail.relatedIds)
    }

    @Test
    fun detailWithoutImagesRaisesParse() = runHtmangaTest {
        val source = source { url ->
            if (url.contains("photos-gallery-aid-")) htmlResponse(CAPTCHA_HTML) else htmlResponse(DETAIL_HTML)
        }
        assertFailsWith<SourceException.Parse> { source.detail("410084") }
    }

    // ---------- 合集本 / 逐图清单兜底（2026-12-17 实抓 404191、412455） ----------

    private val placeholderGallery = """
        document.writeln("var imglist = [{ url: fast_img_host+\"/themes/weitu/images/bg/shoucang.jpg\", caption: \"喜歡紳士漫畫的同學請加入收藏哦！\"}];");
    """.trimIndent()

    private val collectionDetail = """
        <div id="bodywrap" class="userwrap">
          <h2>[AI-jison] 合集样本</h2>
          <div class="asTBcell uwconn">
            <label>分類：單行本／漢化／合集</label><label>章節：2 話</label><label>編號：wnacg404191</label>
            <div class="addtags">
              <a class="tagshow" data-chid="371871" href="/photos-slide-aid-371871-sid-404191.html" title="第1話《A》 2P">第1話 A</a>
              <a class="tagshow" data-chid="363142" href="/photos-slide-aid-363142-sid-404191.html" title="第2話《B》 2P">第2話 B</a>
            </div>
          </div>
        </div>
    """.trimIndent()

    private fun itemScript(vararg paths: String): String = paths.joinToString(
        prefix = """$(document).ready(function(){ mReader.initData({"page_url":[""",
        separator = ",",
        postfix = """]});});""",
    ) { "\"http://img5.qy0.ru/$it\"" }

    @Test
    fun detailFlattensCollectionChaptersThroughItemScripts() = runHtmangaTest {
        val chapter1 = itemScript(
            "data/3718/71/001.webp?verify=1-a",
            "data/3718/71/002_00000002.webp?verify=1-b",
        )
        val chapter2 = itemScript(
            "data/3631/42/image_000.jpg?verify=2-a",
            "data/3631/42/image_001.jpg?verify=2-b",
        )
        val source = source { url ->
            when {
                url.endsWith("/photos-gallery-aid-404191.html") -> htmlResponse(placeholderGallery)
                url.endsWith("/photos-item-aid-371871.html") -> htmlResponse(chapter1)
                url.endsWith("/photos-item-aid-363142.html") -> htmlResponse(chapter2)
                else -> htmlResponse(collectionDetail)
            }
        }
        val detail = source.detail("404191")
        assertEquals(
            listOf(
                "$BASE/photos-index-page-1-aid-404191.html",
                "$BASE/photos-gallery-aid-404191.html",
                "$BASE/photos-item-aid-371871.html",
                "$BASE/photos-item-aid-363142.html",
            ),
            http.urls,
        )
        assertEquals(
            listOf(
                "https://img5.qy0.ru/data/3718/71/001.webp?verify=1-a",
                "https://img5.qy0.ru/data/3718/71/002_00000002.webp?verify=1-b",
                "https://img5.qy0.ru/data/3631/42/image_000.jpg?verify=2-a",
                "https://img5.qy0.ru/data/3631/42/image_001.jpg?verify=2-b",
            ),
            detail.pages.map { it.primaryUrl },
        )
        // 合集页数按全部章节图片数；不新增章节模型，阅读顺序就是一册连续页
        assertEquals(4, detail.gallery.pageCount)
        assertEquals("404191", detail.gallery.id)
    }

    @Test
    fun detailFallsBackToItemScriptForSingleBook() = runHtmangaTest {
        val item = itemScript(
            "data/4100/84/220260731_001.jpg?verify=3-a",
            "data/4100/84/220260731_002.jpg?verify=3-b",
        )
        val source = source { url ->
            when {
                url.endsWith("/photos-gallery-aid-410084.html") -> htmlResponse(placeholderGallery)
                url.endsWith("/photos-item-aid-410084.html") -> htmlResponse(item)
                else -> htmlResponse(DETAIL_HTML)
            }
        }
        val detail = source.detail("410084")
        assertEquals(
            listOf(
                "$BASE/photos-index-page-1-aid-410084.html",
                "$BASE/photos-gallery-aid-410084.html",
                "$BASE/photos-item-aid-410084.html",
            ),
            http.urls,
        )
        assertEquals(
            listOf(
                "https://img5.qy0.ru/data/4100/84/220260731_001.jpg?verify=3-a",
                "https://img5.qy0.ru/data/4100/84/220260731_002.jpg?verify=3-b",
            ),
            detail.pages.map { it.primaryUrl },
        )
        assertEquals(2, detail.gallery.pageCount)
    }

    @Test
    fun collectionChapterWithoutImagesRaisesParse() = runHtmangaTest {
        val source = source { url ->
            when {
                url.endsWith("/photos-gallery-aid-404191.html") -> htmlResponse(placeholderGallery)
                url.endsWith("/photos-item-aid-371871.html") -> htmlResponse(itemScript("data/3718/71/001.webp?verify=1-a"))
                url.endsWith("/photos-item-aid-363142.html") -> htmlResponse("""mReader.initData({"page_url":[]});""")
                else -> htmlResponse(collectionDetail)
            }
        }
        val error = assertFailsWith<SourceException.Parse> { source.detail("404191") }
        assertTrue(error.message.orEmpty().contains("363142"))
    }

    // ---------- 失败路径 ----------

    @Test
    fun captchaPageRaisesParse() = runHtmangaTest {
        val source = source { htmlResponse(CAPTCHA_HTML) }
        assertFailsWith<SourceException.Parse> {
            source.list(SourceQuery(mode = QueryMode.LATEST))
        }
    }

    @Test
    fun emptyListPageIsNotAnError() = runHtmangaTest {
        val source = source { htmlResponse(EMPTY_HTML) }
        val page = source.list(SourceQuery(mode = QueryMode.LATEST))
        assertTrue(page.galleries.isEmpty())
        assertFalse(page.hasMore)
    }

    @Test
    fun notFoundRaisesNotFound() = runHtmangaTest {
        val source = source { htmlResponse("not found", status = 404) }
        assertFailsWith<SourceException.NotFound> {
            source.list(SourceQuery(mode = QueryMode.LATEST))
        }
    }

    @Test
    fun unsupportedModeRaisesUnsupported() = runHtmangaTest {
        val source = source { htmlResponse(LIST_HTML) }
        val error = assertFailsWith<SourceException.Unsupported> {
            source.list(SourceQuery(mode = QueryMode.POPULAR))
        }
        assertEquals(SourceCapability.SEARCH, error.capability)
    }

    @Test
    fun rateLimitedCarriesHeaderSecondsAndDefaultsNull() = runHtmangaTest {
        val withHeader = FakeHttp {
            SourceResponse(429, ByteArray(0), mapOf("retry-after" to "9"))
        }
        val error = assertFailsWith<SourceException.RateLimited> {
            HtmangaSource(withHeader, BASE).list(SourceQuery(mode = QueryMode.LATEST))
        }
        assertEquals(9L, error.retryAfterSeconds)

        val withoutHeader = assertFailsWith<SourceException.RateLimited> {
            HtmangaSource(FakeHttp { SourceResponse(429, ByteArray(0)) }, BASE)
                .list(SourceQuery(mode = QueryMode.LATEST))
        }
        assertNull(withoutHeader.retryAfterSeconds)
    }

    @Test
    fun rateLimitedParsesHttpDateWithInjectedClock() = runHtmangaTest {
        val http = FakeHttp {
            SourceResponse(429, ByteArray(0), mapOf("retry-after" to "Tue, 14 Nov 2023 22:13:45 GMT"))
        }
        val error = assertFailsWith<SourceException.RateLimited> {
            HtmangaSource(http, BASE, clock = { 1_700_000_000L })
                .list(SourceQuery(mode = QueryMode.LATEST))
        }
        assertEquals(25L, error.retryAfterSeconds)
    }
}
