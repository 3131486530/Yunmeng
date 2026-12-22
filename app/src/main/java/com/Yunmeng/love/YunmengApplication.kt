package com.Yunmeng.love

import android.app.Application
import com.Yunmeng.love.di.AppContainer

class YunmengApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}