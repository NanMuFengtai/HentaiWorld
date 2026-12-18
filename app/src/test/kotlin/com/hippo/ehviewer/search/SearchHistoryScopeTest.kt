package com.hippo.ehviewer.search

import com.ehviewer.core.database.SearchHistoryScope
import com.ehviewer.core.database.SearchHistoryStore
import com.ehviewer.core.database.dao.LocalSearchDao
import com.ehviewer.core.database.dao.SearchDao
import com.ehviewer.core.database.model.LocalSearch
import com.ehviewer.core.database.model.Search
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索历史按作用域存储的纯逻辑测试。
 *
 * 用内存假 DAO 验路由与隔离（真实 SQL 表结构/迁移在 SearchDatabaseMigrationTest）；
 * 旧库数据只留在 NETWORK 的 `suggestions` 表，LOCAL 表和它互不影响。
 */
class SearchHistoryScopeTest {

    @Test
    fun `旧库全站词保留在 NETWORK 且 LOCAL 读写清空互不影响`() = runBlocking {
        val network = FakeSearchDao(preload = listOf("旧词A", "旧词B"))
        val local = FakeLocalSearchDao()
        var clock = 10_000L
        val store = SearchHistoryStore(network, local, now = { ++clock })

        assertEquals(listOf("旧词A", "旧词B"), store.list(SearchHistoryScope.NETWORK, 10))
        assertEquals(emptyList<String>(), store.list(SearchHistoryScope.LOCAL, 10))
        assertEquals(2, store.count(SearchHistoryScope.NETWORK))
        assertEquals(0, store.count(SearchHistoryScope.LOCAL))

        store.addQuery(SearchHistoryScope.LOCAL, "本地词")
        assertEquals(listOf("本地词"), store.list(SearchHistoryScope.LOCAL, 10))
        assertEquals(listOf("旧词A", "旧词B"), store.list(SearchHistoryScope.NETWORK, 10))
        assertFalse("本地词不能出现在全站历史里", "本地词" in store.list(SearchHistoryScope.NETWORK, 10))
        assertFalse("旧全站词不能出现在本地历史里", "旧词A" in store.list(SearchHistoryScope.LOCAL, 10))

        store.addQuery(SearchHistoryScope.NETWORK, "全站新词")
        assertEquals(listOf("全站新词", "旧词A", "旧词B"), store.list(SearchHistoryScope.NETWORK, 10))
        assertEquals(listOf("本地词"), store.list(SearchHistoryScope.LOCAL, 10))

        store.deleteQuery(SearchHistoryScope.NETWORK, "旧词A")
        assertEquals(listOf("全站新词", "旧词B"), store.list(SearchHistoryScope.NETWORK, 10))
        assertEquals(listOf("本地词"), store.list(SearchHistoryScope.LOCAL, 10))

        store.clear(SearchHistoryScope.LOCAL)
        assertEquals(emptyList<String>(), store.list(SearchHistoryScope.LOCAL, 10))
        assertEquals(listOf("全站新词", "旧词B"), store.list(SearchHistoryScope.NETWORK, 10))
        assertEquals(0, store.count(SearchHistoryScope.LOCAL))
        assertEquals(2, store.count(SearchHistoryScope.NETWORK))

        store.clear(SearchHistoryScope.NETWORK)
        assertEquals(emptyList<String>(), store.list(SearchHistoryScope.NETWORK, 10))
        assertEquals(0, store.count(SearchHistoryScope.NETWORK))
    }

    @Test
    fun `删除只作用于指定作用域且总站旧词不会被本地写清掉`() = runBlocking {
        val network = FakeSearchDao(preload = listOf("shared", "legacy"))
        val local = FakeLocalSearchDao(preload = listOf("shared"))
        val store = SearchHistoryStore(network, local, now = { 2_000L })

        store.deleteQuery(SearchHistoryScope.LOCAL, "shared")
        assertEquals(listOf("shared", "legacy"), store.list(SearchHistoryScope.NETWORK, 10))
        assertEquals(emptyList<String>(), store.list(SearchHistoryScope.LOCAL, 10))

        store.addQuery(SearchHistoryScope.LOCAL, "shared")
        store.clear(SearchHistoryScope.NETWORK)
        assertEquals(emptyList<String>(), store.list(SearchHistoryScope.NETWORK, 10))
        assertEquals(listOf("shared"), store.list(SearchHistoryScope.LOCAL, 10))
    }

