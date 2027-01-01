package com.Yunmeng.love.core.database

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.GeneratedNameDao
import com.Yunmeng.love.core.database.dao.GraphDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.ReadProgressDao
import com.Yunmeng.love.core.database.dao.WritingStatDao
import com.Yunmeng.love.core.database.entity.ChapterBlockEntity
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.GeneratedNameEntity
import com.Yunmeng.love.core.database.entity.GraphEdgeEntity
import com.Yunmeng.love.core.database.entity.GraphNodeEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.database.entity.ReadProgressEntity
import com.Yunmeng.love.core.database.entity.WritingStatEntity
import com.Yunmeng.love.core.database.entity.TranslationCacheEntity
import com.Yunmeng.love.core.database.dao.TranslationCacheDao
import androidx.sqlite.execSQL

@Database(
    entities = [
        NovelEntity::class,
        ChapterEntity::class,
        ChapterBlockEntity::class,
        ReadProgressEntity::class,
        GeneratedNameEntity::class,
        WritingStatEntity::class,
        GraphNodeEntity::class,
        GraphEdgeEntity::class,
        TranslationCacheEntity::class,
],
    version = 10,
    exportSchema = true,
)
abstract class YunmengDatabase : RoomDatabase() {

    abstract fun novelDao(): NovelDao

    abstract fun translationCacheDao(): TranslationCacheDao

    abstract fun chapterDao(): ChapterDao

    abstract fun readProgressDao(): ReadProgressDao

    abstract fun generatedNameDao(): GeneratedNameDao

    abstract fun writingStatDao(): WritingStatDao

    abstract fun graphDao(): GraphDao

    companion object {
        private const val DB_NAME = "yunmeng.db"

        /** v1 -> v2：新增阅读进度表，保留既有作品与章节数据。 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `read_progress` (" +
                        "`novel_id` INTEGER NOT NULL, " +
                        "`chapter_id` INTEGER NOT NULL, " +
                        "`paragraph_index` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`novel_id`))",
                )
            }
        }

        /**
         * v2 -> v3：为作品与章节增加回收站标记列。
         * 旧版 Flutter 用独立回收站目录 + 回收项表实现回收站，原生版正文在数据库内，
         * 用 deleted_at = 0 表示在架，非 0 表示移入回收站的时间戳。
         */
        /**
         * v3 -> v4：新增随机取名结果表与每日写作量表。
         * 取名表按 name + style 唯一，重复生成直接忽略；写作量按本地日期一行一天累加。
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `generated_names` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`style` TEXT NOT NULL, " +
                        "`favorite` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                connection.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_generated_names_name_style` " +
                        "ON `generated_names` (`name`, `style`)",
                )
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `writing_stats` (" +
                        "`dateKey` TEXT NOT NULL, " +
                        "`wordsAdded` INTEGER NOT NULL, " +
                        "`minutes` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`dateKey`))",
                )
            }
        }

        /**
         * v4 -> v5：新增大纲节点表。
         * 一个作品一棵树，parent_id 为 NULL 表示顶层；sort_rank 存 LexoRank 排序键，
         * 同级插入只改一行，不做整段重排。
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `outline_nodes` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`novel_id` INTEGER NOT NULL, " +
                        "`parent_id` INTEGER, " +
                        "`title` TEXT NOT NULL, " +
                        "`summary` TEXT NOT NULL, " +
                        "`sort_rank` TEXT NOT NULL, " +
                        "`chapter_id` INTEGER, " +
                        "`collapsed` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL)",
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_outline_nodes_novel_id` " +
                        "ON `outline_nodes` (`novel_id`)",
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_outline_nodes_parent_id` " +
                        "ON `outline_nodes` (`parent_id`)",
                )
            }
        }

        /** v5 -> v6：新增白板/图谱节点表与连线表 */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
                override suspend fun migrate(connection: SQLiteConnection) {
                        connection.execSQL(
                        "CREATE TABLE IF NOT EXISTS `graph_nodes` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`novel_id` INTEGER NOT NULL, " +
                            "`title` TEXT NOT NULL, " +
                            "`body` TEXT NOT NULL, " +
                            "`x` REAL NOT NULL, " +
                            "`y` REAL NOT NULL, " +
                            "`color_index` INTEGER NOT NULL, " +
                            "`chapter_id` INTEGER, " +
                            "`created_at` INTEGER NOT NULL, " +
                            "`updated_at` INTEGER NOT NULL)",
                )
                        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_graph_nodes_novel_id` ON `graph_nodes` (`novel_id`)")
                        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_graph_nodes_chapter_id` ON `graph_nodes` (`chapter_id`)")
                        connection.execSQL(
                        "CREATE TABLE IF NOT EXISTS `graph_edges` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`novel_id` INTEGER NOT NULL, " +
                            "`from_node_id` INTEGER NOT NULL, " +
                            "`to_node_id` INTEGER NOT NULL, " +
                            "`label` TEXT NOT NULL, " +
                            "`created_at` INTEGER NOT NULL)",
                )
                        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_graph_edges_novel_id` ON `graph_edges` (`novel_id`)")
                        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_graph_edges_from_node_id` ON `graph_edges` (`from_node_id`)")
                        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_graph_edges_to_node_id` ON `graph_edges` (`to_node_id`)")
                }
        }

        /**
         * v6 -> v7：新增翻译缓存表。v7 升版时漏了这一条迁移，
         * 旧版升级会因找不到迁移直接崩在 open 阶段；缓存可丢，建表用 IF NOT EXISTS 兜底。
         */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `translation_cache` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`cache_key` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`origin` TEXT NOT NULL, " +
                        "`translated` TEXT NOT NULL, " +
                        "`char_count` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`accessed_at` INTEGER NOT NULL)",
                )
                connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_translation_cache_cache_key` ON `translation_cache` (`cache_key`)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_translation_cache_origin` ON `translation_cache` (`origin`)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_translation_cache_accessed_at` ON `translation_cache` (`accessed_at`)")
            }
        }

