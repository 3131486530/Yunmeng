package com.Yunmeng.love.di

import android.content.Context
import com.Yunmeng.love.core.cover.CoverStore
import com.Yunmeng.love.core.database.YunmengDatabase
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.GeneratedNameDao
import com.Yunmeng.love.core.database.dao.GraphDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.dao.OutlineNodeDao
import com.Yunmeng.love.core.database.dao.ReadProgressDao
import com.Yunmeng.love.core.database.dao.WritingStatDao
import com.Yunmeng.love.core.kakuyomu.KakuyomuLocalStore
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.reader.ReaderPreferences
import com.Yunmeng.love.core.sync.SyncEngine
import com.Yunmeng.love.core.sync.SyncPreferences
import com.Yunmeng.love.core.theme.ThemePreferences
import com.Yunmeng.love.core.sync.WebDavClient
import com.Yunmeng.love.core.translate.TranslateClient
import com.Yunmeng.love.core.translate.TranslatePreferences
import com.Yunmeng.love.core.naming.NamePreferences
import com.Yunmeng.love.core.naming.UserLexicon
import com.Yunmeng.love.core.database.dao.TranslationCacheDao

/**
 * 手动依赖容器。以最小依赖链承载 Room/KSP 生成链路，
 * 依赖图规模扩大时再评估引入注解框架。
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: YunmengDatabase by lazy { YunmengDatabase.create(appContext) }

    val novelDao: NovelDao by lazy { database.novelDao() }

    val chapterDao: ChapterDao by lazy { database.chapterDao() }

    /** 翻译缓存表。 */
    val translationCacheDao: TranslationCacheDao by lazy { database.translationCacheDao() }

    val readProgressDao: ReadProgressDao by lazy { database.readProgressDao() }

    /** 随机取名结果与每日写作量。 */
    val generatedNameDao: GeneratedNameDao by lazy { database.generatedNameDao() }

    val writingStatDao: WritingStatDao by lazy { database.writingStatDao() }

    /** 作品大纲树。 */
    val outlineNodeDao: OutlineNodeDao by lazy { database.outlineNodeDao() }

    /** 白板/图谱的节点与连线。 */
    val graphDao: GraphDao by lazy { database.graphDao() }

    val readerPreferences: ReaderPreferences by lazy { ReaderPreferences(appContext) }

    /** 写作台排版偏好：设置页的全局字体也会写进这里，两处正文保持一致。 */
    val editorPreferences: EditorPreferences by lazy { EditorPreferences(appContext) }

    /** 取名面板的偏好，与编辑器偏好分开存。 */
    val namePreferences: NamePreferences by lazy { NamePreferences(appContext) }

    /** 用户自定义的取名词库。 */
    val userLexicon: UserLexicon by lazy { UserLexicon(appContext) }

    /** 作品封面文件仓库，数据库只存文件名，文件本体由它管理。 */
    val coverStore: CoverStore by lazy { CoverStore(appContext) }

    /** 轻小说的阅读进度与收藏，与站点请求分开管理。 */
    val kakuyomuLocal: KakuyomuLocalStore by lazy { KakuyomuLocalStore(appContext) }

    /** 云端同步配置：WebDAV 服务器、账号与应用密码。 */
    val syncPreferences: SyncPreferences by lazy { SyncPreferences(appContext) }

    /** 云端同步引擎：整库快照经 WebDAV 在两台设备间对齐。 */
    val syncEngine: SyncEngine by lazy {
        SyncEngine(
            novelDao = novelDao,
            chapterDao = chapterDao,
            readProgressDao = readProgressDao,
            outlineNodeDao = outlineNodeDao,
            graphDao = graphDao,
            generatedNameDao = generatedNameDao,
            writingStatDao = writingStatDao,
            webDav = WebDavClient(),
        )
    }

    /** 翻译配置：OpenAI 兼容接口地址、模型名与 API Key，仅存本地。 */
    val translatePreferences: TranslatePreferences by lazy { TranslatePreferences(appContext) }

    val themePreferences: ThemePreferences by lazy { ThemePreferences(appContext) }

    /** 翻译客户端，正文翻译全部走用户自备的大模型接口。 */
    val translateClient: TranslateClient by lazy { TranslateClient() }
}