    @Test
    fun `addQuery 会去空白重排同词并忽略空词`() = runBlocking {
        val network = FakeSearchDao()
        val local = FakeLocalSearchDao()
        var clock = 0L
        val store = SearchHistoryStore(network, local, now = { ++clock })

        store.addQuery(SearchHistoryScope.NETWORK, "  alpha  ")
        store.addQuery(SearchHistoryScope.NETWORK, "beta")
        store.addQuery(SearchHistoryScope.NETWORK, "alpha")
        assertEquals(listOf("alpha", "beta"), store.list(SearchHistoryScope.NETWORK, 10))
        assertEquals(2, store.count(SearchHistoryScope.NETWORK))

        store.addQuery(SearchHistoryScope.LOCAL, "   ")
        store.addQuery(SearchHistoryScope.LOCAL, "")
        assertEquals(0, store.count(SearchHistoryScope.LOCAL))

        store.addQuery(SearchHistoryScope.LOCAL, " local ")
        assertEquals(listOf("local"), store.list(SearchHistoryScope.LOCAL, 10))
    }

    @Test
    fun `suggestions 按作用域隔离并保持空前缀与 limit 口径`() = runBlocking {
        val network = FakeSearchDao(preload = listOf("alpha", "alpine", "beta"))
        val local = FakeLocalSearchDao(preload = listOf("alpha-local", "alps"))
        val store = SearchHistoryStore(network, local, now = { 1L })

        assertEquals(listOf("alpha", "alpine"), store.suggestions(SearchHistoryScope.NETWORK, "al", 10))
        assertEquals(listOf("alpha-local", "alps"), store.suggestions(SearchHistoryScope.LOCAL, "al", 10))
        assertEquals(listOf("alpha", "alpine", "beta"), store.suggestions(SearchHistoryScope.NETWORK, "", 10))
        assertEquals(emptyList<String>(), store.suggestions(SearchHistoryScope.LOCAL, "zz", 10))
        assertEquals(emptyList<String>(), store.suggestions(SearchHistoryScope.NETWORK, "", 0))
        assertEquals(emptyList<String>(), store.list(SearchHistoryScope.LOCAL, -1))
        assertEquals(
            "SQLite LIKE 默认对 ASCII 大小写不敏感",
            listOf("alpha-local", "alps"),
            store.suggestions(SearchHistoryScope.LOCAL, "AL", 10),
        )
        assertTrue(store.suggestions(SearchHistoryScope.LOCAL, "zz", 10).isEmpty())
    }
}

private class FakeSearchDao(preload: List<String> = emptyList()) : SearchDao {
    val rows = mutableListOf<Search>()
    private var nextId = 1

    init {
        preload.forEachIndexed { index, query -> rows += Search(10_000L - index, query, nextId++) }
    }

    override suspend fun clear() {
        rows.clear()
    }

    override suspend fun deleteQuery(query: String) {
        rows.removeAll { it.query == query }
    }

    override suspend fun rawSuggestions(prefix: String, limit: Int): List<String> = suggestions(prefix, limit)

    override suspend fun list(limit: Int): List<String> = ordered().take(limit)

    override suspend fun count(): Int = rows.size

    override suspend fun insert(search: Search) {
        rows += search.copy(id = nextId++)
    }

    private fun suggestions(prefix: String, limit: Int): List<String> = ordered().filter { it.startsWith(prefix, ignoreCase = true) }.take(limit)

    private fun ordered(): List<String> = rows.sortedByDescending { it.date }.distinctBy { it.query }.map { it.query }
}

private class FakeLocalSearchDao(preload: List<String> = emptyList()) : LocalSearchDao {
    val rows = mutableListOf<LocalSearch>()
    private var nextId = 1

    init {
        preload.forEachIndexed { index, query -> rows += LocalSearch(10_000L - index, query, nextId++) }
    }

    override suspend fun clear() {
        rows.clear()
    }

    override suspend fun deleteQuery(query: String) {
        rows.removeAll { it.query == query }
    }

    override suspend fun rawSuggestions(prefix: String, limit: Int): List<String> = suggestions(prefix, limit)

    override suspend fun list(limit: Int): List<String> = ordered().take(limit)

    override suspend fun count(): Int = rows.size

    override suspend fun insert(search: LocalSearch) {
        rows += search.copy(id = nextId++)
    }

    private fun suggestions(prefix: String, limit: Int): List<String> = ordered().filter { it.startsWith(prefix, ignoreCase = true) }.take(limit)

    private fun ordered(): List<String> = rows.sortedByDescending { it.date }.distinctBy { it.query }.map { it.query }
}
