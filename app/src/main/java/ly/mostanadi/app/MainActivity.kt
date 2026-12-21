package ly.mostanadi.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import ly.mostanadi.app.data.files.DocumentVaultManager
import ly.mostanadi.app.ui.MostanadiApp

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Wipe any leftover ephemeral preview or capture files on cold start.
        DocumentVaultManager.clearEphemeralFiles(applicationContext)

        // Protect sensitive records/documents by default until user opts out in Settings.
        val prefs = getSharedPreferences("mostanadi_settings", MODE_PRIVATE)
        applySecureScreen(prefs.getBoolean("secure_screen", true))

        setContent {
            MostanadiApp(
                onSecureScreenChanged = { enabled -> applySecureScreen(enabled) }
            )
        }
    }

    private fun applySecureScreen(enabled: Boolean) {
        if (enabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
