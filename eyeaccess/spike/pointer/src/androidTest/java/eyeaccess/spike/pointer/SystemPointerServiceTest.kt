package eyeaccess.spike.pointer

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.ComponentName
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.HeadCentre
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.PointerConfig
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TEST_PLAN TP-SPIKE-02 (ADR-044, ADR-046): the system pointer asks Android for gestures only,
 * stays off without consent, taps once per dwell, goes back from its bar, keeps the bar's buttons
 * in place, pauses, hides while EyeAccess is open and turns itself off. A scripted tracker
 * replaces the camera, which the emulators do not have; whether the camera itself runs from the
 * service is the camera probe's question (TP-SPIKE-04).
 *
 * Where a selection is expected, the test looks until it happens: the dwell engine counts at most
 * 100 ms per sample, so an emulator that stutters needs longer than the dwell time. Where none
 * may happen, it looks for a fixed time.
 */
@RunWith(AndroidJUnit4::class)
class SystemPointerServiceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val component = ComponentName(context, SystemPointerService::class.java)

    // Accessibility services are suppressed while a UiAutomation without this flag is connected.
    private val automation: UiAutomation by lazy {
        instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    }

    private val consent = PointerConsent(context)
    private lateinit var host: FakePointerHost

    @Before
    fun setUp() {
        disableService()
        consent.withdraw()
        // Head control drives the pointer here, so the test needs no calibration profile.
        host = FakePointerHost(
            AppSettings(dwellTimeMillis = DWELL_MILLIS.toInt(), pointerMode = PointerMode.HEAD, headCentre = HeadCentre(0.0, 0.0)),
        )
        SystemPointerHosts.host = host
    }

    @After
    fun tearDown() {
        disableService()
        consent.withdraw()
        SystemPointerHosts.host = null
    }

    @Test
    fun itAsksAndroidForGesturesOnlyAndIsOffUntilTurnedOn() {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        val info = manager.installedAccessibilityServiceList.single { it.isOurs() }
        // Gestures and nothing else: no window content, no key events, no fingerprint gestures.
        assertEquals(AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES, info.capabilities)
        // No accessibility events of any type.
        assertEquals(0, info.eventTypes)
        assertEquals(SystemPointerIntroActivity::class.java.name, info.settingsActivityName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) assertTrue(info.isAccessibilityTool)
        assertFalse(isEnabled())
        log("installed and off: capabilities=${info.capabilities} eventTypes=${info.eventTypes}")
    }

    @Test
    fun withoutConsentItExplainsAndTurnsItselfOff() {
        val monitor = instrumentation.addMonitor(SystemPointerIntroActivity::class.java.name, null, false)
        try {
            enableService()
            val intro = checkNotNull(instrumentation.waitForMonitorWithTimeout(monitor, TIMEOUT_MILLIS)) { "the explanation screen opens" }
            waitUntil("the service turns itself off") { !isEnabled() && SystemPointerService.instance == null }
            assertFalse(host.cameraRunning)
            assertFalse(consent.given)
            intro.finish()
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun oneDwellTapsOnceWhereTheUserLooks() {
        consent.give()
        ActivityScenario.launch(PointerTargetActivity::class.java).use { scenario ->
            val service = startPointer()
            assertEquals(Lifecycle.State.STARTED, host.cameraLifecycle)
            val centre = onActivity(scenario) { it.buttonCentreOnScreen() }
            val clicks = onActivity(scenario) { it.clicks }
            val millis = lookUntil(centre, "the tap arrives") { clicks.get() > 0 }
            // Looking on at the same place for three more dwell times: one tap, never a series.
            look(centre, DWELL_MILLIS * 3)
            SystemClock.sleep(SETTLE_MILLIS)
            assertEquals(1, clicks.get())
            // It cannot read other apps' windows: Android gives it no window content.
            assertNull(onMain { service.rootInActiveWindow })
            log("one tap at $centre after $millis ms of looking (dwell time $DWELL_MILLIS ms)")
        }
    }

    @Test
    fun aDwellOnBackGoesBack() {
        consent.give()
        ActivityScenario.launch(PointerTargetActivity::class.java).use { scenario ->
            val service = startPointer()
            lookUntil(service.centreOf(BarTarget.BACK), "the screen goes back") { scenario.state == Lifecycle.State.DESTROYED }
        }
    }

    @Test
    fun theBarsButtonsStayInPlaceWhileTheStatusLineChanges() {
        consent.give()
        val service = startPointer()
        // Until the first tracked sample the status line says that the pointer is starting.
        waitUntil("the status line shows") { onMain { service.barStatus } != null }
        settle()
        val places = onMain { service.barTargetBounds() }
        // One sample of each kind, too few for a dwell: tracked (no status line), then no face.
        for (state in listOf(TrackingState.TRACKING, TrackingState.FACE_LOST)) {
            send(ScreenPoint(1f, 1f), state)
            waitUntil("the status line follows $state") { (onMain { service.barStatus } == null) == (state == TrackingState.TRACKING) }
            settle()
            assertEquals("The bar's buttons moved with the status line ($state)", places, onMain { service.barTargetBounds() })
        }
        log("bar: ${places.size} buttons stay in place with and without the status line")
    }

    @Test
    fun whilePausedNothingIsTappedUntilResume() {
        consent.give()
        ActivityScenario.launch(PointerTargetActivity::class.java).use { scenario ->
            val service = startPointer()
            val pause = service.centreOf(BarTarget.PAUSE)
            val centre = onActivity(scenario) { it.buttonCentreOnScreen() }
            val clicks = onActivity(scenario) { it.clicks }
            lookUntil(pause, "the pointer pauses") { onMain { service.isPaused } }
            look(centre, DWELL_MILLIS * 3)
            SystemClock.sleep(SETTLE_MILLIS)
            assertEquals(0, clicks.get())
            // Resume needs 1.5 times the dwell time: less than that leaves the pointer paused.
            look(pause, DWELL_MILLIS * 5 / 4)
            assertTrue("Resume took no longer than an ordinary dwell", onMain { service.isPaused })
            lookUntil(pause, "the pointer resumes") { !onMain { service.isPaused } }
            lookUntil(centre, "the tap arrives") { clicks.get() > 0 }
        }
    }

    @Test
    fun whileEyeAccessIsOpenThePointerHidesAndTheCameraStops() {
        consent.give()
        val service = startPointer()
        host.appVisible.value = true
        waitUntil("the camera stops") { !host.cameraRunning }
        assertEquals(Lifecycle.State.CREATED, onMain { service.lifecycle.currentState })
        // The tracker is given back to the app as it was.
        assertEquals(PointerConfig.Eyes, host.tracker.pointerConfig.value)
        host.appVisible.value = false
        waitUntil("the camera runs again") { host.cameraRunning }
    }

    @Test
    fun eyeControlOffInEyeAccessStopsTheCamera() {
        consent.give()
        startPointer()
        host.settings.value = host.settings.value!!.copy(eyeControlEnabled = false)
        waitUntil("the camera stops") { !host.cameraRunning }
        assertTrue(isEnabled())
    }

    @Test
    fun turnOffTurnsThePointerOff() {
        consent.give()
        val service = startPointer()
        val off = service.centreOf(BarTarget.TURN_OFF)
        // Turn off needs 1.5 times the dwell time: less than that leaves the pointer on.
        look(off, DWELL_MILLIS * 5 / 4)
        assertTrue("Turn off took no longer than an ordinary dwell", isEnabled())
        val millis = lookUntil(off, "the service turns itself off") { !isEnabled() && SystemPointerService.instance == null }
        waitUntil("the camera stops") { !host.cameraRunning }
        log("turned off after ${DWELL_MILLIS * 5 / 4 + millis} ms of looking (it needs ${DWELL_MILLIS * 3 / 2} ms of dwell)")
    }

    @Test
    fun withdrawingConsentTurnsThePointerOff() {
        consent.give()
        startPointer()
        consent.withdraw()
        waitUntil("the service turns itself off") { !isEnabled() && SystemPointerService.instance == null }
        waitUntil("the camera stops") { !host.cameraRunning }
    }

    /** Turns the service on and waits until the pointer runs with its bar laid out. */
    private fun startPointer(): SystemPointerService {
        enableService()
        waitUntil("the service connects") { SystemPointerService.instance != null }
        val service = SystemPointerService.instance!!
        waitUntil("the camera starts") { host.cameraRunning }
        waitUntil("the bar is laid out") { onMain { service.barTargetBounds().size } == BarTarget.entries.size }
        return service
    }

    private fun SystemPointerService.centreOf(target: BarTarget): ScreenPoint {
        val bounds = onMain { barTargetBounds().getValue(target) }
        return ScreenPoint(bounds.exactCenterX(), bounds.exactCenterY())
    }

    private fun send(point: ScreenPoint, state: TrackingState = TrackingState.TRACKING) {
        host.tracker.samples.value = GazeSample(System.nanoTime(), point, 1f, state, InputKind.HEAD_POINTER)
    }

    /** Sends a tracked sample at [point] every frame for [millis]. */
    private fun look(point: ScreenPoint, millis: Long) {
        val end = SystemClock.uptimeMillis() + millis
        while (SystemClock.uptimeMillis() < end) {
            send(point)
            SystemClock.sleep(FRAME_MILLIS)
        }
    }

    /** Sends a tracked sample at [point] every frame until [condition] holds; returns how long that took. */
    private fun lookUntil(point: ScreenPoint, what: String, condition: () -> Boolean): Long {
        val start = SystemClock.uptimeMillis()
        var samples = 0
        while (!condition()) {
            val millis = SystemClock.uptimeMillis() - start
            check(millis < TIMEOUT_MILLIS) {
                "Looked at $point for $millis ms ($samples samples) without this: $what. " +
                    "Enabled ${isEnabled()}, running ${SystemPointerService.instance != null}, " +
                    "paused ${SystemPointerService.instance?.isPaused}, camera ${host.cameraRunning}"
            }
            send(point)
            samples++
            SystemClock.sleep(FRAME_MILLIS)
        }
        return SystemClock.uptimeMillis() - start
    }

    /** Lets the overlay's windows lay themselves out. */
    private fun settle() {
        instrumentation.waitForIdleSync()
        SystemClock.sleep(SETTLE_MILLIS)
    }

    private fun AccessibilityServiceInfo.isOurs(): Boolean {
        val service = resolveInfo.serviceInfo
        return service.packageName == component.packageName && service.name == component.className
    }

    private fun isEnabled(): Boolean =
        context.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.isOurs() }

    private fun enableService() {
        shell("settings put secure enabled_accessibility_services ${component.flattenToString()}")
        shell("settings put secure accessibility_enabled 1")
    }

    private fun disableService() {
        shell("settings delete secure enabled_accessibility_services")
        waitUntil("the service is off") { SystemPointerService.instance == null }
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    private fun <T> onActivity(scenario: ActivityScenario<PointerTargetActivity>, block: (PointerTargetActivity) -> T): T {
        var result: Result<T>? = null
        scenario.onActivity { result = runCatching { block(it) } }
        return result!!.getOrThrow()
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (!condition()) {
            check(SystemClock.uptimeMillis() < end) { "Timed out waiting until $what" }
            SystemClock.sleep(POLL_MILLIS)
        }
    }

    private fun log(message: String) {
        Log.i("EyeAccessTest", "TP-SPIKE-02 $message")
    }

    private companion object {
        const val DWELL_MILLIS = 600L
        const val FRAME_MILLIS = 33L
        const val SETTLE_MILLIS = 700L
        const val POLL_MILLIS = 50L
        const val TIMEOUT_MILLIS = 15_000L
    }
}
