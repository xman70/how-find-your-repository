package eyeaccess.spike.cameraprobe

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * The probe's accessibility service (ADR-045). It does nothing but exist: while Android keeps it
 * bound, the probe's process is bound as Spike A's would be, and [ProbeReceiver] measures the
 * camera from that process. Its configuration asks for no events and no window content.
 */
class ProbeAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        ProbeResults.serviceConnected = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        ProbeResults.serviceConnected = false
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
