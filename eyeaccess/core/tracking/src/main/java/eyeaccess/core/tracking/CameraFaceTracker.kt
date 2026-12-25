package eyeaccess.core.tracking

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Size
import androidx.annotation.MainThread
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import eyeaccess.core.engine.tracking.FrameRateLimiter
import eyeaccess.core.engine.tracking.PositioningAssessor
import eyeaccess.core.engine.tracking.ThermalFramePolicy
import eyeaccess.core.engine.tracking.TrackingQualityMonitor
import eyeaccess.core.engine.tracking.createWithFallback
import eyeaccess.core.engine.tracking.delegateOrder
import eyeaccess.core.model.FaceTracker
import eyeaccess.core.model.FrameStatistics
import eyeaccess.core.model.ProcessingDelegate
import eyeaccess.core.model.ThermalLevel
import eyeaccess.core.model.TrackedFrame
import eyeaccess.core.model.TrackingDiagnostics
import eyeaccess.core.model.TrackingProblem
import eyeaccess.core.model.TrackingState
import eyeaccess.core.model.TrackingStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * The camera face tracker (Phase 2; ARCHITECTURE §5 to §7).
 *
 * The front camera feeds CameraX `ImageAnalysis` (RGBA, about 640×480, keep-only-latest). Each
 * admitted frame is turned upright and passed to MediaPipe Face Landmarker in live-stream mode;
 * the result becomes a [TrackedFrame] that holds numbers only. Frames, bitmaps and the
 * preview stay in memory and on screen: nothing is saved, logged or sent (ADR-006,
 * TEST_PLAN TP-PRIV-03 and TP-PRIV-05). This class does not map gaze to the screen; that is
 * Phase 3.
 *
 * The camera and the face model run only inside [run], which [TrackingCameraView] calls while
 * it is on screen and the app is visible, and both are released when [run] ends.
 *
 * Threads: [run] and the camera-state observer run on the main thread; frames on one analysis
 * thread; results and model errors on MediaPipe's thread. Shared state is guarded by one lock
 * per session.
 */
class CameraFaceTracker(context: Context) : FaceTracker {

    private val appContext: Context = context.applicationContext

    private val statusState = MutableStateFlow(TrackingStatus.STOPPED)
    private val frameState = MutableStateFlow<TrackedFrame?>(null)
    private val diagnosticsState = MutableStateFlow<TrackingDiagnostics?>(null)

    // The main processor, because it is the only one that has run the face model in a test so far.
    // Testers can choose the graphics processor; the phones decide the default (ADR-006, TP-PERF-05).
    private val delegateState = MutableStateFlow(ProcessingDelegate.CPU)
    private val surfaceRequestState = MutableStateFlow<SurfaceRequest?>(null)
    private val resetRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val runLock = Mutex()
    private val viewfinderCount = MutableStateFlow(0)

    /** Number of camera previews on screen; while one is shown it runs the session with a preview. */
    internal val viewfinders: StateFlow<Int> = viewfinderCount.asStateFlow()

    internal fun viewfinderOpened() = viewfinderCount.update { it + 1 }

    internal fun viewfinderClosed() = viewfinderCount.update { maxOf(0, it - 1) }

    override val status: StateFlow<TrackingStatus> = statusState.asStateFlow()
    override val frames: StateFlow<TrackedFrame?> = frameState.asStateFlow()
    override val diagnostics: StateFlow<TrackingDiagnostics?> = diagnosticsState.asStateFlow()
    override val preferredDelegate: StateFlow<ProcessingDelegate> = delegateState.asStateFlow()

    /** Surface requests for the live preview, shown only by [TrackingCameraView]. */
    internal val surfaceRequests: StateFlow<SurfaceRequest?> = surfaceRequestState.asStateFlow()

    override fun setPreferredDelegate(delegate: ProcessingDelegate) {
        delegateState.value = delegate
    }

