package app.ftl.mppbuilder

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ftl.mppbuilder.ui.AppTheme
import app.ftl.mppbuilder.ui.MainScreen
import app.ftl.mppbuilder.ui.resolveDark

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val themeVm: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            val t by themeVm.state.collectAsStateWithLifecycle()
            val dark = resolveDark(t)
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                )
                window.isNavigationBarContrastEnforced = false
                onDispose { }
            }
            AppTheme(t) {
                MainScreen(vm, themeVm)
            }
        }
    }
}
