package eyeaccess.spike.cameraprobe

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * The probe's input method (ADR-045). It has no keys and never types. When its keyboard window is
 * shown for a field in another app, it waits a second for Android to update its process, then
 * measures the camera once ([FrameProbe]) and keeps the line in memory for [ProbeReceiver].
 */
class ProbeInputMethodService : InputMethodService() {

    private val main = Handler(Looper.getMainLooper())
    private var measuring = false

    override fun onCreateInputView(): View = TextView(this).apply {
        setText(R.string.probe_ime_text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
        gravity = Gravity.CENTER
        minHeight = (HEIGHT_DP * resources.displayMetrics.density).roundToInt()
    }

    /** Never fullscreen, and shown even when the emulator reports a hardware keyboard. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return true
    }

    override fun onWindowShown() {
        super.onWindowShown()
        ProbeResults.keyboardShown = true
        if (measuring) return
        measuring = true
        ProbeResults.keyboardResult = null
        main.postDelayed({
            FrameProbe(applicationContext).start { line ->
                ProbeResults.keyboardResult = line
                main.post { measuring = false }
            }
        }, SETTLE_MILLIS)
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        ProbeResults.keyboardShown = false
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private companion object {
        const val SETTLE_MILLIS = 1_000L
        const val TEXT_SP = 18f
        const val HEIGHT_DP = 160
    }
}
