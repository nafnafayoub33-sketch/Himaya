package com.hmaya.guard

import android.app.Application
import android.content.Context
import com.hmaya.guard.system.Notifications

class HmayaApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
    }
}

/** Shortcut used by services, receivers and activities. */
val Context.appContainer: AppContainer
    get() = (applicationContext as HmayaApp).container
