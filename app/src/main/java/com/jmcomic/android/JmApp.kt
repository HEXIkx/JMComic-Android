package com.jmcomic.android

import android.app.Application
import com.jmcomic.android.di.AppGraph

class JmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        com.jmcomic.android.core.util.AppLog.init(this)
        AppGraph.init(this)
    }

    companion object {
        lateinit var instance: JmApp
            private set
    }
}
