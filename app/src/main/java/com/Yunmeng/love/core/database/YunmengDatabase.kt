package com.Yunmeng.love.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.ReadProgressDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.database.entity.ReadProgressEntity

@Database(
    entities = [NovelEntity::class, ChapterEntity::class, ReadProgressEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class YunmengDatabase : RoomDatabase() {

    abstract fun novelDao(): NovelDao

    abstract fun chapterDao(): ChapterDao

    abstract fun readProgressDao(): ReadProgressDao

    companion object {
        private const val DB_NAME = "yunmeng.db"

        /** v1 -> v2：新增阅读进度表，保留既有作品与章节数据。 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `read_progress` (" +
                        "`novel_id` INTEGER NOT NULL, " +
                        "`chapter_id` INTEGER NOT NULL, " +
                        "`paragraph_index` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`novel_id`))",
                )
            }
        }

        fun create(context: Context): YunmengDatabase =
            Room.databaseBuilder(context.applicationContext, YunmengDatabase::class.java, DB_NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
