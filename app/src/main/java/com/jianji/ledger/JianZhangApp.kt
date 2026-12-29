package com.jianji.ledger

import android.app.Application
import com.jianji.ledger.data.PendingNotificationManager

class JianZhangApp : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        PendingNotificationManager(this).ensureChannel()
        container = AppContainer(this)
    }
}