        /**
         * v7 -> v8：翻译缓存表新增原文指纹列与 (kind, source_hash) 索引。
         *
         * 译文可能上亿字、几百万行，按原文查找不能再靠全表扫；有了这列索引，
         * 冷启动、跨页面读同一段原文都是一次索引命中，不必重翻也不必先把整段原文塞进 SQL。
         */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "ALTER TABLE `translation_cache` ADD COLUMN `source_hash` TEXT NOT NULL DEFAULT ''",
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_translation_cache_kind_source_hash` " +
                        "ON `translation_cache` (`kind`, `source_hash`)",
                )
            }
        }

        /**
         * v8 -> v9：新增章节正文块表。
         *
         * 千万字级正文不再整章一行存放：一章切成几千字一块，编辑只重写动过的块，
         * 读正文按块拼，单行不会顶到游标窗口上限。旧章节的正文不在这里搬，
         * 首次打开编辑器时按块切片入库一次，content 列保留成导入导出的快照。
         * 外键挂到 chapters(id)，章节被删或同步整块替换时块一起清掉。
         */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chapter_blocks` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`chapter_id` INTEGER NOT NULL, " +
                        "`pos` INTEGER NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`char_count` INTEGER NOT NULL, " +
                        "`word_count` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`chapter_id`) REFERENCES `chapters`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                connection.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapter_blocks_chapter_id_pos` " +
                        "ON `chapter_blocks` (`chapter_id`, `pos`)",
                )
            }
        }

        /**
         * v9 -> v10：删掉大纲表。
         *
         * 大纲功能整体下线，节点数据留在库里也是死数据，直接随库升级丢掉；
         * 白板/图谱表继续保留。旧库升级与全新安装走的是两条路，这里用 IF EXISTS 兜住。
         */
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("DROP TABLE IF EXISTS `outline_nodes`")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "ALTER TABLE `novels` ADD COLUMN `deleted_at` INTEGER NOT NULL DEFAULT 0",
                )
                connection.execSQL(
                    "ALTER TABLE `chapters` ADD COLUMN `deleted_at` INTEGER NOT NULL DEFAULT 0",
                )
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_novels_deleted_at` ON `novels` (`deleted_at`)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_chapters_deleted_at` ON `chapters` (`deleted_at`)")
            }
        }

        fun create(context: Context): YunmengDatabase =
            Room.databaseBuilder(context.applicationContext, YunmengDatabase::class.java, DB_NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                )
                .build()
    }
}
