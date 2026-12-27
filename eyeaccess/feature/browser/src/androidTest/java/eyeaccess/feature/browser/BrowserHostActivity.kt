package eyeaccess.feature.browser

import android.os.Bundle
import androidx.activity.ComponentActivity
import eyeaccess.core.ui.keepPhoneKeyboardClosed

/** Shows the browser's screen in its tests. As in the app's own activity, the phone's keyboard stays closed (ADR-054). */
class BrowserHostActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.keepPhoneKeyboardClosed()
    }
}
