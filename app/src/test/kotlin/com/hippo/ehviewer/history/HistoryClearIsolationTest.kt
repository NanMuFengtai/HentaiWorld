package com.hippo.ehviewer.history

import com.ehviewer.core.model.SiteKey
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * #28「按来源清空历史」的 SQL 语义测试（主机侧真实 SQLite，schema 取自 EhDatabase v27）。
 *
 * 对应生产 `EhDB.clearHistoryInfo(site)` / `EhDB.clearHistoryRows(site)` 的
 * `DELETE FROM HISTORY WHERE SITE = :site`：只删该来源的 HISTORY 行；其它来源的历史，
 * 以及 GALLERIES、PROGRESS、LOCAL_FAVORITES、DOWNLOADS 一行都不能少。
 * （Room DAO 在 JVM 主机侧跑不起来，这里验的是同一 schema 上的 SQL 隔离语义。）
 */
class HistoryClearIsolationTest {
    private lateinit var conn: Connection
    private val schemaDir = File("../core/data/schemas/com.ehviewer.core.database.EhDatabase")

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        createSchema()
        exec("PRAGMA foreign_keys = ON")
    }

    @After
    fun tearDown() {
        conn.close()
    }

    @Test
    fun `按来源清历史只删该源 HISTORY 其它来源与进度收藏下载不动`() {
        insertFixture()
        assertEquals(1, countHistory(SiteKey.EH))
        assertEquals(1, countHistory(SiteKey.HITOMI))
        assertEquals(1, countHistory(SiteKey.PICACG))
        assertEquals(3, count("HISTORY"))

        clearHistory(SiteKey.EH)

        assertEquals(0, countHistory(SiteKey.EH))
        assertEquals(1, countHistory(SiteKey.HITOMI))
        assertEquals(1, countHistory(SiteKey.PICACG))
        assertEquals(2, count("HISTORY"))
        assertEquals("GALLERIES 元数据不能被清历史删掉", 3, count("GALLERIES"))
        assertEquals("阅读进度不能被清历史删掉", 3, count("PROGRESS"))
        assertEquals("收藏不能被清历史删掉", 1, count("LOCAL_FAVORITES"))
        assertEquals("下载不能被清历史删掉", 1, count("DOWNLOADS"))
        assertEquals(4, queryInt("SELECT PAGE FROM PROGRESS WHERE SITE = 'eh' AND GID = 100"))
        assertEquals(1, queryInt("SELECT COUNT(*) FROM LOCAL_FAVORITES WHERE SITE = 'eh' AND GID = 100"))
        assertEquals(1, queryInt("SELECT COUNT(*) FROM DOWNLOADS WHERE SITE = 'hitomi' AND GID = 200"))

        clearHistory(SiteKey.HITOMI)

        assertEquals(1, count("HISTORY"))
        assertEquals(1, countHistory(SiteKey.PICACG))
        assertEquals(0, countHistory(SiteKey.HITOMI))
        assertEquals(3, count("GALLERIES"))
        assertEquals(3, count("PROGRESS"))
        assertEquals(1, count("LOCAL_FAVORITES"))
        assertEquals(1, count("DOWNLOADS"))
        assertEquals(5, queryInt("SELECT PAGE FROM PROGRESS WHERE SITE = 'hitomi' AND GID = 200"))

        clearHistory(SiteKey.PICACG)

        assertEquals(0, count("HISTORY"))
        assertEquals(3, count("GALLERIES"))
        assertEquals(3, count("PROGRESS"))
        assertEquals(1, count("LOCAL_FAVORITES"))
        assertEquals(1, count("DOWNLOADS"))
        assertEquals(0, queryInt("SELECT COUNT(*) FROM pragma_foreign_key_check"))
    }

    @Test
    fun `同步墓碑只删早于墓碑时间的历史，同毫秒或更新行保留`() {
        insertGallery("eh", 1, "同毫秒")
        insertGallery("eh", 2, "更旧")
        insertGallery("eh", 3, "更新")
        insertHistory("eh", 1, 100)
        insertHistory("eh", 2, 200)
        insertHistory("eh", 3, 300)

        fun deleteBefore(site: String, gid: Long, before: Long): Int = conn.prepareStatement("DELETE FROM HISTORY WHERE SITE = ? AND GID = ? AND TIME < ?").use { ps ->
            ps.setString(1, site)
            ps.setLong(2, gid)
            ps.setLong(3, before)
            ps.executeUpdate()
        }

        assertEquals("TIME == 墓碑时间按重新加入保留", 0, deleteBefore("eh", 1, 100))
        assertEquals("TIME 早于墓碑才删除", 1, deleteBefore("eh", 2, 300))
        assertEquals("TIME 晚于墓碑必须保留", 0, deleteBefore("eh", 3, 200))
        assertEquals(0, deleteBefore("eh", 999, 1_000))
        assertEquals(2, count("HISTORY"))
        assertEquals(2, countHistory("eh"))
    }

    private fun insertFixture() {
        insertGallery(site = "eh", gid = 100, title = "E 本")
        insertGallery(site = "hitomi", gid = 200, title = "H 本")
        insertGallery(site = "picacg", gid = 300, title = "P 本", gidText = "65f7a1b2c3d4e5f6a7b8c9d0")
        insertHistory("eh", 100, 1000)
        insertHistory("hitomi", 200, 2000)
        insertHistory("picacg", 300, 3000)
        insertProgress("eh", 100, 4)
        insertProgress("hitomi", 200, 5)
        insertProgress("picacg", 300, 6, gidText = "65f7a1b2c3d4e5f6a7b8c9d0")
        exec("INSERT INTO LOCAL_FAVORITES (SITE, GID, TIME) VALUES ('eh', 100, 100)")
        exec("INSERT INTO DOWNLOADS (GID, STATE, LEGACY, TIME, LABEL, SITE) VALUES (200, 3, 0, 100, NULL, 'hitomi')")
    }

    private fun clearHistory(site: String) {
        conn.prepareStatement("DELETE FROM HISTORY WHERE SITE = ?").use {
            it.setString(1, site)
            it.executeUpdate()
        }
    }

    private fun countHistory(site: String): Int = conn.prepareStatement("SELECT COUNT(*) FROM HISTORY WHERE SITE = ?").use { ps ->
        ps.setString(1, site)
        ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
    }

    private fun count(table: String): Int = queryInt("SELECT COUNT(*) FROM `$table`")

    private fun queryInt(sql: String): Int = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> if (rs.next()) rs.getInt(1) else 0 }
    }

    private fun insertGallery(site: String, gid: Long, title: String, gidText: String? = null) {
        conn.prepareStatement(
            """INSERT INTO GALLERIES (GID, TOKEN, TITLE, TITLE_JPN, THUMB, CATEGORY, POSTED, UPLOADER,
               RATING, SIMPLE_TAGS, PAGES, SIMPLE_LANGUAGE, FAVORITE_SLOT, SITE, LOCAL_FAVORITED, GID_TEXT)
               VALUES (?, ?, ?, NULL, NULL, 1, NULL, NULL, 0.0, NULL, 20, NULL, -2, ?, 0, ?)""",
        ).use {
            it.setLong(1, gid)
            it.setString(2, "tok$gid")
            it.setString(3, title)
            it.setString(4, site)
            it.setString(5, gidText)
            it.executeUpdate()
        }
    }

    private fun insertHistory(site: String, gid: Long, time: Long) {
        conn.prepareStatement("INSERT INTO HISTORY (SITE, GID, TIME) VALUES (?, ?, ?)").use {
            it.setString(1, site)
            it.setLong(2, gid)
            it.setLong(3, time)
            it.executeUpdate()
        }
    }

    private fun insertProgress(site: String, gid: Long, page: Int, gidText: String? = null) {
        conn.prepareStatement("INSERT INTO PROGRESS (SITE, GID, PAGE, GID_TEXT) VALUES (?, ?, ?, ?)").use {
            it.setString(1, site)
            it.setLong(2, gid)
            it.setInt(3, page)
            it.setString(4, gidText)
            it.executeUpdate()
        }
    }

    private fun createSchema() {
        val schema = File(schemaDir, "27.json")
        val wanted = setOf("GALLERIES", "HISTORY", "PROGRESS", "LOCAL_FAVORITES", "DOWNLOADS", "DOWNLOAD_LABELS")
        val entities = Json.parseToJsonElement(schema.readText())
            .jsonObject["database"]!!.jsonObject["entities"]!!.jsonArray
        entities.forEach { entity ->
            val obj = entity.jsonObject
            val table = obj["tableName"]!!.jsonPrimitive.content
            if (table !in wanted) return@forEach
            exec(obj["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            obj["indices"]?.jsonArray.orEmpty().forEach { index ->
                exec(index.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
        }
    }

    private fun exec(sql: String) {
        conn.createStatement().use { it.execute(sql) }
    }
}
