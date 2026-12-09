package eyeaccess.feature.calibration

import eyeaccess.core.engine.tracking.DistanceAdvice
import eyeaccess.core.engine.tracking.FaceMeshTopology
import eyeaccess.core.engine.tracking.LightAdvice
import eyeaccess.core.engine.tracking.PlacementAdvice
import eyeaccess.core.engine.tracking.PositioningReport
import eyeaccess.core.engine.tracking.RollAdvice
import eyeaccess.core.model.FACE_LANDMARK_COUNT
import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.TrackingProblem
import eyeaccess.core.model.TrackingState
import eyeaccess.core.model.TrackingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** The positioning guide's wording and the tester checks of the camera setup screen (Phase 2, TEST_PLAN §3.2). */
class PositioningTextTest {

    private fun report(
        faceFound: Boolean = true,
        distance: DistanceAdvice? = DistanceAdvice.GOOD,
        placement: PlacementAdvice? = PlacementAdvice.CENTRED,
        roll: RollAdvice? = RollAdvice.LEVEL,
        light: LightAdvice = LightAdvice.GOOD,
    ) = PositioningReport(faceFound, distance, placement, roll, light, null, null, null)

    private fun texts(lines: List<AdviceLine>) = lines.map { it.text }

    @Test
    fun aGoodPositionGivesFourPassingLinesInAFixedOrder() {
        val lines = adviceFor(report(), lightToggleHint = true)
        assertEquals(
            listOf(R.string.advice_distance_good, R.string.advice_centred, R.string.advice_level, R.string.advice_light_good),
            texts(lines),
        )
        assertTrue(lines.all { it.ok })
    }

    @Test
    fun withoutAFaceOnlyTheFaceAndLightLinesAppear() {
        val lines = adviceFor(report(faceFound = false, distance = null, placement = null, roll = null), lightToggleHint = false)
        assertEquals(listOf(R.string.advice_no_face, R.string.advice_light_good), texts(lines))
        assertFalse(lines[0].ok)
        assertTrue(lines[1].ok)
    }

    @Test
    fun eachProblemHasItsOwnFailingLine() {
        assertEquals(R.string.advice_move_closer, adviceFor(report(distance = DistanceAdvice.MOVE_CLOSER), false)[0].text)
        assertEquals(R.string.advice_move_back, adviceFor(report(distance = DistanceAdvice.MOVE_BACK), false)[0].text)
        assertEquals(R.string.advice_near_left_edge, adviceFor(report(placement = PlacementAdvice.NEAR_LEFT_EDGE), false)[1].text)
        assertEquals(R.string.advice_near_right_edge, adviceFor(report(placement = PlacementAdvice.NEAR_RIGHT_EDGE), false)[1].text)
        assertEquals(R.string.advice_near_top, adviceFor(report(placement = PlacementAdvice.NEAR_TOP), false)[1].text)
        assertEquals(R.string.advice_near_bottom, adviceFor(report(placement = PlacementAdvice.NEAR_BOTTOM), false)[1].text)
        assertEquals(R.string.advice_tilted, adviceFor(report(roll = RollAdvice.TILTED), false)[2].text)
        assertEquals(R.string.advice_too_bright, adviceFor(report(light = LightAdvice.TOO_BRIGHT), false)[3].text)
        assertEquals(R.string.advice_backlit, adviceFor(report(light = LightAdvice.BACKLIT), false)[3].text)

        val failing = listOf(
            report(distance = DistanceAdvice.MOVE_CLOSER),
            report(placement = PlacementAdvice.NEAR_TOP),
            report(roll = RollAdvice.TILTED),
            report(light = LightAdvice.BACKLIT),
        )
        failing.forEachIndexed { index, failingReport -> assertFalse(adviceFor(failingReport, false)[index].ok) }
    }

    @Test
    fun aDarkPictureMentionsTheQuickSettingsSwitchOnlyWhereItExists() {
        val withHint = adviceFor(report(light = LightAdvice.TOO_DARK), lightToggleHint = true)
        assertEquals(R.string.advice_too_dark, withHint[3].text)
        assertEquals(R.string.advice_too_dark_privacy_toggle, withHint.last().text)
        assertEquals(5, withHint.size)

        val withoutHint = adviceFor(report(light = LightAdvice.TOO_DARK), lightToggleHint = false)
        assertEquals(4, withoutHint.size)
        assertEquals(R.string.advice_too_dark, withoutHint.last().text)
    }

