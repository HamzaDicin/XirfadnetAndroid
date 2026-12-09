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
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.ui.AppViewModel
import com.xirfadnet.app.ui.navigation.AppNavHost
import com.xirfadnet.app.ui.navigation.ResetPasswordRoute
import com.xirfadnet.app.ui.setup.SetupScreen
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import dagger.hilt.android.AndroidEntryPoint

/** The only activity. AppCompat so the per-app language also works below Android 13. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val appViewModel: AppViewModel by viewModels()
    private var pendingDeepLink by mutableStateOf<Any?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { appViewModel.isConfigured && appViewModel.authState.value == AuthState.Loading }
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val theme by appViewModel.theme.collectAsStateWithLifecycle()
            XirfadNetTheme(theme) {
                if (!appViewModel.isConfigured) {
                    SetupScreen()
                } else {
                    AppNavHost(
                        appViewModel = appViewModel,
                        siteUrl = BuildConfig.SITE_URL.trimEnd('/'),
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

    private fun handleIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.path?.trimEnd('/') == "/reset-password") pendingDeepLink = ResetPasswordRoute(uri.encodedFragment)
    }
}
