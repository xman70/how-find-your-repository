package eyeaccess.spike.pointer

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard
import eyeaccess.core.ui.theme.EyeAccessTheme

/**
 * The system pointer's explanation and consent screen (ADR-044 b, ADR-046). Android's
 * accessibility settings open it as the service's settings screen, and the service opens it when
 * it was turned on without consent.
 *
 * It says what the pointer does, that the camera runs while another app is in front, what it
 * reads and keeps, and how to stop it. Consent is given only by "I agree"; leaving the screen in
 * any other way gives none. This screen works by touch: it is not gaze-operable, which is one of
 * the spike's recorded limits.
 */
class SystemPointerIntroActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val consent = PointerConsent(this)
        setContent {
            EyeAccessTheme {
                var agreed by remember { mutableStateOf(consent.given) }
                EyeAccessScreen(title = stringResource(R.string.pointer_intro_title)) {
                    Text(
                        stringResource(R.string.pointer_intro_experimental),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    NoticeCard(stringResource(R.string.pointer_intro_what_title), stringResource(R.string.pointer_intro_what))
                    NoticeCard(stringResource(R.string.pointer_intro_camera_title), stringResource(R.string.pointer_intro_camera))
                    NoticeCard(stringResource(R.string.pointer_intro_data_title), stringResource(R.string.pointer_intro_data))
                    NoticeCard(stringResource(R.string.pointer_intro_stop_title), stringResource(R.string.pointer_intro_stop))
                    if (!agreed) {
                        DwellButton(onClick = { consent.give(); agreed = true }, gazeId = "pointer.agree") {
                            ButtonLabel(stringResource(R.string.pointer_intro_agree))
                        }
                        DwellButton(onClick = ::finish, gazeId = "pointer.notNow", style = DwellButtonStyle.Secondary) {
                            ButtonLabel(stringResource(R.string.pointer_intro_not_now))
                        }
                    } else {
                        Text(
                            stringResource(R.string.pointer_intro_agreed),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        DwellButton(onClick = ::openAccessibilitySettings, gazeId = "pointer.openSettings") {
                            ButtonLabel(stringResource(R.string.pointer_intro_open_settings))
                        }
                        // Withdrawing turns a running pointer off at once: the service listens for it.
                        DwellButton(onClick = { consent.withdraw(); agreed = false }, gazeId = "pointer.withdraw", style = DwellButtonStyle.Secondary) {
                            ButtonLabel(stringResource(R.string.pointer_intro_withdraw))
                        }
                        DwellButton(onClick = ::finish, gazeId = "pointer.close", style = DwellButtonStyle.Secondary) {
                            ButtonLabel(stringResource(R.string.pointer_intro_close))
                        }
                    }
                }
            }
        }
    }

    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            // Some devices have no such screen; the explanation above still says where to go.
        }
    }
}
