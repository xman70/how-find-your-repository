package eyeaccess.core.engine.interaction

import eyeaccess.core.model.FacialGesture
import eyeaccess.core.model.GestureSensitivity

/** How the facial-gesture switch reads Face Landmarker's blendshape scores (ADR-040). */
object GestureScores {

    private const val JAW_OPEN = "jawOpen"
    private const val BROW_INNER_UP = "browInnerUp"
    private const val SMILE_LEFT = "mouthSmileLeft"
    private const val SMILE_RIGHT = "mouthSmileRight"
    private const val BLINK_LEFT = "eyeBlinkLeft"
    private const val BLINK_RIGHT = "eyeBlinkRight"

    /** The only blendshape categories EyeAccess keeps from a frame, by Face Landmarker name. */
    val CATEGORIES: Set<String> = setOf(JAW_OPEN, BROW_INNER_UP, SMILE_LEFT, SMILE_RIGHT, BLINK_LEFT, BLINK_RIGHT)

    /**
     * The score of [gesture], 0 to 1, or null when a category it needs is missing. A smile uses
     * the mean of both sides; an eye close needs both eyes, so it uses the smaller score.
     */
    fun score(gesture: FacialGesture, blendshapes: Map<String, Float>): Float? = when (gesture) {
        FacialGesture.OFF -> null
        FacialGesture.OPEN_MOUTH -> blendshapes[JAW_OPEN]
        FacialGesture.RAISE_EYEBROWS -> blendshapes[BROW_INNER_UP]
        FacialGesture.SMILE -> both(blendshapes, SMILE_LEFT, SMILE_RIGHT)?.let { (a, b) -> (a + b) / 2f }
        FacialGesture.LONG_EYE_CLOSE -> both(blendshapes, BLINK_LEFT, BLINK_RIGHT)?.let { (a, b) -> minOf(a, b) }
    }?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)

    private fun both(blendshapes: Map<String, Float>, first: String, second: String): Pair<Float, Float>? {
        val a = blendshapes[first] ?: return null
        val b = blendshapes[second] ?: return null
        return a to b
    }
}

/**
 * @property onThreshold the score at which a gesture starts.
 * @property offThreshold the score below which it ends; lower than [onThreshold] (hysteresis).
 * @property holdNanos how long the gesture must last before the switch fires.
 * @property refractoryNanos the switch cannot fire again until this long after it fired.
 */
data class GestureSwitchConfig(
    val onThreshold: Float,
    val offThreshold: Float,
    val holdNanos: Long,
    val refractoryNanos: Long,
) {
    init {
        require(onThreshold in 0f..1f && offThreshold in 0f..1f && offThreshold < onThreshold) {
            "Thresholds must be in 0..1 with offThreshold below onThreshold"
        }
        require(holdNanos >= 0L && refractoryNanos >= 0L) { "Times must not be negative" }
    }

    companion object {
        private const val HYSTERESIS = 0.15f
        private const val HOLD_NANOS = 300_000_000L

        /** A natural blink lasts well under this, so a voluntary close must be longer. */
        private const val EYE_CLOSE_HOLD_NANOS = 800_000_000L
        private const val REFRACTORY_NANOS = 600_000_000L

        fun of(gesture: FacialGesture, sensitivity: GestureSensitivity): GestureSwitchConfig {
            val on = when (sensitivity) {
                GestureSensitivity.LOW -> 0.7f
                GestureSensitivity.MEDIUM -> 0.5f
                GestureSensitivity.HIGH -> 0.35f
            }
            val hold = if (gesture == FacialGesture.LONG_EYE_CLOSE) EYE_CLOSE_HOLD_NANOS else HOLD_NANOS
            return GestureSwitchConfig(on, on - HYSTERESIS, hold, REFRACTORY_NANOS)
        }
    }
}

/**
 * @property score the gesture's score in this frame, or null without a face.
 * @property active whether the gesture is being made.
 * @property fired whether the switch fired with this frame.
 */
data class GestureStep(val score: Float?, val active: Boolean, val fired: Boolean)

/**
 * A facial gesture used as a switch (ADR-040): it fires once when the gesture has lasted
 * [GestureSwitchConfig.holdNanos], then not again until the gesture has ended and the refractory
 * time has passed. Pure and not thread-safe.
 */
class FacialGestureSwitch(
    private val gesture: FacialGesture,
    private val config: GestureSwitchConfig = GestureSwitchConfig.of(gesture, GestureSensitivity.MEDIUM),
) {
    private var aboveSinceNanos: Long? = null
    private var latched = false
    private var firedAtNanos = Long.MIN_VALUE
    private var lastNanos: Long? = null

    fun reset() {
        aboveSinceNanos = null
        latched = false
        lastNanos = null
    }

    /** Takes one frame's blendshape scores, or null when no face was tracked. */
    fun onFrame(timestampNanos: Long, blendshapes: Map<String, Float>?): GestureStep {
        val last = lastNanos
        if (last != null && timestampNanos < last) reset()
        lastNanos = timestampNanos
        val score = if (gesture == FacialGesture.OFF || blendshapes == null) null else GestureScores.score(gesture, blendshapes)
        if (score == null) {
            aboveSinceNanos = null
            return GestureStep(null, active = false, fired = false)
        }
        if (latched) {
            if (score <= config.offThreshold && timestampNanos - firedAtNanos >= config.refractoryNanos) latched = false
            return GestureStep(score, active = score > config.offThreshold, fired = false)
        }
        if (score < config.onThreshold) {
            aboveSinceNanos = null
            return GestureStep(score, active = false, fired = false)
        }
        val since = aboveSinceNanos ?: timestampNanos.also { aboveSinceNanos = it }
        if (timestampNanos - since < config.holdNanos) return GestureStep(score, active = true, fired = false)
        latched = true
        firedAtNanos = timestampNanos
        aboveSinceNanos = null
        return GestureStep(score, active = true, fired = true)
    }
}
