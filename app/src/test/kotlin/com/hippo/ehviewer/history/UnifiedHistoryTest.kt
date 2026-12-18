package com.hippo.ehviewer.history

import com.ehviewer.core.model.SiteKey
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 统一历史（只读聚合）的单元测试。
 *
 * 三条线分开验：
 * 1. **合并规则**（排序 / 去重 / 过滤 / 分页）——纯函数，边界最多，必须逐条钉住；
 * 2. **三家 JSON 源**——真的写到临时目录、真的按生产那份解析器读回来；
 * 3. **E 站**——真的建一份 SQLite 库（DDL 取自 `core/data/schemas/…/27.json`），
 *    用生产同一条 [EH_HISTORY_SQL] 查、用生产同一个映射函数转。
 *
 * 为什么 E 站不直接调 `EhDB`：`EhDB` 依赖 Android（Room / appCtx），hostTest 跑不起来。
 * 所以这里验的是「SQL + 映射」，Room 那一层（`unifiedHistoryRows` 的游标搬运）
 * 由设备/仪器侧覆盖——搬运代码不含业务判断，SQL 和映射才是会错的地方。
 */
class UnifiedHistoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private var conn: Connection? = null

    @After
    fun tearDown() {
        conn?.close()
    }

    // ---------- 一、合并规则 ----------

    @Test
    fun `合并后按时间倒序，同一本只留最新一条`() {
        val entries = listOf(
            entry(SiteKey.EH, "100", time = 1000),
            entry(SiteKey.NHENTAI, "200", time = 3000),
            // 同一本被记了两次（打开详情一次、翻页一次），留新的
            entry(SiteKey.EH, "100", time = 5000, page = 9),
            entry(SiteKey.JM, "300", time = 2000),
        )

        val merged = mergeHistory(entries, sources = null, offset = 0, limit = 10)

        assertEquals(listOf("eh:100", "nhentai:200", "jm:300"), merged.map { it.key })
        // 去重留下的是时间更大那条，页码也得是最新的
        assertEquals(5000L, merged.first().updatedAt)
        assertEquals(9, merged.first().page)
        assertEquals(3, historyCount(entries, sources = null))
    }

    @Test
    fun `sources 过滤只留指定源`() {
        val entries = listOf(
            entry(SiteKey.EH, "1", time = 3),
            entry(SiteKey.NHENTAI, "2", time = 2),
            entry(SiteKey.JM, "3", time = 1),
            entry(SiteKey.PICACG, "4", time = 4),
        )

        assertEquals(
            listOf("nhentai:2", "jm:3"),
            mergeHistory(entries, setOf(SiteKey.NHENTAI, SiteKey.JM), 0, 10).map { it.key },
        )
        assertEquals(2, historyCount(entries, setOf(SiteKey.NHENTAI, SiteKey.JM)))
        // 集合里塞一个不存在的源不算错，只是少几条
        assertEquals(1, mergeHistory(entries, setOf(SiteKey.EH, "hitomi"), 0, 10).size)
    }

    @Test
    fun `分页稳定，第二页不重复第一条`() {
        // 时间全部相同：不稳定排序在这里一定会漏条/重复。
        // id 补零，好让「排序兜底键」的顺序和数字顺序一致，断言才看得出分页是按顺序切的。
        val entries = (1..10).map { entry(SiteKey.EH, "%02d".format(it), time = 1000) }

        val page1 = mergeHistory(entries, null, 0, 4)
        val page2 = mergeHistory(entries, null, 4, 4)
        val page3 = mergeHistory(entries, null, 8, 4)

        assertEquals(4, page1.size)
        assertEquals(4, page2.size)
        assertEquals(2, page3.size)
        val keys = (page1 + page2 + page3).map { it.key }
        assertEquals(10, keys.toSet().size)
        assertEquals(listOf("eh:01", "eh:02", "eh:03", "eh:04"), page1.map { it.key })
        // offset 超出长度：空列表，不抛
        assertTrue(mergeHistory(entries, null, 99, 10).isEmpty())
        // limit 0
        assertTrue(mergeHistory(entries, null, 0, 0).isEmpty())
    }

    @Test
    fun `空输入返回空列表`() {
        assertTrue(mergeHistory(emptyList(), null, 0, 20).isEmpty())
        assertEquals(0, historyCount(emptyList(), null))
    }

    @Test
    fun `一个源读失败不影响其它源`() = runBlocking {
        val bad = object : UnifiedHistorySource {
            override val source = SiteKey.JM
            override suspend fun entries(limit: Int): List<UnifiedHistoryEntry> = error("JSON 坏了")
        }
        val good = object : UnifiedHistorySource {
            override val source = SiteKey.EH
            override suspend fun entries(limit: Int): List<UnifiedHistoryEntry> = listOf(entry(SiteKey.EH, "1", time = 7))
        }

        val result = UnifiedHistory.recentFrom(listOf(bad, good), offset = 0, limit = 10)

        assertEquals(listOf("eh:1"), result.map { it.key })
    }

    @Test
    fun `provider 的取消异常原样向上传播而不是当空结果`() = runBlocking {
        val cancel = CancellationException("切源取消")
        var calls = 0
        val cancelled = object : UnifiedHistorySource {
            override val source = SiteKey.EH
            override suspend fun entries(limit: Int): List<UnifiedHistoryEntry> {
                calls++
                throw cancel
            }
        }
        val later = object : UnifiedHistorySource {
            override val source = SiteKey.NHENTAI
            override suspend fun entries(limit: Int): List<UnifiedHistoryEntry> = listOf(entry(SiteKey.NHENTAI, "1", time = 1))
        }
        val providers = listOf(cancelled, later)

        assertSame(cancel, runCatching { UnifiedHistory.recentFrom(providers, 0, 10) }.exceptionOrNull())
        assertSame(cancel, runCatching { UnifiedHistory.recentFrom(providers, 0, 10, setOf(SiteKey.EH)) }.exceptionOrNull())
        assertSame(cancel, runCatching { UnifiedHistory.searchFrom(providers, "测试", 0, 10) }.exceptionOrNull())
        assertSame(cancel, runCatching { UnifiedHistory.countFrom(providers) }.exceptionOrNull())
        assertEquals("取消后不应继续读后续 provider", 4, calls)
    }

    @Test
    fun `Room provider 混放多源时按来源筛选不会把整个 provider 过滤掉`() = runBlocking {
        // EhHistorySource 的 provider.source 固定是 eh，但它返回的 entry.source 可以是
        // hitomi / htmanga（Room HISTORY 就混放这些来源）。以前按 provider.source 预筛，
        // 筛 hitomi 时整个 Room provider 被丢掉，结果和计数都变 0。
        val room = object : UnifiedHistorySource {
            override val source = SiteKey.EH
            override suspend fun entries(limit: Int): List<UnifiedHistoryEntry> = listOf(
                entry(SiteKey.EH, "1", time = 5000),
                entry(SiteKey.HITOMI, "2", time = 4000),
                entry(SiteKey.HTMANGA, "3", time = 3000),
            ).take(limit)
        }
        val providers = listOf(room)

        assertEquals(
            listOf("hitomi:2"),
            UnifiedHistory.recentFrom(providers, 0, 10, setOf(SiteKey.HITOMI)).map { it.key },
        )
        assertEquals(
            listOf("htmanga:3"),
            UnifiedHistory.searchFrom(providers, "测试", 0, 10, setOf(SiteKey.HTMANGA)).map { it.key },
        )
        assertEquals(1, UnifiedHistory.countFrom(providers, setOf(SiteKey.HITOMI)))
        assertEquals(2, UnifiedHistory.countFrom(providers, setOf(SiteKey.HITOMI, SiteKey.HTMANGA)))
        assertEquals(3, UnifiedHistory.countFrom(providers, null))
    }

    @Test
    fun `关键词搜索先去重再按标题多词与或 id 匹配`() {
        val entries = listOf(
            entry(SiteKey.EH, "100", time = 1000).copy(title = "古老的标题"),
            // 同一 key 的较新一条标题改过：旧标题不应再被关键词命中
            entry(SiteKey.EH, "100", time = 2000).copy(title = "New Title"),
            entry(SiteKey.NHENTAI, "200", time = 1500).copy(title = "new world"),
            entry(SiteKey.JM, "300", time = 3000).copy(title = "New World Order"),
        )

        assertTrue(mergeHistory(entries, null, 0, 10, "古老").isEmpty())
        assertEquals(
            listOf("jm:300", "eh:100", "nhentai:200"),
            mergeHistory(entries, null, 0, 10, "NEW").map { it.key },
        )
        assertEquals(
            listOf("eh:100"),
            mergeHistory(entries, null, 0, 10, "new title").map { it.key },
        )
        assertEquals(
            listOf("jm:300"),
            mergeHistory(entries, null, 0, 10, "ORDER").map { it.key },
        )
        assertEquals(
            listOf("eh:100"),
            mergeHistory(entries, null, 0, 10, "100").map { it.key },
        )
        assertTrue(mergeHistory(entries, null, 0, 10, "new missing").isEmpty())
        assertEquals(3, mergeHistory(entries, null, 0, 10, "  ").size)
    }

    @Test
    fun `清空标记持久化并只阻挡不晚于清空时刻的回填`() = runBlocking {
        val file = File(tmp.root, "history/clear-marks.tsv")
        val marks = HistoryClearMarks(file)
        assertTrue(marks.shouldBackfill(SiteKey.HITOMI, 100L))

        marks.markCleared(listOf(SiteKey.HITOMI), 5_000L)
        assertFalse(marks.shouldBackfill(SiteKey.HITOMI, 5_000L))
        assertFalse(marks.shouldBackfill(SiteKey.HITOMI, 4_999L))
        assertTrue(marks.shouldBackfill(SiteKey.HITOMI, 5_001L))
        assertTrue("其它来源不受影响", marks.shouldBackfill(SiteKey.HTMANGA, 100L))

        val reloaded = HistoryClearMarks(file)
        assertFalse("标记已落盘，重启后仍生效", reloaded.shouldBackfill(SiteKey.HITOMI, 5_000L))
        assertTrue(reloaded.shouldBackfill(SiteKey.HITOMI, 5_001L))

        // 更早的清空时刻不能把标记往回拨
        reloaded.markCleared(listOf(SiteKey.HITOMI), 4_000L)
        assertFalse(reloaded.shouldBackfill(SiteKey.HITOMI, 4_500L))

        reloaded.markCleared(listOf(SiteKey.HITOMI, SiteKey.HTMANGA), 6_000L)
        val afterSecondClear = HistoryClearMarks(file)
        assertFalse(afterSecondClear.shouldBackfill(SiteKey.HITOMI, 6_000L))
        assertFalse(afterSecondClear.shouldBackfill(SiteKey.HTMANGA, 5_999L))
        assertTrue(afterSecondClear.shouldBackfill(SiteKey.HTMANGA, 6_001L))
    }

    // ---------- 二、三家 JSON 源（真临时文件） ----------

    @Test
    fun `三家的 JSON 历史都能读出统一条目`() {
        val nhentai = file(
            "nhentai/history.json",
            """[{"id":101,"title":"N 本","thumbnail":"galleries/101/thumb.webp","pages":20,"timestamp":5000,"lastPage":3}]""",
        )
        val jm = file(
            "jm/history.json",
            """[{"albumId":202,"title":"J 本","chapterId":7,"chapterName":"第七話","chapterSort":7,
               "chapters":9,"pages":40,"timestamp":4000,"lastPage":5}]""",
        )
        val picacg = file(
            "picacg/history.json",
            """[{"id":"65f7a1b2c3d4e5f6a7b8c9d0","chapter":"2","title":"P 本","pages":30,"timestamp":6000,"lastPage":1}]""",
        )

        val n = readNhentaiHistory(nhentai).single()
        assertEquals(SiteKey.NHENTAI, n.source)
        assertEquals("101", n.galleryId)
        assertEquals(101L, n.gid)
        assertEquals(3, n.page)
        assertEquals(20, n.total)
        assertEquals(5000L, n.updatedAt)
        assertEquals("https://t1.nhentai.net/galleries/101/thumb.webp", n.coverUrl)

        val j = readJmHistory(jm).single()
        assertEquals(SiteKey.JM, j.source)
        assertEquals("202", j.galleryId)
        assertEquals("7", j.chapterId)
        assertEquals(5, j.page)
        assertEquals(40, j.total)
        assertEquals("https://cdn-msp3.18comic.vip/media/albums/202.jpg", j.coverUrl)
        assertEquals(7, j.chapterNumber)
        assertTrue(j.hasProgress)

        val p = readPicacgHistory(picacg).single()
        assertEquals(SiteKey.PICACG, p.source)
        // 哔咔的 id 是 24 位 ObjectId：galleryId 必须是原文（GID 只有前 15 位，反推不回来）
        assertEquals("65f7a1b2c3d4e5f6a7b8c9d0", p.galleryId)
        assertTrue("gid 应该是 id 前 15 位转成的 Long", p.gid > 0)
        assertEquals("2", p.chapterId)
        assertEquals(1, p.page)
        assertNull(p.coverUrl)
        assertEquals(2, p.chapterNumber)
        assertTrue(p.hasProgress)
    }

    @Test
    fun `封面地址转换不把空值变成错误 URL，已是完整 URL 的原样保留`() {
        assertNull(nhentaiCoverUrl(null))
        assertNull(nhentaiCoverUrl("   "))
        assertEquals(
            "https://example.test/thumb.webp",
            nhentaiCoverUrl("https://example.test/thumb.webp"),
        )
        assertEquals(
            "https://t1.nhentai.net/galleries/9/thumb.webp",
            nhentaiCoverUrl("galleries/9/thumb.webp"),
        )
    }

    @Test
    fun `JSON 文件不存在或坏掉按空处理不崩`() {
        assertTrue(readNhentaiHistory(File(tmp.root, "没有这个文件.json")).isEmpty())
        val broken = file("jm/history.json", "{ 这不是 JSON")
        assertTrue(readJmHistory(broken).isEmpty())
    }

    // ---------- 三、E 站：真实 SQLite + 生产同一条 SQL ----------

    @Test
    fun `E 站历史用生产 SQL 在真实 SQLite 上查出统一条目`() = runBlocking {
        val db = tmp.newFile("eh.db")
        conn = DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").also { createSchema(it) }
        val c = conn!!

        insertGallery(c, site = SiteKey.EH, gid = 100, title = "E 本", token = "tok100", pages = 30, thumb = "ehkey.webp")
        insertGallery(c, site = SiteKey.HITOMI, gid = 200, title = "H 本", token = "tok200", pages = 12)
        insertGallery(c, site = SiteKey.PICACG, gid = 7, title = "P 本", token = "", pages = 8, gidText = "65f7a1b2c3d4e5f6a7b8c9d0")
        // 站点隔离后的复合主键：两站同 gid 必须能共存
        insertGallery(
            c,
            site = SiteKey.HITOMI,
            gid = 100,
            title = "H 同号本",
            token = "tokH",
            pages = 5,
            thumb = "https://tn.hitomi.la/100.webp",
        )

        insertHistory(c, SiteKey.EH, 100, time = 1000)
        insertHistory(c, SiteKey.HITOMI, 100, time = 3000)
        insertHistory(c, SiteKey.PICACG, 7, time = 2000)
        // 书被删了、历史还在（孤儿）：JOIN GALLERIES 要把它丢掉
        insertHistory(c, SiteKey.JM, 999, time = 9000)

        c.prepareStatement("INSERT INTO PROGRESS (SITE, GID, PAGE, GID_TEXT) VALUES (?, ?, ?, NULL)").use {
            it.setString(1, SiteKey.EH)
            it.setLong(2, 100)
            it.setInt(3, 4)
            it.executeUpdate()
        }

        val rows = queryHistoryRows(c, limit = 10)

        assertEquals(3, rows.size) // 孤儿那条不进结果
        assertEquals(listOf(SiteKey.HITOMI, SiteKey.PICACG, SiteKey.EH), rows.map { it.site })
        val eh = rows.last()
        assertEquals(4, eh.page) // PROGRESS 的页码 join 进来了
        assertEquals(30, eh.pages)
        assertEquals("tok100", eh.token)

        val entries = rows.map(::ehHistoryEntry)
        // 哔咔那行要能用 GALLERIES.GID_TEXT 还原出完整 id
        assertEquals("65f7a1b2c3d4e5f6a7b8c9d0", entries[1].galleryId)
        assertEquals(2000L, entries[1].updatedAt)
        // E 站有 token（回详情要用），coverUrl 留空（THUMB 是 key 不是 URL）
        assertEquals("tok100", entries[2].token)
        assertNull(entries[2].coverUrl)
        assertEquals("ehkey.webp", entries[2].thumbKey)
        assertTrue(entries[2].hasProgress)
        assertFalse(entries[0].hasProgress)
        // hitomi 写入的完整封面 URL 归 coverUrl，不再当成 E 站的相对 key
        assertEquals("https://tn.hitomi.la/100.webp", entries[0].coverUrl)
        assertNull(entries[0].thumbKey)
    }

    // ---------- 夹具工具 ----------

    private fun entry(source: String, id: String, time: Long, page: Int = 0) = UnifiedHistoryEntry(
        source = source,
        siteIndex = 0,
        galleryId = id,
        gid = id.toLongOrNull() ?: 0,
        title = "测试 $id",
        page = page,
        total = 10,
        updatedAt = time,
    )

    private fun file(relative: String, content: String): File = File(tmp.root, relative).apply {
        parentFile?.mkdirs()
        writeText(content)
    }

    private fun createSchema(c: Connection) {
        val schema = File("../core/data/schemas/com.ehviewer.core.database.EhDatabase/27.json")
        val wanted = setOf("GALLERIES", "HISTORY", "PROGRESS")
        val entities = kotlinx.serialization.json.Json.parseToJsonElement(schema.readText())
            .jsonObject["database"]!!.jsonObject["entities"]!!.jsonArray
        entities.forEach { entity ->
            val obj = entity.jsonObject
            val table = obj["tableName"]!!.jsonPrimitive.content
            if (table !in wanted) return@forEach
            c.createStatement().use {
                it.execute(obj["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
            obj["indices"]?.jsonArray.orEmpty().forEach { idx ->
                c.createStatement().use {
                    it.execute(idx.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
        }
    }

    private fun insertGallery(
        c: Connection,
        site: String,
        gid: Long,
        title: String,
        token: String,
        pages: Int,
        gidText: String? = null,
        thumb: String? = null,
    ) {
        c.prepareStatement(
            """INSERT INTO GALLERIES (GID, TOKEN, TITLE, TITLE_JPN, THUMB, CATEGORY, POSTED, UPLOADER,
               RATING, SIMPLE_TAGS, PAGES, SIMPLE_LANGUAGE, FAVORITE_SLOT, SITE, LOCAL_FAVORITED, GID_TEXT)
               VALUES (?, ?, ?, NULL, ?, 1, NULL, NULL, 4.5, NULL, ?, NULL, -2, ?, 0, ?)""",
        ).use {
            it.setLong(1, gid)
            it.setString(2, token)
            it.setString(3, title)
            it.setString(4, thumb)
            it.setInt(5, pages)
            it.setString(6, site)
            it.setString(7, gidText)
            it.executeUpdate()
        }
    }

    private fun insertHistory(c: Connection, site: String, gid: Long, time: Long) {
        c.prepareStatement("INSERT INTO HISTORY (SITE, GID, TIME) VALUES (?, ?, ?)").use {
            it.setString(1, site)
            it.setLong(2, gid)
            it.setLong(3, time)
            it.executeUpdate()
        }
    }

    /** 跑生产那条 [EH_HISTORY_SQL]，把行搬成 [UnifiedHistoryRow]（与 `EhDB.unifiedHistoryRows` 同样的取列）。 */
    private fun queryHistoryRows(c: Connection, limit: Int): List<UnifiedHistoryRow> {
        val rows = mutableListOf<UnifiedHistoryRow>()
        c.prepareStatement(EH_HISTORY_SQL).use { ps ->
            ps.setInt(1, limit)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    rows += UnifiedHistoryRow(
                        site = rs.getString("SITE") ?: SiteKey.EH,
                        gid = rs.getLong("GID"),
                        time = rs.getLong("TIME"),
                        page = rs.getInt("PAGE"),
                        pages = rs.getInt("PAGES"),
                        title = rs.getString("TITLE"),
                        token = rs.getString("TOKEN"),
                        thumb = rs.getString("THUMB"),
                        gidText = rs.getString("GID_TEXT"),
                        hasProgress = rs.getBoolean("HAS_PROGRESS"),
                    )
                }
            }
        }
        return rows
    }
}
