package com.xirfadnet.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.core.i18n.LanguageManager
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.ui.AppViewModel
import com.xirfadnet.app.ui.navigation.AppNavHost
import com.xirfadnet.app.ui.navigation.IncomingLink
import com.xirfadnet.app.ui.setup.SetupScreen
import com.xirfadnet.app.ui.theme.SystemBars
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** The only activity. AppCompat so the per-app language also works below Android 13. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var languages: LanguageManager
    private val appViewModel: AppViewModel by viewModels()
    private var pendingDeepLink by mutableStateOf<IncomingLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        languages.onActivityCreated()
        splash.setKeepOnScreenCondition { appViewModel.isConfigured && appViewModel.authState.value == AuthState.Loading }
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val theme by appViewModel.theme.collectAsStateWithLifecycle()
            XirfadNetTheme(theme) {
                SystemBars()
                if (!appViewModel.isConfigured) {
                    SetupScreen()
                } else {
                    AppNavHost(
                        appViewModel = appViewModel,
                        deepLink = pendingDeepLink,
                        onDeepLinkHandled = { pendingDeepLink = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** App Links of the website (see the manifest); other hosts are ignored. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        if (uri.scheme != "https" || !uri.host.equals(appViewModel.siteHost, ignoreCase = true)) return
        val location = (uri.encodedPath ?: "/") + (uri.encodedQuery?.let { "?$it" } ?: "")
        pendingDeepLink = IncomingLink(location, uri.encodedFragment)
    }
}
