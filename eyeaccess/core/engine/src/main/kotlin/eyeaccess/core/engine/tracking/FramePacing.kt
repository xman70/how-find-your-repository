package eyeaccess.core.engine.tracking

import eyeaccess.core.model.ProcessingDelegate
import eyeaccess.core.model.ThermalLevel

/**
 * Lets frames through at no more than one per [intervalNanos] on average; 0 lets every frame
 * through.
 *
 * It keeps a schedule (the next due time advances by one interval per accepted frame) rather
 * than measuring the time since the last accepted frame. So a 30 fps camera limited to a
 * 50 ms interval gives about 20 fps, not 15. After a gap longer than one interval the
 * schedule restarts, so a pause never causes a burst. [toleranceNanos] absorbs small jitter
 * in frame times. Not thread-safe.
 */
class FrameRateLimiter(private val toleranceNanos: Long = 2_000_000L) {
    init {
        require(toleranceNanos >= 0L) { "toleranceNanos must not be negative" }
    }

    private var nextDueNanos = 0L
    private var scheduled = false

    /** Minimum average time between accepted frames. Changing it restarts the schedule. */
    var intervalNanos: Long = 0L
        set(value) {
            require(value >= 0L) { "intervalNanos must not be negative" }
            if (value != field) scheduled = false
            field = value
        }

    /** Returns true if the frame at [timestampNanos] should be processed. */
    fun tryAcquire(timestampNanos: Long): Boolean {
        if (intervalNanos == 0L) return true
        if (!scheduled || timestampNanos - nextDueNanos > intervalNanos) {
            scheduled = true
            nextDueNanos = timestampNanos + intervalNanos
            return true
        }
        if (timestampNanos + toleranceNanos >= nextDueNanos) {
            nextDueNanos += intervalNanos
            return true
        }
        return false
    }
}

/**
 * How far the frame rate is lowered as the device heats up (ARCHITECTURE §7: adaptive frame
 * rate; TEST_PLAN TP-PERF-03 records the outcome). The intervals are initial values; the
 * Phase 2 soak test on devices decides whether they change.
 */
data class ThermalFramePolicy(
    val moderateIntervalNanos: Long = 50_000_000L, // at most 20 fps
    val severeIntervalNanos: Long = 66_666_667L, // at most 15 fps
    val criticalIntervalNanos: Long = 100_000_000L, // at most 10 fps
) {
    init {
        require(moderateIntervalNanos in 0L..severeIntervalNanos && severeIntervalNanos <= criticalIntervalNanos) {
            "Intervals must not decrease as the thermal level rises"
        }
    }

    /** Minimum interval between processed frames at [level]; null (not reported) means no limit. */
    fun intervalNanos(level: ThermalLevel?): Long = when (level) {
        null, ThermalLevel.NONE, ThermalLevel.LIGHT -> 0L
        ThermalLevel.MODERATE -> moderateIntervalNanos
        ThermalLevel.SEVERE -> severeIntervalNanos
        ThermalLevel.CRITICAL, ThermalLevel.EMERGENCY, ThermalLevel.SHUTDOWN -> criticalIntervalNanos
    }
}

/** The delegates to try, in order, when [preferred] is asked for: CPU is always the last resort. */
fun delegateOrder(preferred: ProcessingDelegate): List<ProcessingDelegate> = when (preferred) {
    ProcessingDelegate.GPU -> listOf(ProcessingDelegate.GPU, ProcessingDelegate.CPU)
    ProcessingDelegate.CPU -> listOf(ProcessingDelegate.CPU)
}

/** Outcome of [createWithFallback]. */
class FallbackResult<T : Any>(
    val value: T?,
    val delegate: ProcessingDelegate?,
    val failures: List<Pair<ProcessingDelegate, Throwable>>,
) {
    /**
     * What failed on each delegate, for testers, such as "GPU: RuntimeException; CPU:
     * ExceptionInInitializerError <- IllegalStateException". Class names only: a failure's message
     * could say anything.
     */
    fun failureNames(): String = failures.joinToString("; ") { (delegate, failure) ->
        "$delegate: " + generateSequence(failure) { it.cause }.take(MAX_CAUSES).joinToString(" <- ") { it.javaClass.simpleName }
    }

    private companion object {
        const val MAX_CAUSES = 4
    }
}

/**
 * Tries [create] with each delegate in [order] and returns the first success (TEST_PLAN
 * TP-PERF-05: the CPU takes over when the GPU fails). Exceptions and linkage errors (for example, a
 * missing native library) are recorded and the next delegate is tried; other errors, such as
 * running out of memory, are not caught.
 */
fun <T : Any> createWithFallback(
    order: List<ProcessingDelegate>,
    create: (ProcessingDelegate) -> T,
): FallbackResult<T> {
    val failures = mutableListOf<Pair<ProcessingDelegate, Throwable>>()
    for (delegate in order) {
        try {
            return FallbackResult(create(delegate), delegate, failures)
        } catch (error: Exception) {
            failures += delegate to error
        } catch (error: LinkageError) {
            failures += delegate to error
        }
    }
    return FallbackResult(null, null, failures)
}
