package com.ehviewer.core.database

import com.ehviewer.core.database.dao.LocalSearchDao
import com.ehviewer.core.database.dao.SearchDao
import com.ehviewer.core.database.model.LocalSearch
import com.ehviewer.core.database.model.Search
import kotlin.time.Clock

/** 搜索历史作用域：全站搜索与页面本地过滤分离。 */
enum class SearchHistoryScope {
    /** 全站历史：只由首页/搜索页等真正的搜索提交写入。 */
    NETWORK,

    /** 本地过滤历史：下载页、历史页等本地筛选词，不混进全站历史。 */
    LOCAL,
}

/**
 * 按作用域读写搜索历史。
 *
 * - [SearchHistoryScope.NETWORK] 对应原 `suggestions` 表，读写行为与旧代码一致（删除同词后用当前时间重新插入）；
 * - [SearchHistoryScope.LOCAL] 对应独立表 `local_suggestions`，不会影响全站历史；
 * - 旧库 `suggestions` 里的词保持原位，统一归 [SearchHistoryScope.NETWORK]。
 */
class SearchHistoryStore(
    private val searchDao: SearchDao,
    private val localSearchDao: LocalSearchDao,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    /** 记一条搜索词；空/纯空白不入库，已有同词移到最前（删除同词后重新插入）。 */
    suspend fun addQuery(scope: SearchHistoryScope, query: String) {
        val value = query.trim()
        if (value.isEmpty()) return
        when (scope) {
            SearchHistoryScope.NETWORK -> {
                searchDao.deleteQuery(value)
                searchDao.insert(Search(now(), value))
            }
            SearchHistoryScope.LOCAL -> {
                localSearchDao.deleteQuery(value)
                localSearchDao.insert(LocalSearch(now(), value))
            }
        }
    }

    /** 最近 [limit] 条（按时间倒序）；[limit] <= 0 返回空表。 */
    suspend fun list(scope: SearchHistoryScope, limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        return when (scope) {
            SearchHistoryScope.NETWORK -> searchDao.list(limit)
            SearchHistoryScope.LOCAL -> localSearchDao.list(limit)
        }
    }

    /** 建议：与旧 `SearchBarScreen` 的 `SearchDao.suggestions(prefix, limit)` 同口径。 */
    suspend fun suggestions(scope: SearchHistoryScope, prefix: String, limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        return when (scope) {
            SearchHistoryScope.NETWORK -> if (prefix.isBlank()) {
                searchDao.list(limit)
            } else {
                searchDao.rawSuggestions(prefix, limit)
            }
            SearchHistoryScope.LOCAL -> if (prefix.isBlank()) {
                localSearchDao.list(limit)
            } else {
                localSearchDao.rawSuggestions(prefix, limit)
            }
        }
    }

    suspend fun deleteQuery(scope: SearchHistoryScope, query: String) {
        when (scope) {
            SearchHistoryScope.NETWORK -> searchDao.deleteQuery(query)
            SearchHistoryScope.LOCAL -> localSearchDao.deleteQuery(query)
        }
    }

    suspend fun clear(scope: SearchHistoryScope) {
        when (scope) {
            SearchHistoryScope.NETWORK -> searchDao.clear()
            SearchHistoryScope.LOCAL -> localSearchDao.clear()
        }
    }

    suspend fun count(scope: SearchHistoryScope): Int = when (scope) {
        SearchHistoryScope.NETWORK -> searchDao.count()
        SearchHistoryScope.LOCAL -> localSearchDao.count()
    }
}

/** 用同一个 [SearchDatabase] 的两个 DAO 组出按作用域仓库。 */
fun SearchDatabase.searchHistoryStore(): SearchHistoryStore = SearchHistoryStore(searchDao(), localSearchDao())
