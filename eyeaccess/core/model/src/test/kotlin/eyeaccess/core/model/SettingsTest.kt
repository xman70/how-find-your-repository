package eyeaccess.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {

    @Test
    fun defaultsMatchTheArchitecture() {
        val d = AppSettings.DEFAULT
        assertEquals(1_000, d.dwellTimeMillis)
        assertFalse(d.onboardingCompleted)
        assertTrue(d.highContrast)
        assertFalse(d.reducedMotion)
        assertFalse(d.settingsWereReset)
        assertEquals(TargetScale.LARGE, d.targetScale)
        // An optional cloud service: off until the user turns it on (ADR-032).
        assertFalse(d.safeBrowsingEnabled)
    }

    @Test
    fun normalizedClampsTheDwellTime() {
        assertEquals(400, AppSettings(dwellTimeMillis = 10).normalized().dwellTimeMillis)
        assertEquals(3_000, AppSettings(dwellTimeMillis = 99_000).normalized().dwellTimeMillis)
        assertEquals(1_200, AppSettings(dwellTimeMillis = 1_200).normalized().dwellTimeMillis)
    }

    @Test
    fun longerAndShorterMoveByWholeSteps() {
        assertEquals(1_100, DwellTimeLimits.longer(1_000))
        assertEquals(900, DwellTimeLimits.shorter(1_000))
        // Values between steps snap to the neighbouring step in the requested direction.
        assertEquals(1_100, DwellTimeLimits.longer(1_050))
        assertEquals(1_000, DwellTimeLimits.shorter(1_050))
    }

    @Test
    fun longerAndShorterStayWithinTheLimits() {
        assertEquals(DwellTimeLimits.MAX_MILLIS, DwellTimeLimits.longer(DwellTimeLimits.MAX_MILLIS))
        assertEquals(DwellTimeLimits.MIN_MILLIS, DwellTimeLimits.shorter(DwellTimeLimits.MIN_MILLIS))
        var value = DwellTimeLimits.MIN_MILLIS
        repeat(100) { value = DwellTimeLimits.longer(value) }
        assertEquals(DwellTimeLimits.MAX_MILLIS, value)
    }

    /** Without eye control there is no pointer to confirm head control with (ADR-037). */
    @Test
    fun settingUpHeadControlTurnsEyeControlOn() {
        val centre = HeadCentre(yawRadians = 0.1, pitchRadians = -0.05)
        val before = AppSettings(eyeControlEnabled = false, dwellTimeMillis = 1_500, selectionMode = SelectionMode.SCANNING)
        val after = before.withHeadControl(centre)
        assertEquals(before.copy(headCentre = centre, pointerMode = PointerMode.HEAD, eyeControlEnabled = true), after)
    }

    @Test
    fun headControlThatIsNotKeptGoesBackToWhatWasBefore() {
        val centre = HeadCentre(yawRadians = 0.1, pitchRadians = -0.05)
        listOf(true, false).forEach { eyeControl ->
            val before = AppSettings(eyeControlEnabled = eyeControl)
            val after = before.withHeadControl(centre).withoutHeadControl(eyeControlBefore = eyeControl)
            // The centre stays, so that head control can be chosen again without a new setup.
            assertEquals(before.copy(headCentre = centre), after)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun gazeSampleRejectsConfidenceOutsideRange() {
        GazeSample(0L, null, confidence = 1.5f, state = TrackingState.TRACKING, inputKind = InputKind.EYE_GAZE)
    }
}
