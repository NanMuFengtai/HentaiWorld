package com.ehviewer.core.database

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * SearchDatabase 2 → 3：新增本地过滤历史表 `local_suggestions`。
 *
 * 不重建、不改写原有 `suggestions` 表：旧库里的全站历史原样保留，继续归全站作用域；
 * 新表只放新写入的本地过滤词，因此迁移只有一条建表语句，没有数据搬运风险。
 *
 * 语句抽成 public 常量，主机侧测试用同一份 SQL 在真实 SQLite 上跑迁移与隔离断言。
 */
class SearchSchema2to3 : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        SEARCH_MIGRATION_2_3_STATEMENTS.forEach { connection.execSQL(it) }
    }
}

/** 同 [SearchSchema2to3]：public 是为了让主机测试拿同一份 SQL 去跑真实 SQLite。 */
val SEARCH_MIGRATION_2_3_STATEMENTS: List<String> = listOf(
    "CREATE TABLE IF NOT EXISTS `local_suggestions` " +
        "(`date` INTEGER NOT NULL, `query` TEXT NOT NULL, `_id` INTEGER, PRIMARY KEY(`_id`))",
)
