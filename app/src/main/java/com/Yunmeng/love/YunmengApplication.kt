package com.Yunmeng.love

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.Choreographer
import com.Yunmeng.love.core.crash.CrashArchive
import com.Yunmeng.love.core.reader.ReaderPositionStore
import com.Yunmeng.love.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.Yunmeng.love.core.translate.AutoTranslate

/**
 * 启动期间只做两件事：建容器（里面全是 lazy，构造本身不碰磁盘）与挂首帧钩子。
 *
 * 磁盘与初始化类的活儿全部压到首帧之后，在 IO 线程上并发跑：
 * 崩溃留证要读目录写文件、编辑器与阅读偏好各自要读一次 DataStore，
 * 它们都不参与首屏渲染，提前做只会和首帧抢 CPU 与磁盘。
 *
 * 数据库的 open 与迁移不在此列：书架首个查询就要用它，延后就是首屏空窗，
 * 所以它仍由首屏那次查询在 IO 调度器上触发。
 */
class YunmengApplication : Application() {

    lateinit var container: AppContainer
        private set

    /** 首帧之后的初始化作用域，IO 上并发执行，单任务失败不影响其它任务。 */
    private val deferredScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var deferredScheduled = false

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // 翻译缓存落库：注入的是 DAO 的取法，数据库实例仍由第一次真正要落缓存时懒建，
        // 首帧之前不 build Room，也就不做 schema 校验与打开辅助器构造。
        AutoTranslate.init { container.translationCacheDao }
        registerActivityLifecycleCallbacks(FirstFrameSetup())
    }

    private fun scheduleDeferredInit() {
        if (deferredScheduled) return
        deferredScheduled = true
        Choreographer.getInstance().postFrameCallback {
            deferredScope.launch { CrashArchive.install(this@YunmengApplication) }
            deferredScope.launch { container.editorPreferences.prewarm() }
            deferredScope.launch { container.readerPreferences.prewarm() }
        }
    }

    private inner class FirstFrameSetup : ActivityLifecycleCallbacks {

        override fun onActivityResumed(activity: Activity) {
            scheduleDeferredInit()
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        /** 退到后台这一下把攒着的阅读页码一起写掉，后台线程 commit，不占主线程。 */
        override fun onActivityStopped(activity: Activity) {
            ReaderPositionStore.flush(activity)
        }

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}