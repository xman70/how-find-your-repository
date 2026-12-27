package eyeaccess.core.engine.scanning

import eyeaccess.core.engine.interaction.GazeTarget
import eyeaccess.core.engine.interaction.TargetId
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.model.Bounds

/**
 * Timing and grouping of camera-based scanning (ADR-036).
 *
 * @property stepNanos how long each row or item stays highlighted.
 * @property firstStepFactor how much longer the first highlight after a restart stays.
 * @property passesPerRow passes through a row's items without a selection before scanning
 *   returns to the rows.
 * @property maxLinearTargets with this many targets or fewer, items are highlighted one at a time
 *   without rows.
 */
data class ScanConfig(
    val stepNanos: Long,
    val firstStepFactor: Double = 1.5,
    val passesPerRow: Int = 2,
    val maxLinearTargets: Int = 6,
) {
    init {
        require(stepNanos > 0L) { "stepNanos must be positive" }
        require(firstStepFactor >= 1.0 && firstStepFactor.isFinite()) { "firstStepFactor must be finite and at least 1" }
        require(passesPerRow >= 1) { "passesPerRow must be at least 1" }
        require(maxLinearTargets >= 1) { "maxLinearTargets must be at least 1" }
    }
}

/** What scanning highlights: a row of targets or one target, with the area to outline. */
sealed interface ScanFocus {
    val members: List<TargetId>
    val bounds: Bounds

    data class Row(val index: Int, override val members: List<TargetId>, override val bounds: Bounds) : ScanFocus

    data class Item(val target: TargetId, override val bounds: Bounds) : ScanFocus {
        override val members: List<TargetId> get() = listOf(target)
    }
}

/**
 * Steps a highlight through the visible targets so that one reliable input can select any of
 * them (ADR-036). Pure: it holds no clock and no thread (rule R-3); call it from one thread.
 *
 * Call [update] with the current targets on every camera frame, and [select] when the person
 * gives the select input. Targets are taken in reading order. With up to
 * [ScanConfig.maxLinearTargets] targets they are highlighted one at a time; with more, rows are
 * highlighted first and selecting a row steps through its items.
 */
class ScanningController(config: ScanConfig) {

    /** Applies from the next step on. */
    var config: ScanConfig = config

    /** The current highlight, or null when there is nothing to scan. */
    var focus: ScanFocus? = null
        private set

    private var rows: List<List<GazeTarget>> = emptyList()
    private var linear = true
    private var inRow = false
    private var rowIndex = 0
    private var index = 0
    private var passes = 0
    private var stepStartNanos: Long? = null
    private var stepFactor = config.firstStepFactor

    /**
     * Takes the current [targets] and the time, and moves the highlight on when its step is over.
     * While [hold] is true, for example while the pointer is on the Select bar, the highlight
     * stays where it is, and it stays a full step after the hold ends.
     */
    fun update(targets: List<GazeTarget>, nowNanos: Long, hold: Boolean): ScanFocus? {
        relayout(targets)
        if (rows.isEmpty()) {
            focus = null
            stepStartNanos = null
            return null
        }
        val start = stepStartNanos
        when {
            // The first update, or a camera clock that started again: start the step now.
            start == null || nowNanos < start -> stepStartNanos = nowNanos
            hold -> {
                stepStartNanos = nowNanos
                stepFactor = 1.0
            }
            nowNanos - start >= (config.stepNanos * stepFactor).toLong() -> advance(nowNanos)
        }
        focus = currentFocus()
        return focus
    }

    /**
     * The select input. On a row with several targets, scanning moves into the row and null is
     * returned; otherwise the highlighted target is returned and scanning restarts at the top.
     */
    fun select(nowNanos: Long): TargetId? {
        if (rows.isEmpty()) return null
        if (linear || inRow) {
            val selected = currentItem().id
            restart(nowNanos)
            return selected
        }
        val row = rows[index]
        if (row.size == 1) {
            restart(nowNanos)
            return row[0].id
        }
        inRow = true
        rowIndex = index
        index = 0
        passes = 0
        startStep(nowNanos, config.firstStepFactor)
        focus = currentFocus()
        return null
    }

