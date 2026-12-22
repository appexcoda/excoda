package app.excoda

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import app.excoda.ui.ExcodaNavHost
import app.excoda.ui.gestures.FaceGestures
import app.excoda.ui.reader.ReaderFailureBus
import app.excoda.ui.settings.SettingsRegistry
import app.excoda.ui.theme.ExcodaTheme
import app.excoda.ui.voice.VoicePageTurns
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var settingsRegistry: SettingsRegistry

    @Inject
    lateinit var faceGestures: FaceGestures

    @Inject
    lateinit var voicePageTurns: VoicePageTurns

    @Inject
    lateinit var readerFailureBus: ReaderFailureBus

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            ExcodaTheme {
                ExcodaNavHost(settingsRegistry, faceGestures, voicePageTurns, readerFailureBus)
                NavigationBarBackground()
            }
        }
    }

    @Composable
    private fun NavigationBarBackground() {
        val background = MaterialTheme.colorScheme.background
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            SideEffect {
                @Suppress("DEPRECATION")
                window.navigationBarColor = background.toArgb()
            }
        }
    }
}
