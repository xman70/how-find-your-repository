package eyeaccess.spike.cameraprobe

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * The CI job's way in (ADR-045, TEST_PLAN TP-SPIKE-04): an explicit broadcast from `adb shell am
 * broadcast`, which only callers holding DUMP may send (the manifest). The answer is the
 * broadcast's result string, which `am broadcast` prints:
 * - `probe camera`: measures the camera now, from this process, and answers with the line;
 * - `probe keyboard`: answers with the keyboard's own measurement, made when it was shown;
 * - `probe status`: whether the service is connected and the keyboard shown.
 */
class ProbeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getStringExtra(EXTRA_PROBE)) {
            PROBE_CAMERA -> {
                val pending = goAsync()
                FrameProbe(context.applicationContext).start { line ->
                    pending.resultData = "${ProbeResults.status()} $line"
                    pending.finish()
                }
            }
            PROBE_KEYBOARD -> resultData = "${ProbeResults.status()} keyboard=[${ProbeResults.keyboardResult ?: "none"}]"
            PROBE_STATUS -> resultData = ProbeResults.status()
            else -> resultData = "unknown-probe"
        }
    }

    private companion object {
        const val EXTRA_PROBE = "probe"
        const val PROBE_CAMERA = "camera"
        const val PROBE_KEYBOARD = "keyboard"
        const val PROBE_STATUS = "status"
    }
}
