package com.ezclick

import android.app.Application

/** Starts the brain and the always-on service as soon as the app process starts. */
class EzApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Brain.init(this)
        GuardianService.start(this)
    }
}
