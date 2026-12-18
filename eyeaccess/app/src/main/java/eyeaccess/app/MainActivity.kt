package eyeaccess.app

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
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

    /**
     * In scanning mode (ADR-036), Space and Enter from a keyboard or a switch interface select the
     * highlighted row or item. They are taken before any control sees them, so a key never acts
     * twice. Outside scanning mode every key goes on as usual.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (container.scanningActive.value && event.keyCode in SwitchKeys) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) container.switchKeyPresses.tryEmit(Unit)
            return true
        }
        return super.dispatchKeyEvent(event)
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

    private companion object {
        /** The keys that switch interfaces commonly send (ADR-036). */
        val SwitchKeys = setOf(KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)
    }
}
