package eyeaccess.spike.pointer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.graphics.Rect
import android.os.PowerManager
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import eyeaccess.core.engine.interaction.PauseController
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Phase 7 Spike A (ADR-046): an experimental pointer for the whole phone, driven by the same
 * gaze or head pointer as EyeAccess. It is not part of the app's default experience and is not
 * ready for users.
 *
 * What it may do, and nothing more (ADR-044):
 * - It is off until the user turns it on in Android's accessibility settings, and it turns itself
 *   off again at once unless the user agreed on the explanation screen first.
 * - One completed dwell gives at most one tap, one scroll swipe or one global action (Back, Home,
 *   Recent apps, Notifications). Staring at one place gives one tap; it never acts on its own.
 * - Its configuration grants gestures only: it cannot read windows, and Android sends it no
 *   accessibility events, so it sees nothing of other apps' content or of what the user types.
 * - The camera runs only while the pointer is shown, through the app's own camera session; no
 *   image leaves memory (ADR-015). It stops while the screen is off, while EyeAccess itself is
 *   open, while eye control is off in EyeAccess, and when the user turns the pointer off. It
 *   runs on while the pointer is paused, because Resume is selected by looking at it; the
 *   explanation screen says so.
 *
 * Main thread only: every callback and coroutine here runs on it.
 */
class SystemPointerService : AccessibilityService(), LifecycleOwner {

    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    private var scope: CoroutineScope? = null
    private var overlay: PointerOverlay? = null
    private var consentSubscription: AutoCloseable? = null
    private var receiverRegistered = false

    private val screen = MutableStateFlow<ScreenGeometry?>(null)
    private val interactive = MutableStateFlow(true)
    private var paused = false
    private var dwell: PointDwell? = null

