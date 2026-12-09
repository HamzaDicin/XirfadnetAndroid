package com.xirfadnet.app

import android.app.Application
import com.xirfadnet.app.core.i18n.LanguageManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class XirfadNetApp : Application() {
    @Inject lateinit var languages: LanguageManager

    override fun onCreate() {
        super.onCreate()
        languages.ensureDefault()
    }
}
