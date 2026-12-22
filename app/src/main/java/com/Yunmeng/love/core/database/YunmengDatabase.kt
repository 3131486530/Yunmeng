package com.Yunmeng.love.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity

@Database(
    entities = [NovelEntity::class, ChapterEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class YunmengDatabase : RoomDatabase() {

    abstract fun novelDao(): NovelDao

    abstract fun chapterDao(): ChapterDao

    companion object {
        private const val DB_NAME = "yunmeng.db"

        fun create(context: Context): YunmengDatabase =
            Room.databaseBuilder(context.applicationContext, YunmengDatabase::class.java, DB_NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}