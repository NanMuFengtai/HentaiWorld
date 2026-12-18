package com.ehviewer.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 本地过滤搜索历史（下载页、历史页等页面自己的搜索词）。
 *
 * 与全站搜索历史 [Search] 分表存放：旧库里的 `suggestions` 不变，旧词全部保留给全站；
 * 本地搜索不会写入全站，也不会显示全站历史建议。两边的清空、删除互不影响。
 */
@Entity(tableName = "local_suggestions")
data class LocalSearch(
    @ColumnInfo(name = "date")
    val date: Long,
    @ColumnInfo(name = "query")
    val query: String,
    @PrimaryKey
    @ColumnInfo(name = "_id")
    val id: Int? = null,
)
