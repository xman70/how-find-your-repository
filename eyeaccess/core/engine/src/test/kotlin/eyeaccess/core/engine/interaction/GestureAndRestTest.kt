package eyeaccess.core.engine.interaction

import eyeaccess.core.engine.speech.SpeechChunks
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.FacialGesture
import eyeaccess.core.model.GestureSensitivity
import eyeaccess.core.model.HeadRangeOptions
import eyeaccess.core.model.RestReminderOptions
import eyeaccess.core.model.ScanStepLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TP-UNIT-15 (facial-gesture switch, ADR-040) and TP-UNIT-16 (rest reminders, ADR-039; speech
 * chunks, ADR-041; Phase 6 setting limits).
 */
class GestureAndRestTest {

    private val ms = 1_000_000L

    @Test
    fun gestureScoresReadOnlyTheirCategories() {
        val scores = mapOf("jawOpen" to 0.6f, "mouthSmileLeft" to 0.8f, "mouthSmileRight" to 0.4f, "eyeBlinkLeft" to 0.9f, "eyeBlinkRight" to 0.3f)
        assertEquals(0.6f, GestureScores.score(FacialGesture.OPEN_MOUTH, scores)!!, 1e-6f)
        assertEquals(0.6f, GestureScores.score(FacialGesture.SMILE, scores)!!, 1e-6f)
        // Both eyes must close: the smaller score counts.
        assertEquals(0.3f, GestureScores.score(FacialGesture.LONG_EYE_CLOSE, scores)!!, 1e-6f)
        assertNull(GestureScores.score(FacialGesture.RAISE_EYEBROWS, scores))
        assertNull(GestureScores.score(FacialGesture.OFF, scores))
        assertEquals(1f, GestureScores.score(FacialGesture.OPEN_MOUTH, mapOf("jawOpen" to 1.2f))!!, 0f)
    }

    @Test
    fun theSwitchFiresOnceAfterTheHoldAndRearmsAfterRelease() {
        val switch = FacialGestureSwitch(FacialGesture.OPEN_MOUTH, GestureSwitchConfig.of(FacialGesture.OPEN_MOUTH, GestureSensitivity.MEDIUM))
        val open = mapOf("jawOpen" to 0.7f)
        val closed = mapOf("jawOpen" to 0.1f)
        val fired = mutableListOf<Long>()
        fun feed(from: Long, to: Long, scores: Map<String, Float>) {
            var t = from
            while (t <= to) {
                if (switch.onFrame(t * ms, scores).fired) fired += t
                t += 33
            }
        }
        feed(0, 1_000, open) // fires once at 300 ms, then stays latched however long the mouth stays open
        assertEquals(listOf(330L), fired)
        feed(1_033, 1_200, closed)
        feed(1_233, 2_000, open) // released and refractory over: fires again after 300 ms
        assertEquals(listOf(330L, 1_563L), fired)
    }

    @Test
    fun aShortGestureOrANaturalBlinkDoesNotFire() {
        val mouth = FacialGestureSwitch(FacialGesture.OPEN_MOUTH, GestureSwitchConfig.of(FacialGesture.OPEN_MOUTH, GestureSensitivity.MEDIUM))
        for (t in 0L..200L step 33) assertFalse(mouth.onFrame(t * ms, mapOf("jawOpen" to 0.9f)).fired)
        assertFalse(mouth.onFrame(233 * ms, mapOf("jawOpen" to 0.2f)).fired)
        assertFalse(mouth.onFrame(266 * ms, mapOf("jawOpen" to 0.9f)).fired)

        val eyes = FacialGestureSwitch(FacialGesture.LONG_EYE_CLOSE, GestureSwitchConfig.of(FacialGesture.LONG_EYE_CLOSE, GestureSensitivity.MEDIUM))
        val closedEyes = mapOf("eyeBlinkLeft" to 0.9f, "eyeBlinkRight" to 0.9f)
        // A 400 ms blink: not long enough.
        for (t in 0L..400L step 33) assertFalse(eyes.onFrame(t * ms, closedEyes).fired)
        assertFalse(eyes.onFrame(433 * ms, mapOf("eyeBlinkLeft" to 0.0f, "eyeBlinkRight" to 0.0f)).fired)
        // A deliberate close of 0.8 s fires.
        val fired = (500L..1_400L step 33).count { t -> eyes.onFrame(t * ms, closedEyes).fired }
        assertEquals(1, fired)
    }