    override fun resetDiagnostics() {
        resetRequests.tryEmit(Unit)
    }

    /**
     * Runs the front camera and the face model until the calling coroutine is cancelled, then
     * releases both. Only one session runs at a time; a second call waits for the first.
     *
     * Without [withPreview] only image analysis is bound: that is the gaze session, which runs
     * behind every screen while gaze control is on and shows no camera image.
     */
    @MainThread
    internal suspend fun run(lifecycleOwner: LifecycleOwner, withPreview: Boolean = true) {
        runLock.withLock {
            try {
                Session(lifecycleOwner, withPreview).run()
            } finally {
                statusState.value = TrackingStatus.STOPPED
                frameState.value = null
                diagnosticsState.value = null
                surfaceRequestState.value = null
            }
        }
    }

    /**
     * Runs the gaze session, image analysis without a preview, for a component that is not one
     * of the app's screens: the Phase 7 system pointer spike (ADR-046), whose accessibility
     * service is [lifecycleOwner]. As [run], it waits for any other session to end first.
     */
    @MainThread
    suspend fun runGazeSession(lifecycleOwner: LifecycleOwner) = run(lifecycleOwner, withPreview = false)

    /** What the tracker needs to remember about a submitted frame until its result arrives. */
    private class PendingFrame(
        val timestampMillis: Long,
        val entryNanos: Long,
        val width: Int,
        val height: Int,
        val luma: LumaGrid,
    )

    private inner class Session(private val lifecycleOwner: LifecycleOwner, private val withPreview: Boolean) {

        /** A face model instance and the delegate it runs on. Its callbacks name it as their source. */
        private inner class ActiveLandmarker(val delegate: ProcessingDelegate) {
            val landmarker: FaceLandmarker = FaceLandmarkerFactory.createLiveStream(
                context = appContext,
                delegate = delegate,
                onResult = { result -> onResult(this, result) },
                onError = { error -> onModelError(this, error) },
            )
        }

        private val lock = Any()

        // Guarded by lock.
        private val monitor = TrackingQualityMonitor()
        private val limiter = FrameRateLimiter()
        private val pending = ArrayDeque<PendingFrame>()
        private var monitorStarted = false
        private var measuring = false
        private var faceState = TrackingState.STARTING
        private var lastFaceNanos = 0L
        private var cameraProblem: TrackingProblem? = null
        private var modelProblem: TrackingProblem? = null
        private var activeDelegate: ProcessingDelegate? = null
        private var gpuFallbackReason: String? = null
        private var modelFailure: String? = null
        private var analysisWidth: Int? = null
        private var analysisHeight: Int? = null
        private var thermal: ThermalLevel? = null
        private var maxThermal: ThermalLevel? = null
        private var batteryAtStart: Int? = null

        private val thermalPolicy = ThermalFramePolicy()
        private val clock = MonotonicMillis() // analysis thread only

        /** The model in use. Read and replaced only on the analysis thread. */
        @Volatile
        private var landmarker: ActiveLandmarker? = null

        suspend fun run() {
            synchronized(lock) { publishStatusLocked() }
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                failAndWait(TrackingProblem.CAMERA_PERMISSION_MISSING)
            }
            val provider = try {
                ProcessCameraProvider.awaitInstance(appContext)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (ignored: Exception) {
                failAndWait(TrackingProblem.CAMERA_FAILED)
            }
            val hasFrontCamera = try {
                provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            } catch (ignored: Exception) {
                false
            }
            if (!hasFrontCamera) failAndWait(TrackingProblem.NO_FRONT_CAMERA)

            val executor = Executors.newSingleThreadExecutor { task -> Thread(task, "EyeAccess-analysis") }
            val analysisDispatcher = executor.asCoroutineDispatcher()
            val preview = Preview.Builder()
                .setResolutionSelector(PREVIEW_RESOLUTION)
                .build()
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(ANALYSIS_RESOLUTION)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            val useCases: Array<UseCase> = if (withPreview) arrayOf(preview, analysis) else arrayOf(analysis)
            val cameraStateObserver = Observer<CameraState> { state -> onCameraState(state) }
            val thermalWatcher = ThermalWatcher(appContext)
            var camera: Camera? = null
            try {
                if (withPreview) preview.setSurfaceProvider { request -> surfaceRequestState.value = request }
                analysis.setAnalyzer(executor) { image -> analyze(image) }
                val bound = try {
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, *useCases)
                } catch (ignored: IllegalArgumentException) {
                    failAndWait(TrackingProblem.CAMERA_FAILED)
                } catch (ignored: IllegalStateException) {
                    failAndWait(TrackingProblem.CAMERA_FAILED)
                }
                camera = bound
                bound.cameraInfo.cameraState.observe(lifecycleOwner, cameraStateObserver)
                synchronized(lock) { applyThermalLocked(thermalWatcher.current()) }
                thermalWatcher.start(ContextCompat.getMainExecutor(appContext)) { level ->
                    synchronized(lock) { applyThermalLocked(level) }
                }
                coroutineScope {
                    launch { delegateState.collect { wanted -> load(wanted, analysisDispatcher) } }
                    launch {
                        // Without this both keep the rotation that the display had when they were bound.
                        displayRotations(appContext).collect { rotation ->
                            preview.targetRotation = rotation
                            analysis.targetRotation = rotation
                        }
                    }
                    launch { resetRequests.collect { restartMeasurements() } }
                    launch {
                        while (true) {
                            publishDiagnostics()
                            delay(DIAGNOSTICS_PERIOD_MILLIS)
                        }
                    }
                    awaitCancellation()
                }
            } finally {
                withContext(NonCancellable) {
                    camera?.cameraInfo?.cameraState?.removeObserver(cameraStateObserver)
                    thermalWatcher.stop()
                    analysis.clearAnalyzer()
                    provider.unbind(*useCases)
                    // Queued behind any frame still being analysed, so the model is not in use.
                    val last = withContext(analysisDispatcher) { landmarker.also { landmarker = null } }
                    synchronized(lock) {
                        measuring = false
                        pending.clear()
                    }
                    withContext(analysisDispatcher) { last?.landmarker?.close() }
                    analysisDispatcher.close()
                }
            }
        }

