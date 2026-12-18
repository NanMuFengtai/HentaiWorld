package com.ehviewer.core.source.htmanga

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HtmangaParserTest {
    // ---------- 列表页 ----------

    @Test
    fun listParsesComicCards() {
        val page = HtmangaParser.parseList(LIST_HTML)
        assertEquals(2, page.comics.size)

        val first = page.comics[0]
        assertEquals("410062", first.id)
        assertEquals("(C93) [まりも屋 (もりまりも)] 聖女ジャンヌメイドでご奉仕 (Fate／Grand Order) [中国翻訳]", first.title)
        assertEquals(26, first.pages)
        assertEquals("2026-12-06", first.postedAt)
        assertEquals("/photos-index-aid-410062.html", first.path)
        // 封面是协议相对地址，必须补成 https
        assertEquals("https://t4.qy0.ru/data/t/4100/62/17964921136819586.webp", first.coverUrl)

        assertEquals("410061", page.comics[1].id)
        assertEquals(52, page.comics[1].pages)
        assertNull(first.chapterCount)
    }

    @Test
    fun listParsesCollectionChapterCountWithoutFakingPages() {
        val html = """
            <li class="li gallary_item">
              <div class="pic_box cate-9">
                <a href="/photos-index-aid-404191.html" title="AI-jison"><img src="//t4.qy0.ru/data/t/3718/71/x.webp" /><span class="sr_tags"><span class="sr_ctag">合集</span></span></a>
              </div>
              <div class="info">
                <div class="title"><a href="/photos-index-aid-404191.html" title="AI-jison">AI-jison</a></div>
                <div class="info_col">6話，更新於2026-12-16</div>
              </div>
            </li>
        """.trimIndent()
        val comic = HtmangaParser.parseList(html).comics.single()
        assertEquals("404191", comic.id)
        assertEquals(0, comic.pages)
        assertEquals(6, comic.chapterCount)
    }

    @Test
    fun listParsesPagination() {
        val page = HtmangaParser.parseList(LIST_HTML)
        assertEquals(2, page.currentPage)
        assertEquals(15396, page.lastPage)
    }

    @Test
    fun emptyListPageGivesNoComics() {
        val page = HtmangaParser.parseList(EMPTY_HTML)
        assertTrue(page.comics.isEmpty())
        assertEquals(1, page.currentPage)
        assertNull(page.lastPage)
    }

    @Test
    fun captchaPageDoesNotCrashAndGivesNothing() {
        val page = HtmangaParser.parseList(CAPTCHA_HTML)
        assertTrue(page.comics.isEmpty())
        assertNull(page.lastPage)
    }

    // ---------- 详情页 ----------

    @Test
    fun detailParsesMetadata() {
        val detail = HtmangaParser.parseDetail(DETAIL_HTML)
        assertEquals("410084", detail.id)
        assertEquals("[BANANA☆COMIC(プラウドバナナ)]ゴブリン性畜3", detail.title)
        assertEquals("https://t4.qy0.ru/data/t/4100/84/17964943351584273.webp", detail.coverUrl)
        assertEquals("同人誌／漢化", detail.category)
        assertEquals(62, detail.pageCount)
        assertEquals("HonkakuNTR", detail.uploader)
        assertTrue("プラウドバナナ" in detail.tags)
        assertTrue(detail.tags.size >= 5)
    }

    @Test
    fun detailParsesThumbnailsAndTheirPagination() {
        val detail = HtmangaParser.parseDetail(DETAIL_HTML)
        assertEquals(2, detail.thumbnails.size)
        assertEquals("https://t4.qy0.ru/data/t/4100/84/17964943351584273.webp", detail.thumbnails[0])
        assertEquals(1, detail.thumbPage)
        assertEquals(6, detail.thumbLastPage)
    }

    @Test
    fun detailOnBrokenHtmlReturnsDefaultsInsteadOfThrowing() {
        val detail = HtmangaParser.parseDetail("<html><body><div class=\"userwrap\"><h2>只有标题")
        assertEquals("只有标题", detail.title)
        assertNull(detail.coverUrl)
        assertEquals(0, detail.pageCount)
        assertTrue(detail.tags.isEmpty())
        assertTrue(detail.thumbnails.isEmpty())
    }

    // ---------- 阅读页（图片表） ----------

    @Test
    fun galleryParsesSignedImageUrls() {
        val images = HtmangaParser.parseGalleryImages(GALLERY_HTML)
        assertEquals(8, images.size)
        assertTrue(images.all { it.startsWith("https://img") })
        assertTrue(images.all { it.contains("?verify=") })
        // 顺序必须和页面一致（001、002、003…），阅读器靠它排页
        assertTrue(images[0].endsWith("001.webp?verify=1796515200-icC5F4UWRQoqlFfadQ573MI-2CXiwSwIp85U1jyPRXE"))
        assertTrue(images[1].contains("/002.webp"))
    }

    @Test
    fun galleryWithoutImagesGivesEmptyList() {
        assertTrue(HtmangaParser.parseGalleryImages(CAPTCHA_HTML).isEmpty())
        assertTrue(HtmangaParser.parseGalleryImages("").isEmpty())
    }

    @Test
    fun galleryAcceptsRealWorldFileNamesWithPrefixesAndUnderscores() {
        // 2026-12-17 实抓 412138/412032/414440 等页面里的文件名形态；
        // 旧正则只认纯数字文件名，会把这些整本解析成 0 张或 1 张。
        val html = """
            var imglist = [{ url: fast_img_host+\"//img5.qy0.ru/data/4121/38/220260731_001.jpg?verify=1797487200-aaa\", caption: \"[001]\"},
            { url: fast_img_host+\"//img5.qy0.ru/data/4120/32/01_1.webp?verify=1797487200-bbb\", caption: \"[002]\"},
            { url: fast_img_host+\"//img5.qy0.ru/data/4144/40/001_00000001.webp?verify=1797487200-ccc\", caption: \"[003]\"},
            { url: fast_img_host+\"//img5.qy0.ru/data/3631/42/image_000.jpg?verify=1797487200-ddd\", caption: \"[004]\"},
            { url: fast_img_host+\"//img5.qy0.ru/data/3541/16/h001.jpg?verify=1797487200-eee\", caption: \"[005]\"},
            { url: fast_img_host+\"//img5.qy0.ru/themes/weitu/images/bg/shoucang.jpg\", caption: \"[广告]\"}];
        """.trimIndent()
        val images = HtmangaParser.parseGalleryImages(html)
        assertEquals(
            listOf(
                "https://img5.qy0.ru/data/4121/38/220260731_001.jpg?verify=1797487200-aaa",
                "https://img5.qy0.ru/data/4120/32/01_1.webp?verify=1797487200-bbb",
                "https://img5.qy0.ru/data/4144/40/001_00000001.webp?verify=1797487200-ccc",
                "https://img5.qy0.ru/data/3631/42/image_000.jpg?verify=1797487200-ddd",
                "https://img5.qy0.ru/data/3541/16/h001.jpg?verify=1797487200-eee",
            ),
            images,
        )
    }

    @Test
    fun galleryPlaceholderIsNotAnImage() {
        val placeholder = """
            var imglist = [{ url: fast_img_host+\"/themes/weitu/images/bg/shoucang.jpg\", caption: \"喜歡紳士漫畫的同學請加入收藏哦！\"}];
        """.trimIndent()
        assertTrue(HtmangaParser.parseGalleryImages(placeholder).isEmpty())
    }

    // ---------- 合集章节 ----------

    @Test
    fun detailParsesCollectionChapterIdsInOrder() {
        val html = """
            <div class="addtags">
              <a class="tagshow" data-chid="371871" href="/photos-slide-aid-371871-sid-404191.html" title="第1話《A》 239P">第1話 A</a>
              <a class="tagshow" data-chid="363142" href="/photos-slide-aid-363142-sid-404191.html" title="第2話《B》 81P">第2話 B</a>
              <a class="tagshow" data-chid="371871" href="/photos-slide-aid-371871-sid-404191.html" title="dup">dup</a>
              <a id="reader-btn" href="/photos-slide-aid-371871-sid-404191.html">開始閱讀</a>
              <a class="tagshow" data-chid="111111" href="/photos-slide-aid-999999-sid-404191.html">href 不匹配的不认</a>
              <a data-chid="362259" href="/photos-index-aid-362259.html">非 slide 链接不认</a>
            </div>
        """.trimIndent()
        assertEquals(listOf("371871", "363142"), HtmangaParser.parseChapterIds(html))
    }

    @Test
    fun collectionDetailParsesChapterPagesAndTotal() {
        // 2026-12-18 实抓 404191 详情页的章节链接（标题带「N P + 日期」）
        val html = """
            <div class="userwrap">
              <div class="uwconn">
                <label>分類：單行本／漢化／合集</label><label>章節：6 話</label>
              </div>
              <a class="tagshow" data-chid="371871" href="/photos-slide-aid-371871-sid-404191.html" title="第1話《[AI-jison] Part1~2》 239P 2026-07-17">第1話</a>
              <a class="tagshow" data-chid="363142" href="/photos-slide-aid-363142-sid-404191.html" title="第2話《[AI-jison] SEX》 81P 2026-06-01">第2話</a>
              <a class="tagshow" data-chid="363143" href="/photos-slide-aid-363143-sid-404191.html" title="第3話《[AI-jison] 部屋》 96P 2026-06-01">第3話</a>
              <a class="tagshow" data-chid="362259" href="/photos-slide-aid-362259-sid-404191.html" title="第4話《[AI-jison] 卒業》 84P 2026-05-26">第4話</a>
              <a class="tagshow" data-chid="362260" href="/photos-slide-aid-362260-sid-404191.html" title="第5話《[AI-jison] 廊下》 222P 2026-05-26">第5話</a>
              <a class="tagshow" data-chid="354116" href="/photos-slide-aid-354116-sid-404191.html" title="第6話《[AI-jison] 妹》 118P 2026-04-04">第6話</a>
            </div>
        """.trimIndent()
        assertEquals(
            listOf(
                HtmangaChapter("371871", 239),
                HtmangaChapter("363142", 81),
                HtmangaChapter("363143", 96),
                HtmangaChapter("362259", 84),
                HtmangaChapter("362260", 222),
                HtmangaChapter("354116", 118),
            ),
            HtmangaParser.parseChapters(html),
        )
        assertEquals(840, HtmangaParser.parseChapterTotalPages(html))
    }

    @Test
    fun chapterTotalRefusesIncompleteOrUnpagedCollections() {
        val missingOneChapter = """
            <label>章節：3 話</label>
            <a class="tagshow" data-chid="1" href="/photos-slide-aid-1-sid-9.html" title="第1話 10P 2026-01-01">a</a>
            <a class="tagshow" data-chid="2" href="/photos-slide-aid-2-sid-9.html" title="第2話 20P 2026-01-02">b</a>
        """.trimIndent()
        assertNull(HtmangaParser.parseChapterTotalPages(missingOneChapter))

        val oneChapterWithoutPages = """
            <label>章節：2 話</label>
            <a class="tagshow" data-chid="1" href="/photos-slide-aid-1-sid-9.html" title="第1話 10P 2026-01-01">a</a>
            <a class="tagshow" data-chid="2" href="/photos-slide-aid-2-sid-9.html" title="第2話">b</a>
        """.trimIndent()
        assertNull(HtmangaParser.parseChapterTotalPages(oneChapterWithoutPages))

        assertNull(HtmangaParser.parseChapterTotalPages(DETAIL_HTML))
    }

    @Test
    fun singleBookDetailHasNoCollectionChapters() {
        assertTrue(HtmangaParser.parseChapterIds(DETAIL_HTML).isEmpty())
        assertTrue(HtmangaParser.parseChapterIds("").isEmpty())
    }

    // ---------- 地址归一化 ----------

    @Test
    fun resolveUrlHandlesProtocolRelativeAndPath() {
        // 详情页封面是四个斜杠
        assertEquals("https://t4.qy0.ru/a.webp", HtmangaParser.resolveUrl("////t4.qy0.ru/a.webp"))
        assertEquals("https://t4.qy0.ru/a.webp", HtmangaParser.resolveUrl("//t4.qy0.ru/a.webp"))
        assertEquals("https://www.wnacg.com/photos-index-aid-1.html", HtmangaParser.resolveUrl("/photos-index-aid-1.html"))
        assertEquals("http://x.test/a.jpg", HtmangaParser.resolveUrl("http://x.test/a.jpg"))
        assertNull(HtmangaParser.resolveUrl(null))
        assertNull(HtmangaParser.resolveUrl("   "))
    }

    // ---------- 实体与坏标记 ----------

    @Test
    fun entitiesAreDecoded() {
        val html = """
            <li class="li gallary_item">
              <div class="pic_box"><a href="/photos-index-aid-7.html"><img src="//h.test/data/t/1/2/3.webp"></a></div>
              <div class="info">
                <div class="title"><a title="A &amp; B &#39;C&#39;">A &amp; B</a></div>
                <div class="info_col">3張圖片，創建於2026-12-06</div>
              </div>
            </li>
        """.trimIndent()
        val comic = HtmangaParser.parseList(html).comics.single()
        assertEquals("A & B 'C'", comic.title)
        assertEquals(3, comic.pages)
    }

    @Test
    fun unclosedTagsStillParseTheList() {
        val html = "<ul><li class=\"li gallary_item\"><div class=\"pic_box\">" +
            "<a href=\"/photos-index-aid-9.html\"><img src=\"//h.test/data/t/1/2/9.webp\"></a>" +
            "<div class=\"info\"><div class=\"info_col\">5張圖片，創建於2026-12-05</div>"
        val page = HtmangaParser.parseList(html)
        assertEquals(1, page.comics.size)
        assertEquals("9", page.comics.single().id)
        assertEquals(5, page.comics.single().pages)
    }
}