    @Test
    fun sensitivitySetsTheThresholdAndALostFaceCancelsTheHold() {
        assertEquals(0.7f, GestureSwitchConfig.of(FacialGesture.SMILE, GestureSensitivity.LOW).onThreshold, 0f)
        assertEquals(0.35f, GestureSwitchConfig.of(FacialGesture.SMILE, GestureSensitivity.HIGH).onThreshold, 0f)
        assertEquals(0.2f, GestureSwitchConfig.of(FacialGesture.SMILE, GestureSensitivity.HIGH).offThreshold, 1e-6f)
        val brows = FacialGestureSwitch(FacialGesture.RAISE_EYEBROWS, GestureSwitchConfig.of(FacialGesture.RAISE_EYEBROWS, GestureSensitivity.HIGH))
        val up = mapOf("browInnerUp" to 0.4f)
        assertTrue(brows.onFrame(0L, up).active)
        assertFalse(brows.onFrame(200 * ms, null).active)
        assertFalse(brows.onFrame(330 * ms, up).fired)
        assertTrue((363L..700L step 33).any { t -> brows.onFrame(t * ms, up).fired })
    }

    @Test
    fun aReminderIsDueAfterTheIntervalOfActiveControl() {
        val minute = 60_000L * ms
        val reminder = RestReminder(intervalNanos = 20 * minute)
        var due = 0
        var t = 0L
        while (t <= 25 * minute) {
            if (reminder.onTick(t, active = true)) due++
            t += 100 * ms
        }
        assertEquals(1, due)
    }

    @Test
    fun pausesShortOfAMinuteDoNotCountButARestStartsAgain() {
        val minute = 60_000L * ms
        val reminder = RestReminder(intervalNanos = 10 * minute)
        var t = 0L
        fun tick(until: Long, active: Boolean): Boolean {
            var due = false
            while (t < until) {
                if (reminder.onTick(t, active)) due = true
                t += 500 * ms
            }
            return due
        }
        assertFalse(tick(6 * minute, active = true))
        assertFalse(tick(6 * minute + 50_000 * ms, active = false)) // 50 s without control: not a rest
        assertTrue(tick(11 * minute, active = true)) // 6 + 4 minutes of active time
        assertFalse(tick(17 * minute, active = true))
        assertFalse(tick(18 * minute + 10_000 * ms, active = false)) // 70 s: a rest
        assertFalse(tick(26 * minute, active = true)) // the count started again
        // The camera stopping for two minutes (no ticks at all) is a rest as well.
        t += 2 * minute
        assertFalse(tick(t + 9 * minute, active = true))
        assertTrue(tick(t + 2 * minute, active = true))
    }

    @Test
    fun remindersAreOffAtZeroAndChangingTheIntervalStartsAgain() {
        val reminder = RestReminder(intervalNanos = 0L)
        for (i in 0..10) assertFalse(reminder.onTick(i * 60_000L * ms, active = true))
        reminder.intervalNanos = 60_000L * ms
        reminder.onTick(0L, active = true)
        assertTrue(reminder.onTick(60_000L * ms - 1, active = true).not())
        assertEquals(60_000L * ms - 1, reminder.activeNanos)
        reminder.intervalNanos = 120_000L * ms
        assertEquals(0L, reminder.activeNanos)
    }

    @Test
    fun speechIsSplitAtSpacesWithinTheEnginesLimit() {
        assertEquals(listOf("one two", "three"), SpeechChunks.split("  one two three ", 8))
        assertEquals(listOf("abcde", "fgh"), SpeechChunks.split("abcdefgh", 5))
        assertEquals(emptyList<String>(), SpeechChunks.split("   ", 10))
        val long = (1..500).joinToString(" ") { "word$it" }
        assertTrue(SpeechChunks.split(long, 100).all { it.length <= 100 })
        assertEquals(long, SpeechChunks.split(long, 100).joinToString(" "))
    }

    @Test
    fun phaseSixSettingsStartOffAndStayWithinTheirLimits() {
        val defaults = AppSettings()
        assertEquals(ScanStepLimits.DEFAULT_MILLIS, defaults.scanStepMillis)
        assertFalse(defaults.driftCorrectionEnabled || defaults.speechEnabled || defaults.pursuitPanelEnabled)
        assertEquals(FacialGesture.OFF, defaults.gestureSwitch)
        assertEquals(RestReminderOptions.OFF, defaults.restReminderMinutes)
        assertNull(defaults.headCentre)

        val odd = AppSettings(scanStepMillis = 1_620, headRangeDegrees = 3, restReminderMinutes = 7).normalized()
        assertEquals(1_500, odd.scanStepMillis)
        assertEquals(10, odd.headRangeDegrees)
        assertEquals(10, odd.restReminderMinutes)
        assertEquals(500, ScanStepLimits.normalize(0))
        assertEquals(5_000, ScanStepLimits.longer(5_000))
        assertEquals(1_250, ScanStepLimits.shorter(1_500))
        assertEquals(HeadRangeOptions.DEFAULT_DEGREES, HeadRangeOptions.normalize(16))
        assertEquals(RestReminderOptions.OFF, RestReminderOptions.normalize(-5))
    }
}