    @Test
    fun theStatusLineFollowsTheTrackingState() {
        assertEquals(R.string.status_stopped, statusText(TrackingStatus.STOPPED, ready = false))
        assertEquals(R.string.status_starting, statusText(TrackingStatus(TrackingState.STARTING), ready = false))
        assertEquals(R.string.status_tracking, statusText(TrackingStatus(TrackingState.TRACKING), ready = false))
        assertEquals(R.string.status_ready, statusText(TrackingStatus(TrackingState.TRACKING), ready = true))
        assertEquals(R.string.status_face_lost, statusText(TrackingStatus(TrackingState.FACE_LOST), ready = true))
        assertEquals(R.string.status_paused, statusText(TrackingStatus(TrackingState.PAUSED_BY_USER), ready = false))
        assertEquals(
            R.string.problem_camera_in_use_title,
            statusText(TrackingStatus(TrackingState.ERROR, TrackingProblem.CAMERA_IN_USE), ready = false),
        )
    }

    @Test
    fun everyProblemHasItsOwnTitleAndExplanation() {
        val texts = TrackingProblem.entries.map(::problemText)
        assertEquals(TrackingProblem.entries.size, texts.map { it.first }.toSet().size)
        assertEquals(TrackingProblem.entries.size, texts.map { it.second }.toSet().size)
        assertTrue(texts.none { it.first == it.second })
    }

    private fun face(points: Map<Int, Pair<Float, Float>>): FaceObservation {
        val values = FloatArray(FACE_LANDMARK_COUNT * 3) { if (it % 3 == 2) 0f else 0.5f }
        points.forEach { (index, point) ->
            values[3 * index] = point.first
            values[3 * index + 1] = point.second
        }
        return FaceObservation(values, emptyMap(), null)
    }

    @Test
    fun theLeftRightCheckComparesTheOuterEyeCorners() {
        // A person facing the camera: their left eye is on the unmirrored image's right.
        val asDocumented = face(mapOf(FaceMeshTopology.LEFT_EYE_OUTER_CORNER to (0.62f to 0.4f), FaceMeshTopology.RIGHT_EYE_OUTER_CORNER to (0.38f to 0.4f)))
        assertTrue(LandmarkChecks.leftIsPersonsLeft(asDocumented))
        val swapped = face(mapOf(FaceMeshTopology.LEFT_EYE_OUTER_CORNER to (0.38f to 0.4f), FaceMeshTopology.RIGHT_EYE_OUTER_CORNER to (0.62f to 0.4f)))
        assertFalse(LandmarkChecks.leftIsPersonsLeft(swapped))
    }

    @Test
    fun theIrisCentreCheckMeasuresPixelsFromTheRingMean() {
        val ring = FaceMeshTopology.LEFT_IRIS_RING
        val centre = FaceMeshTopology.LEFT_IRIS_CENTRE
        val ringPoints = mapOf(
            ring[0] to (0.51f to 0.40f),
            ring[1] to (0.50f to 0.39f),
            ring[2] to (0.49f to 0.40f),
            ring[3] to (0.50f to 0.41f),
        )
        val centred = face(ringPoints + (centre to (0.50f to 0.40f)))
        assertEquals(0f, LandmarkChecks.irisCentreOffsetPixels(centred, ring, centre, 640, 480), 1e-3f)

        // 0.01 of a 640-pixel width to the right and 0.01 of a 480-pixel height down: a 6.4 by 4.8 offset.
        val offset = face(ringPoints + (centre to (0.51f to 0.41f)))
        assertEquals(8f, LandmarkChecks.irisCentreOffsetPixels(offset, ring, centre, 640, 480), 1e-2f)
    }

    @Test
    fun testerNumbersFollowTheLocale() {
        val english = TesterFormat(Locale.ENGLISH)
        val greek = TesterFormat(Locale.forLanguageTag("el-GR"))
        assertEquals("12.3", english.decimal(12.345, "–"))
        assertEquals("12,3", greek.decimal(12.345, "–"))
        assertEquals("–", english.decimal(null, "–"))
        assertEquals("12.5%", english.percent(0.125, "–"))
        assertEquals("–", english.percent(null, "–"))
        assertEquals("87%", english.batteryPercent(87, "–"))
        assertEquals("–", english.batteryPercent(null, "–"))
    }

    @Test
    fun durationsUseMinutesAndSecondsThenHours() {
        val format = TesterFormat(Locale.ENGLISH)
        assertEquals("0:00", format.duration(0L))
        assertEquals("0:00", format.duration(-5_000_000_000L))
        assertEquals("1:05", format.duration(65_000_000_000L))
        assertEquals("59:59", format.duration(3_599_999_999_999L))
        assertEquals("1:02:05", format.duration(3_725_000_000_000L))
    }
}
