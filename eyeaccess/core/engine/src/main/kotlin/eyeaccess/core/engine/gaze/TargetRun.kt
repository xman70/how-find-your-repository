package eyeaccess.core.engine.gaze

import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ScreenPoint

/** A target position as fractions of the window's width and height (0 = left or top edge). */
data class TargetPoint(val fx: Double, val fy: Double) {
    init {
        require(fx in 0.0..1.0 && fy in 0.0..1.0) { "Target fractions must be within 0..1" }
    }

    fun on(screen: ScreenGeometry): ScreenPoint = screen.pointAt(fx, fy)
}

/**
 * The target layouts of ARCHITECTURE §8. Each list is in presentation order, chosen so that
 * consecutive targets are close together.
 */
object TargetLayouts {

    /** 3×3 grid at 10 %, 50 % and 90 %: centre first, then around the edge. */
    val CALIBRATION: List<TargetPoint> = listOf(
        TargetPoint(0.5, 0.5),
        TargetPoint(0.1, 0.1), TargetPoint(0.5, 0.1), TargetPoint(0.9, 0.1),
        TargetPoint(0.9, 0.5), TargetPoint(0.9, 0.9), TargetPoint(0.5, 0.9),
        TargetPoint(0.1, 0.9), TargetPoint(0.1, 0.5),
    )

    /**
     * 4×3 grid that shares no point with [CALIBRATION] and puts at least one target in every
     * third-by-third region, so that the report can show where accuracy is worse. Rows are
     * presented as a serpentine.
     */
    val VALIDATION: List<TargetPoint> = run {
        val columns = listOf(0.15, 0.38, 0.62, 0.85)
        listOf(0.15, 0.5, 0.85).flatMapIndexed { row, fy ->
            val ordered = if (row % 2 == 0) columns else columns.reversed()
            ordered.map { fx -> TargetPoint(fx, fy) }
        }
    }

    /** Quick recalibration: the centre, then the four corners of the calibration grid. */
    val QUICK: List<TargetPoint> = listOf(
        TargetPoint(0.5, 0.5),
        TargetPoint(0.1, 0.1), TargetPoint(0.9, 0.1), TargetPoint(0.9, 0.9), TargetPoint(0.1, 0.9),
    )
}

/** What one target collected. Samples are in arrival order and include unusable frames. */
data class TargetCollection<T>(
    val targetIndex: Int,
    val samples: List<T>,
    val usableSamples: Int,
    val attempts: Int,
    val accepted: Boolean,
) {
    val totalSamples: Int get() = samples.size
}

/** What happened on the frame just processed by [TargetRun.onFrame]. */
enum class TargetEvent { NONE, TARGET_STARTED, TARGET_REPEATED, TARGET_FINISHED, RUN_FINISHED }

/**
 * Pure state machine that presents a list of targets one at a time, driven by camera frame
 * timestamps so that it is deterministic and testable.
 *
 * Each target is shown for [Settings.targetNanos]. Frames in the first [Settings.settleNanos]
 * after onset (the saccade and settling) are discarded. The rest are recorded.
 *
 * With [Settings.repeatInvalidTargets] (calibration), a target is shown again when more than
 * [Settings.maxInvalidFraction] of its recorded frames were unusable (face lost or blink) or fewer
 * than [Settings.minUsableSamples] were usable; after [Settings.maxAttempts] it is given up and
 * marked not accepted. Without it (validation), every target is recorded once, gaps included,
 * because missing data is part of what validation measures.
 */
class TargetRun<T>(val targetCount: Int, val settings: Settings = Settings()) {

    data class Settings(
        val targetNanos: Long = 1_500_000_000L,
        val settleNanos: Long = 400_000_000L,
        val maxInvalidFraction: Double = 0.2,
        val minUsableSamples: Int = 5,
        val maxAttempts: Int = 3,
        val repeatInvalidTargets: Boolean = true,
    ) {
        init {
            require(settleNanos in 0 until targetNanos) { "The settling time must be shorter than the target time" }
            require(maxInvalidFraction in 0.0..1.0 && minUsableSamples >= 1 && maxAttempts >= 1)
        }
    }

    init {
        require(targetCount >= 1) { "At least one target is needed" }
    }

    private val collected = mutableListOf<TargetCollection<T>>()
    private val current = mutableListOf<T>()
    private var usable = 0
    private var onsetNanos: Long? = null
    private var lastNanos: Long? = null

    /** Index of the target on screen, or [targetCount] when the run is over. */
    var targetIndex: Int = 0
        private set

    /** 1-based attempt number of the target on screen. */
    var attempt: Int = 1
        private set

    /** Fraction (0..1) of the current target's time that has passed; drives the shrinking target. */
    var progress: Float = 0f
        private set

    val finished: Boolean get() = targetIndex >= targetCount

    val results: List<TargetCollection<T>> get() = collected.toList()

    /**
     * Processes one frame. [usableSample] is false when the face was lost or the eyes were closed.
     * If time goes backwards (a new clock after a camera restart), the current target starts again.
     */
    fun onFrame(timestampNanos: Long, sample: T, usableSample: Boolean): TargetEvent {
        if (finished) return TargetEvent.NONE
        val previous = lastNanos
        lastNanos = timestampNanos
        if (previous != null && timestampNanos < previous) {
            resetTarget()
            onsetNanos = timestampNanos
            return TargetEvent.TARGET_STARTED
        }
        val onset = onsetNanos
        if (onset == null) {
            onsetNanos = timestampNanos
            progress = 0f
            return TargetEvent.TARGET_STARTED
        }
        val elapsed = timestampNanos - onset
        progress = (elapsed.toDouble() / settings.targetNanos).coerceIn(0.0, 1.0).toFloat()
        if (elapsed < settings.settleNanos) return TargetEvent.NONE
        if (elapsed <= settings.targetNanos) {
            current += sample
            if (usableSample) usable++
            if (elapsed < settings.targetNanos) return TargetEvent.NONE
        }
        return finishTarget()
    }

    private fun finishTarget(): TargetEvent {
        val total = current.size
        val invalidShare = if (total == 0) 1.0 else (total - usable).toDouble() / total
        val good = invalidShare <= settings.maxInvalidFraction && usable >= settings.minUsableSamples
        if (settings.repeatInvalidTargets && !good && attempt < settings.maxAttempts) {
            attempt++
            resetTarget()
            return TargetEvent.TARGET_REPEATED
        }
        val accepted = good || !settings.repeatInvalidTargets
        collected += TargetCollection(targetIndex, current.toList(), usable, attempt, accepted)
        targetIndex++
        attempt = 1
        resetTarget()
        return if (finished) TargetEvent.RUN_FINISHED else TargetEvent.TARGET_FINISHED
    }

    private fun resetTarget() {
        current.clear()
        usable = 0
        onsetNanos = null
        progress = 0f
    }
}
