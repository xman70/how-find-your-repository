package eyeaccess.spike.pointer

import eyeaccess.core.engine.interaction.millisToNanos
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.AxisModel
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.DisplayRotation
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.HeadCentre
import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.PointerConfig
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.SelectionMode
import eyeaccess.core.model.StoredProfiles
import eyeaccess.core.model.ValidationSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** TP-SPIKE-01 (ADR-046): the system pointer follows the user's own EyeAccess settings. */
class PointerAvailabilityTest {

    private val screen = ScreenGeometry(1080, 2400, 420.0, DisplayRotation.ROTATION_0)

    private val profile = CalibrationProfile(
        screen,
        GazeModel(
            IrisPoint.CENTRE,
            AxisModel(ModelTerms.LINEAR, 1.0, listOf(0.0, 0.0), listOf(1.0, 1.0), listOf(540.0, 1000.0, 0.0), 0.0),
            AxisModel(ModelTerms.LINEAR, 1.0, listOf(0.0, 0.0), listOf(1.0, 1.0), listOf(1200.0, 0.0, 1000.0), 0.0),
        ),
        0.15,
        ValidationSummary(12, 12, 0.5, 0.5, null, null, 0.1, 0.2, null, 0.0, null, List(9) { null }, 1.4),
        0L,
        "test",
    )
    private val calibrated = StoredProfiles(mapOf(DisplayRotation.ROTATION_0 to profile))

    private fun of(
        settings: AppSettings? = AppSettings(),
        profiles: StoredProfiles = calibrated,
        screen: ScreenGeometry? = this.screen,
        appVisible: Boolean = false,
        interactive: Boolean = true,
        cameraGranted: Boolean = true,
    ) = PointerAvailability.of(settings, profiles, screen, appVisible, interactive, cameraGranted)

    private fun unavailable(reason: PointerAvailability.Reason) = PointerAvailability.Unavailable(reason)

    @Test
    fun `with a calibration for this screen the eye pointer is ready with the user's dwell time`() {
        val ready = of(settings = AppSettings(dwellTimeMillis = 1_200)) as PointerAvailability.Ready
        assertSame(profile, ready.profile)
        assertEquals(PointerConfig.Eyes, ready.pointer)
        assertEquals(millisToNanos(1_200), ready.dwellNanos)
        assertEquals(screen, ready.screen)
    }

    @Test
    fun `nothing is shown while EyeAccess is open or the screen is off`() {
        assertSame(PointerAvailability.Hidden, of(appVisible = true))
        assertSame(PointerAvailability.Hidden, of(interactive = false))
        // Even before the settings are read or the screen is measured.
        assertSame(PointerAvailability.Hidden, of(settings = null, screen = null, appVisible = true))
    }

    @Test
    fun `it waits for the settings and the screen size`() {
        assertEquals(unavailable(PointerAvailability.Reason.STARTING), of(settings = null))
        assertEquals(unavailable(PointerAvailability.Reason.STARTING), of(screen = null))
    }

    @Test
    fun `eye control off in EyeAccess turns the pointer off too`() {
        assertEquals(unavailable(PointerAvailability.Reason.EYE_CONTROL_OFF), of(settings = AppSettings(eyeControlEnabled = false)))
    }

    @Test
    fun `without the camera permission nothing runs`() {
        assertEquals(unavailable(PointerAvailability.Reason.NO_CAMERA_PERMISSION), of(cameraGranted = false))
    }

    @Test
    fun `scanning is not supported by the system pointer`() {
        assertEquals(unavailable(PointerAvailability.Reason.DWELL_ONLY), of(settings = AppSettings(selectionMode = SelectionMode.SCANNING)))
    }

    @Test
    fun `without a calibration that fits the screen the eye pointer does not start`() {
        assertEquals(unavailable(PointerAvailability.Reason.NO_CALIBRATION), of(profiles = StoredProfiles.EMPTY))
        val otherSize = ScreenGeometry(1440, 3120, 420.0, DisplayRotation.ROTATION_0)
        assertEquals(unavailable(PointerAvailability.Reason.NO_CALIBRATION), of(screen = otherSize))
        val turned = ScreenGeometry(2400, 1080, 420.0, DisplayRotation.ROTATION_90)
        assertEquals(unavailable(PointerAvailability.Reason.NO_CALIBRATION), of(screen = turned))
    }

    @Test
    fun `head control needs its centre and no calibration`() {
        val head = AppSettings(pointerMode = PointerMode.HEAD, headRangeDegrees = 20)
        assertEquals(unavailable(PointerAvailability.Reason.NO_HEAD_CENTRE), of(settings = head))
        val centre = HeadCentre(0.1, -0.05)
        val ready = of(settings = head.copy(headCentre = centre), profiles = StoredProfiles.EMPTY) as PointerAvailability.Ready
        assertEquals(PointerConfig.Head(centre, 20, screen), ready.pointer)
    }
}
