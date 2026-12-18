package com.scalpel.app

import android.app.Application
import com.scalpel.app.core.Privilege
import com.scalpel.app.ui.theme.AppearanceManager

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppearanceManager.init(this)
        Privilege.init(this)
    }
}
