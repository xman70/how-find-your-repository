package eyeaccess.app

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/** The only activity (ADR-001). */
class MainActivity : ComponentActivity() {

    private val container: AppContainer get() = (application as EyeAccessApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // No screenshot of the app in the recent-apps overview (ADR-033): it can show the user's
        // face (camera setup, calibration), typed text and web pages. API 33 and later; earlier
        // versions have no equivalent short of blocking screenshots altogether.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }
        setContent {
            EyeAccessApp(container)
        }
    }

    override fun onStart() {
        super.onStart()
        container.browserSessionIfStarted()?.onAppShown()
    }

    override fun onStop() {
        // Web pages stop running while EyeAccess is not visible (ARCHITECTURE §11).
        container.browserSessionIfStarted()?.onAppHidden()
        super.onStop()
    }
}
