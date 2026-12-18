package com.hippo.ehviewer.data

import com.ehviewer.core.database.SEARCH_MIGRATION_2_3_STATEMENTS
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * SearchDatabase 2 → 3 迁移测试（主机侧，跑真实 SQLite）。
 *
 * v3 只给独立库加一张 `local_suggestions` 表，不改原 `suggestions`：旧库全站搜索词
 * 必须一行不丢，新表列定义必须与 v3 schema 逐字段一致，且两表读写/删除互不影响。
 */
class SearchDatabaseMigrationTest {
    private lateinit var conn: Connection
    private val schemaDir = File("../core/data/schemas/com.ehviewer.core.database.SearchDatabase")

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
    }

    @After
    fun tearDown() {
        conn.close()
    }

    @Test
    fun `v2 旧全站历史迁移后一行不丢且新表列与 v3 schema 一致`() {
        createSchemaVersion(2)
        exec("INSERT INTO suggestions (date, query) VALUES (1000, '旧全站词')")
        exec("INSERT INTO suggestions (date, query) VALUES (2000, '另一个词')")
        exec("INSERT INTO suggestions (date, query) VALUES (1500, '另一个词')")

        migrate()

        assertEquals(3, userVersion())
        val rows = mutableListOf<Pair<Long, String>>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT date, query FROM suggestions ORDER BY date").use { rs ->
                while (rs.next()) rows += rs.getLong(1) to rs.getString(2)
            }
        }
        assertEquals(
            listOf(1000L to "旧全站词", 1500L to "另一个词", 2000L to "另一个词"),
            rows,
        )
        assertEquals("旧表定义不能被迁移改动", entityOf(2, "suggestions")["createSql"], entityOf(3, "suggestions")["createSql"])

        val local = entityOf(3, "local_suggestions")
        val expected = local["fields"]!!.jsonArray.map { it.jsonObject }.map { field ->
            Triple(
                field["columnName"]!!.jsonPrimitive.content,
                field["affinity"]!!.jsonPrimitive.content,
                field["notNull"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false,
            )
        }
        val actual = mutableListOf<Triple<String, String, Boolean>>()
        conn.createStatement().use { st ->
            st.executeQuery("PRAGMA table_info(`local_suggestions`)").use { rs ->
                while (rs.next()) {
                    actual += Triple(rs.getString("name"), rs.getString("type"), rs.getInt("notnull") == 1)
                }
            }
        }
        assertEquals("local_suggestions 列定义必须与 v3 schema 一致", expected, actual)
        assertEquals(0, count("SELECT COUNT(*) FROM local_suggestions"))
        assertEquals(
            "迁移 SQL 建出的表必须与 v3 schema 的建表语句一致",
            local["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", "local_suggestions"),
            SEARCH_MIGRATION_2_3_STATEMENTS.single(),
        )
    }

    @Test
    fun `全站表与本地表在真实 SQLite 上读写和删除互不影响`() {
        createSchemaVersion(2)
        migrate()
        exec("INSERT INTO suggestions (date, query) VALUES (100, 'global')")
        exec("INSERT INTO suggestions (date, query) VALUES (200, 'shared')")
        exec("INSERT INTO local_suggestions (date, query) VALUES (300, 'local')")
        exec("INSERT INTO local_suggestions (date, query) VALUES (400, 'shared')")

        assertEquals(listOf("shared", "global"), queryStrings("SELECT query FROM suggestions ORDER BY date DESC"))
        assertEquals(listOf("shared", "local"), queryStrings("SELECT query FROM local_suggestions ORDER BY date DESC"))

        exec("DELETE FROM local_suggestions WHERE query = 'shared'")
        assertEquals(listOf("shared", "global"), queryStrings("SELECT query FROM suggestions ORDER BY date DESC"))
        assertEquals(listOf("local"), queryStrings("SELECT query FROM local_suggestions"))

        exec("DELETE FROM suggestions")
        assertEquals(0, count("SELECT COUNT(*) FROM suggestions"))
        assertEquals(listOf("local"), queryStrings("SELECT query FROM local_suggestions"))
    }

    private fun entityOf(version: Int, table: String): JsonObject = Json.parseToJsonElement(schemaFile(version).readText())
        .jsonObject["database"]!!.jsonObject["entities"]!!.jsonArray
        .map { it.jsonObject }
        .first { it["tableName"]!!.jsonPrimitive.content == table }

    private fun schemaFile(version: Int): File {
        val file = File(schemaDir, "$version.json")
        assertTrue("找不到 schema：${file.absolutePath}", file.isFile)
        return file
    }

    private fun createSchemaVersion(version: Int) {
        val entities = Json.parseToJsonElement(schemaFile(version).readText())
            .jsonObject["database"]!!.jsonObject["entities"]!!.jsonArray
        entities.forEach { entity ->
            val obj = entity.jsonObject
            val table = obj["tableName"]!!.jsonPrimitive.content
            exec(obj["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
        }
        exec("PRAGMA user_version = $version")
    }

    private fun migrate() {
        val wasAutoCommit = conn.autoCommit
        conn.autoCommit = false
        try {
            SEARCH_MIGRATION_2_3_STATEMENTS.forEach { exec(it) }
            conn.commit()
        } catch (t: Throwable) {
            conn.rollback()
            throw t
        } finally {
            conn.autoCommit = wasAutoCommit
        }
        exec("PRAGMA user_version = 3")
    }

    private fun userVersion(): Int = count("PRAGMA user_version")

    private fun count(sql: String): Int = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> if (rs.next()) rs.getInt(1) else 0 }
    }

    private fun queryStrings(sql: String): List<String> = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs ->
            buildList { while (rs.next()) add(rs.getString(1)) }
        }
    }

    private fun exec(sql: String) {
        conn.createStatement().use { it.execute(sql) }
    }
}
