package com.Yunmeng.love.di

import android.content.Context
import com.Yunmeng.love.core.database.YunmengDatabase
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.ReadProgressDao
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore
import com.Yunmeng.love.core.reader.ReaderPreferences

/**
 * 手动依赖容器。当前阶段以最小依赖链验证 KSP/Room 生成链路，
 * 后续功能模块扩张时再评估是否切换到 Hilt。
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: YunmengDatabase by lazy { YunmengDatabase.create(appContext) }

    val novelDao: NovelDao by lazy { database.novelDao() }

    val chapterDao: ChapterDao by lazy { database.chapterDao() }

    val readProgressDao: ReadProgressDao by lazy { database.readProgressDao() }

    val readerPreferences: ReaderPreferences by lazy { ReaderPreferences(appContext) }

    /** 轻小说的阅读进度与收藏，与站点请求分开管理。 */
    val kakuyomuLocal: KakuyomuLocalStore by lazy { KakuyomuLocalStore(appContext) }
}
