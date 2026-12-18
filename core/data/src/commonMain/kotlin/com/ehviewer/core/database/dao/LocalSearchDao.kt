package com.ehviewer.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.ehviewer.core.database.model.LocalSearch

/** 本地过滤搜索历史（`local_suggestions` 表），与全站历史 `suggestions` 完全隔离。 */
@Dao
interface LocalSearchDao {
    @Query("DELETE FROM local_suggestions")
    suspend fun clear()

    @Query("DELETE FROM local_suggestions WHERE `query` = :query")
    suspend fun deleteQuery(query: String)

    @Query("SELECT DISTINCT `query` FROM local_suggestions WHERE `query` LIKE :prefix || '%' ORDER BY date DESC LIMIT :limit")
    suspend fun rawSuggestions(prefix: String, limit: Int): List<String>

    @Query("SELECT DISTINCT `query` FROM local_suggestions ORDER BY date DESC LIMIT :limit")
    suspend fun list(limit: Int): List<String>

    @Query("SELECT COUNT(*) FROM local_suggestions")
    suspend fun count(): Int

    @Insert
    suspend fun insert(search: LocalSearch)
}
