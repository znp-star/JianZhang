package com.jianji.ledger

import android.app.Application

class JianZhangApp : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