    /** The screen the running pointer uses, for gestures started from the bar by touch. */
    private var activeScreen: ScreenGeometry? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> interactive.value = true
                Intent.ACTION_SCREEN_OFF -> interactive.value = false
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val consent = PointerConsent(this)
        val host = SystemPointerHosts.host
        if (!consent.given) {
            // Turning the service on in Android's settings is not consent (ADR-044 b): explain
            // first, and stay off until the user agrees and turns it on again.
            startActivity(Intent(this, SystemPointerIntroActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            disableSelf()
            return
        }
        if (host == null) {
            // Only the app's `spike` build provides a host; without one there is nothing to drive.
            disableSelf()
            return
        }
        consentSubscription = consent.onWithdrawn { disableSelf() }
        registry.currentState = Lifecycle.State.CREATED

        val overlay = PointerOverlay(this, onTarget = ::perform, onSize = { w, h -> screen.value = host.screenGeometry(w, h) })
        overlay.attach()
        overlay.setShown(false)
        this.overlay = overlay

        interactive.value = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        // SCREEN_ON and SCREEN_OFF are "protected" intents "that can only be sent by the system"
        // (Intent reference); the broadcasts guide asks for RECEIVER_EXPORTED for a receiver of
        // system broadcasts. No other app can send these two.
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        receiverRegistered = true

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        this.scope = scope
        val availability = combine(host.settings, host.profiles, screen, host.appVisible, interactive) { settings, profiles, screen, appVisible, interactive ->
            PointerAvailability.of(settings, profiles, screen, appVisible, interactive, host.cameraGranted())
        }.distinctUntilChanged()
        scope.launch {
            availability.collectLatest { show(host, it) }
        }
        instance = this
    }

    private suspend fun show(host: SystemPointerHost, availability: PointerAvailability) {
        val overlay = overlay ?: return
        when (availability) {
            PointerAvailability.Hidden -> {
                overlay.setShown(false)
            }
            is PointerAvailability.Unavailable -> {
                overlay.setShown(true)
                overlay.clearPointer()
                overlay.setStatus(getString(messageOf(availability.reason)))
            }
            is PointerAvailability.Ready -> {
                overlay.setShown(true)
                overlay.setStatus(getString(R.string.pointer_status_starting))
                runPointer(host, availability, overlay)
            }
        }
    }

    /** Runs the camera and the pointer until cancelled, then gives the tracker back to the app. */
    private suspend fun runPointer(host: SystemPointerHost, ready: PointerAvailability.Ready, overlay: PointerOverlay) = coroutineScope {
        val tracker = host.gazeTracker
        val previousProfile = tracker.activeProfile.value
        val previousPointer = tracker.pointerConfig.value
        tracker.setProfile(ready.profile)
        tracker.setPointer(ready.pointer)
        val dwell = PointDwell(radiusPx = (FIXATION_RADIUS_CM * ready.screen.pixelsPerCm).toFloat())
        this@SystemPointerService.dwell = dwell
        activeScreen = ready.screen
        setPaused(false)
        registry.currentState = Lifecycle.State.STARTED
        try {
            launch { host.runCamera(this@SystemPointerService) }
            tracker.samples.filterNotNull().collect { sample -> onSample(sample, ready, dwell, overlay) }
        } finally {
            if (registry.currentState.isAtLeast(Lifecycle.State.STARTED)) registry.currentState = Lifecycle.State.CREATED
            this@SystemPointerService.dwell = null
            activeScreen = null
            overlay.clearPointer()
            tracker.setProfile(previousProfile)
            tracker.setPointer(previousPointer)
        }
    }

    private fun onSample(sample: GazeSample, ready: PointerAvailability.Ready, dwell: PointDwell, overlay: PointerOverlay) {
        overlay.setStatus(statusOf(sample.state)?.let(::getString))
        val usable = sample.state == TrackingState.TRACKING
        val point = sample.point.takeIf { usable }
        val target = point?.let { overlay.targetAt(it) }
        val step = dwell.step(
            timestampNanos = sample.timestampNanos,
            usable = usable,
            point = point,
            requiredDwellNanos = requiredDwell(ready.dwellNanos, target),
            targetAt = { p -> overlay.targetAt(p)?.takeIf { !paused || it == BarTarget.PAUSE } },
            tapsAllowed = !paused,
        )
        overlay.drawPointer(point, step.focus, step.progress, step.focusedTarget)
        when (val selection = step.selection) {
            null -> Unit
            is PointSelection.Tap -> tap(selection.point, ready.screen)
            is PointSelection.Target -> perform(selection.target)
        }
    }

    /**
     * Resume and Turn off need a longer dwell (ARCHITECTURE §9.1): resuming must be deliberate,
     * and after Turn off only Android's accessibility settings can turn the pointer on again.
     */
    private fun requiredDwell(dwellNanos: Long, target: BarTarget?): Long {
        val longer = target == BarTarget.TURN_OFF || (paused && target == BarTarget.PAUSE)
        return if (longer) (dwellNanos * PauseController.DEFAULT_RESUME_DWELL_FACTOR).toLong() else dwellNanos
    }

    private fun tap(point: ScreenPoint, screen: ScreenGeometry) {
        if (!PointerGestures.onScreen(point, screen.widthPx, screen.heightPx)) return
        val path = Path().apply { moveTo(point.x, point.y) }
        // A path of one point is "a touch that doesn't move"; the tap's length is the one the
        // AccessibilityService reference uses for a tap.
        dispatch(GestureDescription.StrokeDescription(path, 0, ViewConfiguration.getTapTimeout().toLong()))
    }

    private fun perform(target: BarTarget) {
        when (target) {
            BarTarget.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            BarTarget.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            BarTarget.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            BarTarget.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            BarTarget.SCROLL_UP, BarTarget.SCROLL_DOWN -> {
                val screen = activeScreen ?: screen.value ?: return
                val line = PointerGestures.scroll(target, screen.widthPx, screen.heightPx)
                val path = Path().apply {
                    moveTo(line.start.x, line.start.y)
                    lineTo(line.end.x, line.end.y)
                }
                dispatch(GestureDescription.StrokeDescription(path, 0, PointerGestures.SWIPE_MILLIS))
            }
            BarTarget.PAUSE -> setPaused(!paused)
            BarTarget.TURN_OFF -> disableSelf()
        }
    }

    private fun dispatch(stroke: GestureDescription.StrokeDescription) {
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    /**
     * The dwell is not reset here: after a dwell on Pause or Resume the target stays selected
     * until the user looks away, so staring on at it cannot toggle the pause back.
     */
    private fun setPaused(paused: Boolean) {
        this.paused = paused
        overlay?.setPaused(paused)
        overlay?.clearPointer()
    }

    private fun statusOf(state: TrackingState): Int? = when {
        paused -> R.string.pointer_status_paused
        state == TrackingState.TRACKING -> null
        state == TrackingState.FACE_LOST -> R.string.pointer_status_face_lost
        state == TrackingState.ERROR -> R.string.pointer_status_camera_error
        else -> R.string.pointer_status_starting
    }

    @StringRes
    private fun messageOf(reason: PointerAvailability.Reason): Int = when (reason) {
        PointerAvailability.Reason.STARTING -> R.string.pointer_status_starting
        PointerAvailability.Reason.EYE_CONTROL_OFF -> R.string.pointer_status_eye_control_off
        PointerAvailability.Reason.NO_CAMERA_PERMISSION -> R.string.pointer_status_no_camera
        PointerAvailability.Reason.DWELL_ONLY -> R.string.pointer_status_dwell_only
        PointerAvailability.Reason.NO_CALIBRATION -> R.string.pointer_status_no_calibration
        PointerAvailability.Reason.NO_HEAD_CENTRE -> R.string.pointer_status_no_head_centre
    }

    /** Android sends this service no events: its configuration asks for none. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        // The camera stops first, so the test hook is cleared only once nothing runs (TP-SPIKE-02).
        scope?.cancel()
        scope = null
        if (instance === this) instance = null
        consentSubscription?.close()
        consentSubscription = null
        if (receiverRegistered) {
            unregisterReceiver(screenReceiver)
            receiverRegistered = false
        }
        overlay?.detach()
        overlay = null
        if (registry.currentState.isAtLeast(Lifecycle.State.CREATED)) registry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    /** The bar targets' bounds on the screen, for the instrumented test. */
    internal fun barTargetBounds(): Map<BarTarget, Rect> = overlay?.targetBounds().orEmpty()

    /** The bar's status line, for the instrumented test; null while there is none. */
    internal val barStatus: String? get() = overlay?.statusText

    /** Whether the pointer is paused, for the instrumented test. */
    internal val isPaused: Boolean get() = paused

    internal companion object {
        /** A fixation is the gaze staying within this distance of where it began. */
        const val FIXATION_RADIUS_CM = 1.5

        /** The running service, for the instrumented test; null when it is not running. */
        @Volatile
        var instance: SystemPointerService? = null
            private set
    }
}
