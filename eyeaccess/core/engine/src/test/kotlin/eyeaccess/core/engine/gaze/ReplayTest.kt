package eyeaccess.core.engine.gaze

import eyeaccess.core.model.Bounds
import eyeaccess.core.model.DisplayRotation
import eyeaccess.core.model.FACE_LANDMARK_COUNT
import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * TEST_PLAN TP-REPLAY-01: replays recorded landmark traces through the real calibration path
 * (features, trimming, fitting, pointer, validation metrics) and prints the validation summary.
 *
 * Traces hold landmarks and timestamps only, never images, and come only from consenting team
 * members (TEST_PLAN §7). They are not kept in the repository: run with
 * `-Deyeaccess.replayDir=<folder of *.trace files>`. Without traces the test is skipped.
 *
 * Trace format, one record per line, fields separated by spaces; lines starting with # are ignored:
 * - `screen <widthPx> <heightPx> <pixelsPerInch> <ROTATION_0|90|180|270>` once, first;
 * - `frame <timestampNanos> <imageWidth> <imageHeight> <C|V> <targetIndex> <matrix: 16 values or -> <1434 landmark values>`,
 *   where C frames were recorded while calibration target `targetIndex` of TargetLayouts.CALIBRATION
 *   was shown, after its settling time, and V frames likewise for TargetLayouts.VALIDATION. Frames
 *   without a face are written with landmark values `-`.
 */
class ReplayTest {

    private class Trace(val screen: ScreenGeometry, val frames: List<Frame>)

    private class Frame(val t: Long, val width: Int, val height: Int, val validation: Boolean, val target: Int, val face: FaceObservation?)

    private fun parse(lines: Sequence<String>): Trace {
        var screen: ScreenGeometry? = null
        val frames = mutableListOf<Frame>()
        for (line in lines.map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }) {
            val f = line.split(Regex("\\s+"))
            when (f[0]) {
                "screen" -> screen = ScreenGeometry(f[1].toInt(), f[2].toInt(), f[3].toDouble(), DisplayRotation.valueOf(f[4]))
                "frame" -> {
                    val matrixEnd = if (f[6] == "-") 7 else 6 + 16
                    val matrix = if (f[6] == "-") null else FloatArray(16) { f[6 + it].toFloat() }
                    val face = if (f[matrixEnd] == "-") null else FaceObservation(FloatArray(FACE_LANDMARK_COUNT * 3) { f[matrixEnd + it].toFloat() }, emptyMap(), matrix)
                    frames += Frame(f[1].toLong(), f[2].toInt(), f[3].toInt(), f[4] == "V", f[5].toInt(), face)
                }
                else -> error("Unknown record ${f[0]}")
            }
        }
        return Trace(checkNotNull(screen) { "No screen record" }, frames)
    }

    @Test
    fun parsesTheDocumentedFormat() {
        val landmarks = List(FACE_LANDMARK_COUNT * 3) { "0.5" }.joinToString(" ")
        val trace = parse(sequenceOf("# comment", "screen 1080 2400 420.0 ROTATION_0", "frame 10 640 480 C 3 - $landmarks", "frame 20 640 480 V 0 - -"))
        assertEquals(2, trace.frames.size)
        assertEquals(3, trace.frames[0].target)
        assertTrue(trace.frames[1].validation && trace.frames[1].face == null)
    }

    @Test
    fun replaysRecordedTraces() {
        val folder = System.getProperty("eyeaccess.replayDir")?.let(::File)
        val files = folder?.listFiles { file -> file.name.endsWith(".trace") }.orEmpty().sortedBy { it.name }
        assumeTrue("No traces: set -Deyeaccess.replayDir to run TP-REPLAY-01", files.isNotEmpty())
        for (file in files) {
            val trace = file.useLines { parse(it.toList().asSequence()) }
            val screen = trace.screen
            val features = trace.frames.map { frame ->
                frame to frame.face?.let { FeatureExtractor.extract(it, frame.width, frame.height, frame.t) }
            }
            val samples = features.filter { (frame, f) -> !frame.validation && f != null }.map { (frame, f) ->
                CalibrationSample(frame.target, TargetLayouts.CALIBRATION[frame.target].on(screen), f!!)
            }
            val trimmed = SampleTrimming.trim(samples)
            val fit = GazeModelFitter.fit(trimmed)
            check(fit is FitResult.Success) { "${file.name}: fit failed: $fit" }
            val pointer = GazePointer(fit.model, SampleTrimming.opennessBaseline(trimmed.map { it.features })!!, screen)
            val recordings = features.filter { it.first.validation }.groupBy { it.first.target }.map { (target, frames) ->
                ValidationRecording(
                    target,
                    TargetLayouts.VALIDATION[target].on(screen),
                    frames.map { (frame, f) ->
                        val step = pointer.onFrame(GazeFrame(frame.t, if (f != null) TrackingState.TRACKING else TrackingState.FACE_LOST, f))
                        ValidationSample(frame.t, step.raw, step.filtered, f?.viewingDistanceCm ?: Double.NaN)
                    },
                )
            }
            println("TP-REPLAY-01 ${file.name}: model ${fit.model.x.terms}/${fit.model.iris}, ${ValidationMetrics.summarise(recordings, screen)}")
            // Drift correction (ADR-038), replayed causally: each validation target is corrected
            // with what was learned from the targets before it, then counts as a selection of a
            // 2 cm target at its centre, as a dwell selection would.
            val drift = DriftCorrector(screen)
            val correctedPointer = GazePointer(fit.model, SampleTrimming.opennessBaseline(trimmed.map { it.features })!!, screen)
            val halfSize = screen.pixelsPerCm.toFloat()
            val corrected = features.filter { it.first.validation }.groupBy { it.first.target }.map { (target, frames) ->
                val centre = TargetLayouts.VALIDATION[target].on(screen)
                val samples = frames.map { (frame, f) ->
                    val step = correctedPointer.onFrame(GazeFrame(frame.t, if (f != null) TrackingState.TRACKING else TrackingState.FACE_LOST, f))
                    ValidationSample(frame.t, step.raw?.let(drift::apply), step.filtered?.let(drift::apply), f?.viewingDistanceCm ?: Double.NaN)
                }
                val points = samples.mapNotNull { it.filtered }
                if (points.isNotEmpty()) {
                    val mean = ScreenPoint(points.map { it.x }.average().toFloat(), points.map { it.y }.average().toFloat())
                    drift.onSelection(mean, Bounds(centre.x - halfSize, centre.y - halfSize, centre.x + halfSize, centre.y + halfSize))
                }
                ValidationRecording(target, centre, samples)
            }
            println("TP-REPLAY-01 ${file.name} with drift correction: ${ValidationMetrics.summarise(corrected, screen)}")
        }
    }
}
