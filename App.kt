package com.abood.zakariya

import android.app.Application
import android.content.res.Configuration

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Store.applyTheme()
    }

    /** عند تغيّر ثيم الهاتف نحدّث الويدجت لتتبعه (في وضع «نفس الهاتف»). */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        try {
            if (Store.themeMode == 0) Store.notifyChanged()
        } catch (e: Exception) {
            // اختياري
        }
    }
}
