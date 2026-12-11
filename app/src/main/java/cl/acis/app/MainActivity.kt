package cl.acis.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.view.WindowCompat
import cl.acis.app.navigation.AcisRoot
import cl.acis.app.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val darkTheme = isSystemInDarkTheme()
            AppTheme(darkTheme = darkTheme) {
                AcisRoot { hasHeader ->
                    WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars =
                        !hasHeader && !darkTheme
                }
            }
        }
    }
}
