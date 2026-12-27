package eyeaccess.app

import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.contentcapture.ContentCaptureManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import eyeaccess.core.ui.keepPhoneKeyboardClosed

/** The only activity (ADR-001). */
class MainActivity : ComponentActivity() {

    private val container: AppContainer get() = (application as EyeAccessApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.keepPhoneKeyboardClosed()
        // No screenshot of the app in the recent-apps overview (ADR-033): it can show the user's
        // face (camera setup, calibration), typed text and web pages. API 33 and later; earlier
        // versions have no equivalent short of blocking screenshots altogether.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }
        turnOffContentCapture()
        setContent {
            EyeAccessApp(container)
        }
    }

    /**
     * Turns off Android's Content Capture for this activity (ADR-048). On some devices it is on by
     * default and gives a system service the text of the screens of an app, for features on the
     * device: in EyeAccess that would include typed text and web pages. Android does not keep the
     * choice after a restart, so it is made every time the activity is created. The manager is
     * absent where the device has no such service. Android honours the call only for apps that
     * target API 36 or lower, one of the reasons to stay there (ADR-004). That is also why the
     * method is marked as deprecated. Its replacement, FLAG_SECURE, would forbid every screenshot.
     */
    @Suppress("DEPRECATION")
    private fun turnOffContentCapture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getSystemService(ContentCaptureManager::class.java)?.setContentCaptureEnabled(false)
        }
    }

    /**
     * In scanning mode (ADR-036), Space and Enter from a keyboard or a switch interface select the
     * highlighted row or item. They are taken before any control sees them, so a key never acts
     * twice. Outside scanning mode every key goes on as usual.
     *
     * The method is the public Activity.dispatchKeyEvent of the Android SDK. Lint reports it as
     * RestrictedApi because androidx.core's ComponentActivity, which sits between Activity and
     * androidx.activity's ComponentActivity, overrides it and restricts its override to the
     * AndroidX libraries; the super call still runs that override, as it would without this one.
     */
    @SuppressLint("RestrictedApi")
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

    override fun onDestroy() {
        // An open keyboard outlives a screen that Android rebuilds, for example because the phone
        // was turned. When the app is closed for good, the typed text goes with it (ADR-015).
        if (isFinishing) container.textEntry.cancelCurrent()
        super.onDestroy()
    }

    private companion object {
        /** The keys that switch interfaces commonly send (ADR-036). */
        val SwitchKeys = setOf(KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)
    }
}
