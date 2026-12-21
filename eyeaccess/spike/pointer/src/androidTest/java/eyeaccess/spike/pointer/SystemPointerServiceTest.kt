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
 * stays off without consent, taps once per dwell, goes back from its bar, pauses, hides while
 * EyeAccess is open and turns itself off. A scripted tracker replaces the camera, which the
 * emulators do not have; whether the camera itself runs from the service is the camera probe's
 * question (TP-SPIKE-04).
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
            // Four dwell times on one place: one tap, never a series.
            look(centre, DWELL_MILLIS * 4)
            SystemClock.sleep(SETTLE_MILLIS)
            assertEquals(1, onActivity(scenario) { it.clicks.get() })
            // It cannot read other apps' windows: Android gives it no window content.
            assertNull(onMain { service.rootInActiveWindow })
            log("one tap at $centre")
        }
    }

    @Test
    fun aDwellOnBackGoesBack() {
        consent.give()
        ActivityScenario.launch(PointerTargetActivity::class.java).use { scenario ->
            val service = startPointer()
            val back = onMain { service.barTargetBounds().getValue(BarTarget.BACK) }
            look(ScreenPoint(back.exactCenterX(), back.exactCenterY()), DWELL_MILLIS * 2)
            waitUntil("the screen goes back") { scenario.state == Lifecycle.State.DESTROYED }
        }
    }

    @Test
    fun whilePausedNothingIsTappedUntilResume() {
        consent.give()
        ActivityScenario.launch(PointerTargetActivity::class.java).use { scenario ->
            val service = startPointer()
            val pause = onMain { service.barTargetBounds().getValue(BarTarget.PAUSE) }
            val pauseCentre = ScreenPoint(pause.exactCenterX(), pause.exactCenterY())
            val centre = onActivity(scenario) { it.buttonCentreOnScreen() }
            look(pauseCentre, DWELL_MILLIS * 2)
            assertTrue(onMain { service.isPaused })
            look(centre, DWELL_MILLIS * 3)
            SystemClock.sleep(SETTLE_MILLIS)
            assertEquals(0, onActivity(scenario) { it.clicks.get() })
            // Resume needs 1.5 times the dwell time.
            look(pauseCentre, DWELL_MILLIS * 3)
            assertFalse(onMain { service.isPaused })
            look(centre, DWELL_MILLIS * 2)
            SystemClock.sleep(SETTLE_MILLIS)
            assertEquals(1, onActivity(scenario) { it.clicks.get() })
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
        val off = onMain { service.barTargetBounds().getValue(BarTarget.TURN_OFF) }
        // Turn off needs 1.5 times the dwell time.
        look(ScreenPoint(off.exactCenterX(), off.exactCenterY()), DWELL_MILLIS * 3)
        waitUntil("the service turns itself off") { !isEnabled() && SystemPointerService.instance == null }
        waitUntil("the camera stops") { !host.cameraRunning }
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

    /** Sends a tracked sample at [point] every frame for [millis]. */
    private fun look(point: ScreenPoint, millis: Long) {
        val end = SystemClock.uptimeMillis() + millis
        while (SystemClock.uptimeMillis() < end) {
            host.tracker.samples.value = GazeSample(System.nanoTime(), point, 1f, TrackingState.TRACKING, InputKind.HEAD_POINTER)
            SystemClock.sleep(FRAME_MILLIS)
        }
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