        /** Shows [problem] and keeps it on screen until the session is cancelled. */
        private suspend fun failAndWait(problem: TrackingProblem): Nothing {
            synchronized(lock) {
                cameraProblem = problem
                publishStatusLocked()
            }
            awaitCancellation()
        }

        /**
         * Replaces the face model with one on [wanted], falling back from the GPU to the CPU
         * (TEST_PLAN TP-PERF-05). Measurements restart with the new model.
         */
        private suspend fun load(wanted: ProcessingDelegate, analysisDispatcher: CoroutineDispatcher) {
            val previous = withContext(NonCancellable + analysisDispatcher) { landmarker.also { landmarker = null } }
            synchronized(lock) {
                measuring = false
                pending.clear()
                activeDelegate = null
                modelProblem = null
                modelFailure = null
                faceState = TrackingState.STARTING
                publishStatusLocked()
            }
            // On the thread that submits the frames, as Google's sample asks of apps that use the GPU.
            val created = withContext(NonCancellable + analysisDispatcher) {
                previous?.landmarker?.close()
                createWithFallback(delegateOrder(wanted)) { delegate -> ActiveLandmarker(delegate) }
            }
            try {
                currentCoroutineContext().ensureActive()
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable + analysisDispatcher) { created.value?.landmarker?.close() }
                throw cancelled
            }
            val active = created.value
            val battery = batteryPercent(appContext)
            synchronized(lock) {
                created.failures.firstOrNull { (delegate, _) -> delegate == ProcessingDelegate.GPU }?.let { (_, error) ->
                    gpuFallbackReason = error.javaClass.simpleName
                }
                if (active == null) {
                    modelProblem = TrackingProblem.LANDMARKER_FAILED
                    modelFailure = created.failureNames()
                    publishStatusLocked()
                    return
                }
                activeDelegate = active.delegate
                startMeasuringLocked(System.nanoTime(), battery)
            }
            withContext(NonCancellable + analysisDispatcher) { landmarker = active }
        }

        private fun restartMeasurements() {
            val battery = batteryPercent(appContext)
            synchronized(lock) {
                if (measuring) startMeasuringLocked(System.nanoTime(), battery)
            }
        }

        private fun startMeasuringLocked(nowNanos: Long, battery: Int?) {
            monitor.start(nowNanos)
            monitorStarted = true
            pending.clear()
            measuring = true
            maxThermal = thermal
            batteryAtStart = battery
        }

        private fun applyThermalLocked(level: ThermalLevel?) {
            thermal = level
            val highest = maxThermal
            if (level != null && (highest == null || level > highest)) maxThermal = level
            limiter.intervalNanos = thermalPolicy.intervalNanos(level)
        }

        // Main thread.
        private fun onCameraState(state: CameraState) {
            val error = state.error
            synchronized(lock) {
                if (cameraProblem == TrackingProblem.CAMERA_PERMISSION_MISSING || cameraProblem == TrackingProblem.NO_FRONT_CAMERA) return
                cameraProblem = when {
                    error != null -> cameraProblemFor(error.code)
                    state.type == CameraState.Type.OPEN -> null
                    else -> cameraProblem
                }
                publishStatusLocked()
            }
        }

        // Analysis thread.
        private fun analyze(image: ImageProxy) {
            val now = System.nanoTime()
            val active = landmarker
            val rotation = image.imageInfo.rotationDegrees
            val frame: Bitmap? = try {
                if (active != null && admit(now)) image.toBitmap() else null
            } catch (ignored: RuntimeException) {
                // Unsupported format or a failed conversion. The frame is counted as received
                // but neither skipped nor submitted, so it shows as a gap in the diagnostics.
                null
            } finally {
                image.close()
            }
            if (frame == null || active == null) return
            submit(active, frame, rotation, now)
        }

        /** Counts the frame and applies the thermal frame-rate limit (ARCHITECTURE §7). */
        private fun admit(nowNanos: Long): Boolean = synchronized(lock) {
            if (!measuring) return false
            monitor.onCameraFrame(nowNanos)
            if (limiter.tryAcquire(nowNanos)) {
                true
            } else {
                monitor.onSkipped()
                false
            }
        }

        private fun submit(active: ActiveLandmarker, frame: Bitmap, rotation: Int, entryNanos: Long) {
            val upright = try {
                FrameConversion.upright(frame, rotation)
            } catch (ignored: RuntimeException) {
                return
            }
            val luma = FrameConversion.lumaGrid(upright)
            val timestampMillis = clock.next(entryNanos)
            synchronized(lock) {
                if (!measuring) return
                analysisWidth = upright.width
                analysisHeight = upright.height
                pending.addLast(PendingFrame(timestampMillis, entryNanos, upright.width, upright.height, luma))
                while (pending.size > MAX_PENDING_FRAMES) pending.removeFirst()
                monitor.onSubmitted(timestampMillis, entryNanos)
            }
            try {
                active.landmarker.detectAsync(BitmapImageBuilder(upright).build(), timestampMillis)
            } catch (error: RuntimeException) {
                onModelError(active, error)
            }
        }

        // MediaPipe's thread.
        private fun onResult(source: ActiveLandmarker, result: FaceLandmarkerResult) {
            val doneNanos = System.nanoTime()
            val face = try {
                FaceObservations.from(result)
            } catch (ignored: UnexpectedLandmarkCountException) {
                synchronized(lock) {
                    if (landmarker === source) {
                        modelProblem = TrackingProblem.LANDMARKER_FAILED
                        measuring = false
                        publishStatusLocked()
                    }
                }
                return
            }
            val timestampMillis = result.timestampMs()
            val submitted = synchronized(lock) {
                if (!measuring) return
                // Frames before this one got no result: the model dropped them while busy.
                while (pending.isNotEmpty() && pending.first().timestampMillis < timestampMillis) pending.removeFirst()
                if (pending.firstOrNull()?.timestampMillis != timestampMillis) return // from an earlier measuring period
                val frame = pending.removeFirst()
                monitor.onResult(timestampMillis, doneNanos, face != null)
                if (face != null) {
                    lastFaceNanos = doneNanos
                    faceState = TrackingState.TRACKING
                } else if (faceState == TrackingState.STARTING || doneNanos - lastFaceNanos >= FACE_LOST_AFTER_NANOS) {
                    faceState = TrackingState.FACE_LOST
                }
                publishStatusLocked()
                frame
            }
            val box = face?.let(PositioningAssessor::boundingBox)
            frameState.value = TrackedFrame(
                timestampNanos = submitted.entryNanos,
                imageWidth = submitted.width,
                imageHeight = submitted.height,
                sceneLuma = submitted.luma.mean(),
                faceLuma = box?.let(submitted.luma::meanInside),
                face = face,
            )
        }

        // MediaPipe's thread or the analysis thread.
        private fun onModelError(source: ActiveLandmarker, error: RuntimeException) {
            if (landmarker !== source) return // a model being replaced
            if (source.delegate == ProcessingDelegate.GPU) {
                synchronized(lock) { gpuFallbackReason = error.javaClass.simpleName }
                delegateState.value = ProcessingDelegate.CPU // load() switches to the CPU
            } else {
                synchronized(lock) {
                    modelProblem = TrackingProblem.LANDMARKER_FAILED
                    measuring = false
                    publishStatusLocked()
                }
            }
        }

        private fun publishStatusLocked() {
            val problem = cameraProblem ?: modelProblem
            statusState.value = if (problem != null) {
                TrackingStatus(TrackingState.ERROR, problem)
            } else {
                TrackingStatus(faceState)
            }
        }

        private fun publishDiagnostics() {
            val battery = batteryPercent(appContext)
            val now = System.nanoTime()
            diagnosticsState.value = synchronized(lock) {
                TrackingDiagnostics(
                    statistics = if (monitorStarted) monitor.statistics(now) else FrameStatistics.EMPTY,
                    delegate = activeDelegate,
                    analysisWidth = analysisWidth,
                    analysisHeight = analysisHeight,
                    thermal = thermal,
                    maxThermal = maxThermal,
                    frameIntervalLimitMillis = limiter.intervalNanos / 1_000_000L,
                    batteryAtStartPercent = batteryAtStart,
                    batteryNowPercent = battery,
                    gpuFallbackReason = gpuFallbackReason,
                    modelFailure = modelFailure,
                )
            }
        }
    }

    companion object {
        /**
         * The front-camera preview is mirrored, like a mirror (CameraX's default mirror mode,
         * MIRROR_MODE_ON_FRONT_ONLY). Overlays drawn on it flip landmark x coordinates.
         */
        const val PREVIEW_IS_MIRRORED: Boolean = true

        /** Face lost only after this long without a face, so that one missed frame does not flicker. */
        private const val FACE_LOST_AFTER_NANOS = 500_000_000L
        private const val DIAGNOSTICS_PERIOD_MILLIS = 500L
        private const val MAX_PENDING_FRAMES = 32

        // 4:3 for both streams, so the preview shows the field of view that is analysed.
        private val PREVIEW_RESOLUTION: ResolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()

        /** About 640×480 to start with; the Phase 2 benchmark decides (ARCHITECTURE §5). */
        private val ANALYSIS_RESOLUTION: ResolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
            .build()
    }
}
