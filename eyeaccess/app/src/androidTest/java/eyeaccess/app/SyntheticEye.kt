package eyeaccess.app

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import eyeaccess.core.model.Bounds
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.GazeFeatures
import eyeaccess.core.model.GazeFrame
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.PointerConfig
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Random

/**
 * Stands where the app has its camera and face model, because no emulator has a face that looks at
 * things: eyes that look at a point of the screen, as the numbers that the camera's pictures would
 * give, and a pointer that is where a test puts it. Its time goes by with what it sends.
 *
 * It is test input only. The app has no way to receive a pointer from anywhere but its camera.
 *
 * @param window the window that the eyes look at.
 * @param letTheAppTakeItIn called after everything that is sent.
 */
internal class SyntheticEye(private val window: () -> ScreenGeometry, private val letTheAppTakeItIn: () -> Unit) : GazeTracker {

    override val frames = MutableStateFlow<GazeFrame?>(null)
    override val samples = MutableStateFlow<GazeSample?>(null)
    override val activeProfile = MutableStateFlow<CalibrationProfile?>(null)
    override val pointerConfig = MutableStateFlow<PointerConfig>(PointerConfig.Eyes)

    override fun setProfile(profile: CalibrationProfile?) {
        activeProfile.value = profile
    }

    override fun setPointer(config: PointerConfig) {
        pointerConfig.value = config
    }

    override fun setDriftCorrection(enabled: Boolean) = Unit

    /** How many controls the app says it has selected with the pointer. */
    var selections = 0
        private set

    override fun reportSelection(pointerMean: ScreenPoint, target: Bounds) {
        selections++
    }

    /** A slow shift of the measured iris position, for example after the head has moved. */
    var driftX = 0.0

    /** Where the eyes look instead of where they are told to, like those of a picture. */
    var staring: (() -> ScreenPoint)? = null

    private val random = Random(1)

    /** The time of what was sent last. */
    var nanos = 1_000_000_000L
        private set

    /** Sends [count] frames of eyes that look at [point], or without a face. */
    fun look(point: ScreenPoint?, count: Int) = repeat(count) {
        nanos += FRAME_NANOS
        send(
            if (point == null) {
                GazeFrame(nanos, TrackingState.FACE_LOST, null)
            } else {
                GazeFrame(nanos, TrackingState.TRACKING, features(staring?.invoke() ?: point, NOISE))
            },
        )
    }

    fun send(frame: GazeFrame) {
        frames.value = frame
        letTheAppTakeItIn()
    }

    /** Sends one place of the pointer, [afterMillis] later than what was sent before. */
    fun point(place: ScreenPoint, afterMillis: Long) {
        nanos += afterMillis * 1_000_000L
        samples.value = GazeSample(nanos, place, 1f, TrackingState.TRACKING, InputKind.EYE_GAZE)
        letTheAppTakeItIn()
    }

    /** The camera's picture is not mirrored: when the person looks to the right, the iris moves left in it. */
    fun features(point: ScreenPoint, noise: Double): GazeFeatures {
        val screen = window()
        return features(
            u = (0.5 - point.x / screen.widthPx) * IRIS_TRAVEL_U + driftX,
            v = (point.y / screen.heightPx - 0.5) * IRIS_TRAVEL_V,
            noise = noise,
        )
    }

    /** The iris at ([u], [v]) in eye widths, with a head that keeps still. */
    fun features(u: Double, v: Double, noise: Double): GazeFeatures {
        fun shaken(value: Double) = value + noise * random.nextGaussian()
        return GazeFeatures(
            timestampNanos = nanos,
            centreU = shaken(u),
            centreV = shaken(v),
            ringU = shaken(u),
            ringV = shaken(v),
            openness = 0.3,
            headYaw = shaken(0.0),
            headPitch = shaken(0.0),
            headRoll = shaken(0.0),
            viewingDistanceCm = 40.0,
            faceX = shaken(0.0),
            faceY = shaken(0.0),
        )
    }

    companion object {
        /** 15 frames a second, and the frames that a dot of 1.5 seconds needs: one to begin, 23 until the time is over. */
        const val FRAME_NANOS = 1_000_000_000L / 15
        const val FRAMES_PER_DOT = 24

        /** How far the iris moves from one edge of the screen to the other, in eye widths, and the camera's noise. */
        const val IRIS_TRAVEL_U = 0.2
        const val IRIS_TRAVEL_V = 0.15
        const val NOISE = 0.002
    }
}

/** Finds the dots of a calibration in a picture of the screen, and lets [eye] look at them. */
internal class DotFollower(private val compose: ComposeTestRule, private val screens: ScreenDriver, private val eye: SyntheticEye) {

    /** Looks at each of [count] dots until it has gone, and returns where they were drawn. */
    fun follow(count: Int): List<ScreenPoint> {
        val places = mutableListOf<ScreenPoint>()
        while (places.size < count) {
            val dot = dot() ?: throw AssertionError("After ${places.size} of $count dots there is no other. Screen:\n${screens.screen()}")
            val isNew = places.isEmpty() || distance(places.last(), dot) > PLACE_TOLERANCE_PX
            if (isNew) places += dot
            eye.look(dot, if (isNew) SyntheticEye.FRAMES_PER_DOT else 1)
        }
        return places
    }

    /** The middle of the red centre of the dot, or null without a dot. */
    private fun dot(): ScreenPoint? {
        val picture = compose.onRoot().captureToImage().toPixelMap()
        var red = 0
        var sumX = 0.0
        var sumY = 0.0
        for (y in 0 until picture.height step PIXEL_STEP) {
            for (x in 0 until picture.width step PIXEL_STEP) {
                val pixel = picture.buffer[picture.bufferOffset + y * picture.stride + x]
                if ((pixel shr 16 and 0xFF) > 200 && (pixel shr 8 and 0xFF) < 60 && (pixel and 0xFF) < 60) {
                    red++
                    sumX += x
                    sumY += y
                }
            }
        }
        return if (red == 0) null else ScreenPoint((sumX / red).toFloat(), (sumY / red).toFloat())
    }

    companion object {
        const val PLACE_TOLERANCE_PX = 3.0
        private const val PIXEL_STEP = 2

        fun distance(a: ScreenPoint, b: ScreenPoint): Double = Math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
    }
}