    /** Starts again at the first row or item. */
    fun restart(nowNanos: Long) {
        inRow = false
        index = 0
        passes = 0
        startStep(nowNanos, config.firstStepFactor)
        focus = if (rows.isEmpty()) null else currentFocus()
    }

    private fun startStep(nowNanos: Long, factor: Double) {
        stepStartNanos = nowNanos
        stepFactor = factor
    }

    private fun advance(nowNanos: Long) {
        when {
            linear -> {
                index = (index + 1) % rows[0].size
                startStep(nowNanos, 1.0)
            }
            inRow -> {
                index += 1
                if (index >= rows[rowIndex].size) {
                    index = 0
                    passes += 1
                    if (passes >= config.passesPerRow) {
                        // No selection in this row: highlight it again among the rows.
                        inRow = false
                        index = rowIndex
                        passes = 0
                        startStep(nowNanos, config.firstStepFactor)
                        return
                    }
                }
                startStep(nowNanos, 1.0)
            }
            else -> {
                index = (index + 1) % rows.size
                startStep(nowNanos, 1.0)
            }
        }
    }

    private fun currentItem(): GazeTarget = if (linear) rows[0][index] else rows[rowIndex][index]

    private fun currentFocus(): ScanFocus = when {
        linear || inRow -> currentItem().let { ScanFocus.Item(it.id, it.bounds) }
        else -> rows[index].let { row -> ScanFocus.Row(index, row.map { it.id }, union(row.map { it.bounds })) }
    }

    /** Groups [targets] and keeps the highlight on the same target or row when it still exists. */
    private fun relayout(targets: List<GazeTarget>) {
        val previous = focus
        val ordered = readingOrderRows(targets.filter { it.enabled && it.role == TargetRole.STANDARD })
        val count = ordered.sumOf { it.size }
        val nowLinear = count <= config.maxLinearTargets
        rows = if (nowLinear && count > 0) listOf(ordered.flatten()) else ordered
        val modeChanged = nowLinear != linear
        linear = nowLinear
        if (rows.isEmpty()) {
            inRow = false
            index = 0
            return
        }
        if (previous == null || modeChanged) {
            if (modeChanged || previous == null) resetPosition()
            return
        }
        when {
            linear -> {
                val found = rows[0].indexOfFirst { it.id in previous.members }
                if (found >= 0) index = found else resetPosition()
            }
            inRow && previous is ScanFocus.Item -> {
                val r = rows.indexOfFirst { row -> row.any { it.id == previous.target } }
                if (r >= 0) {
                    rowIndex = r
                    index = rows[r].indexOfFirst { it.id == previous.target }
                } else {
                    resetPosition()
                }
            }
            !inRow && previous is ScanFocus.Row -> {
                val first = previous.members.firstOrNull()
                val r = rows.indexOfFirst { row -> row.any { it.id == first } }
                if (r >= 0) index = r else resetPosition()
            }
            else -> resetPosition()
        }
    }

    private fun resetPosition() {
        inRow = false
        index = 0
        rowIndex = 0
        passes = 0
        stepFactor = config.firstStepFactor
        stepStartNanos = null
    }

    companion object {
        /**
         * Puts [targets] in reading order and groups them into rows: a row is the targets, taken
         * from the top, whose vertical centres lie within the height of the row's first target.
         */
        fun readingOrderRows(targets: List<GazeTarget>): List<List<GazeTarget>> {
            val sorted = targets.sortedWith(compareBy<GazeTarget>({ it.bounds.top }, { it.bounds.left }))
            val result = mutableListOf<MutableList<GazeTarget>>()
            var bandTop = 0f
            var bandBottom = 0f
            for (target in sorted) {
                val centre = (target.bounds.top + target.bounds.bottom) / 2f
                val row = result.lastOrNull()
                if (row != null && centre >= bandTop && centre <= bandBottom) {
                    row += target
                } else {
                    result += mutableListOf(target)
                    bandTop = target.bounds.top
                    bandBottom = target.bounds.bottom
                }
            }
            return result.map { row -> row.sortedBy { it.bounds.left } }
        }

        private fun union(all: List<Bounds>): Bounds = Bounds(
            left = all.minOf { it.left },
            top = all.minOf { it.top },
            right = all.maxOf { it.right },
            bottom = all.maxOf { it.bottom },
        )
    }
}
