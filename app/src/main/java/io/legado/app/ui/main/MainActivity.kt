package io.legado.app.ui.main

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.App
import io.legado.app.ui.theme.AppTheme

open class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(io.legado.app.feature.media.localizedContext(newBase))
    }

    override fun onStart() {
        super.onStart()
        (application as App).media.visible()
    }

    override fun onResume() {
        super.onResume()
        (application as App).media.startPending()
    }

    override fun onStop() {
        (application as App).media.hidden(isChangingConfigurations)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as App).appearance
        setContent {
            val stored by repository.configuration.collectAsStateWithLifecycle()
            val configuration = stored.copy(isSystemDarkTheme = isSystemInDarkTheme()).applyRuntimeOverrides()
            val dark = configuration.isDarkTheme
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
                if (configuration.appShell.showStatusBar) bars.show(WindowInsetsCompat.Type.statusBars())
                else bars.hide(WindowInsetsCompat.Type.statusBars())
            }
            AppTheme(configuration) {
                Box(Modifier.fillMaxSize()) {
                    TemplateNavigation(onExit = ::finishAndRemoveTask)
                }
            }
        }
    }
}

class LauncherW : MainActivity()
class Launcher0 : MainActivity()
class Launcher1 : MainActivity()
class Launcher2 : MainActivity()
class Launcher3 : MainActivity()
class Launcher4 : MainActivity()
class Launcher5 : MainActivity()
class Launcher6 : MainActivity()
