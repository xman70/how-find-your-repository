package eyeaccess.core.tracking

import android.content.Context
import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import eyeaccess.core.model.FACE_LANDMARK_COUNT
import eyeaccess.core.model.FaceObservation
import eyeaccess.core.model.ProcessingDelegate

/** The model file that the build adds to this module's assets (build.gradle.kts, `modelAsset`). */
internal const val FACE_MODEL_ASSET = "face_landmarker.task"

/** Creates MediaPipe Face Landmarker instances (ARCHITECTURE §5, step 3). */
internal object FaceLandmarkerFactory {

    /**
     * Initial confidence thresholds: MediaPipe's documented defaults (0.5). Phase 3 revisits them
     * with the calibration data.
     */
    private const val MIN_CONFIDENCE = 0.5f

    /**
     * Creates a live-stream landmarker for one face on [delegate]. Throws if the delegate or the
     * model cannot be loaded; the caller falls back to the CPU (TEST_PLAN TP-PERF-05).
     *
     * [onResult] receives each result. MediaPipe also hands back a copy of the frame with each
     * result; it is ignored and never kept (ARCHITECTURE §13.1).
     */
    fun createLiveStream(
        context: Context,
        delegate: ProcessingDelegate,
        onResult: (FaceLandmarkerResult) -> Unit,
        onError: (RuntimeException) -> Unit,
    ): FaceLandmarker {
        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(baseOptions(delegate))
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumFaces(1)
            .setMinFaceDetectionConfidence(MIN_CONFIDENCE)
            .setMinFacePresenceConfidence(MIN_CONFIDENCE)
            .setMinTrackingConfidence(MIN_CONFIDENCE)
            .setOutputFaceBlendshapes(true)
            .setOutputFacialTransformationMatrixes(true)
            .setResultListener { result, _ -> onResult(result) }
            .setErrorListener { error -> onError(error) }
            .build()
        return FaceLandmarker.createFromOptions(context, options)
    }

    private fun baseOptions(delegate: ProcessingDelegate): BaseOptions =
        BaseOptions.builder()
            .setModelAssetPath(FACE_MODEL_ASSET)
            .setDelegate(
                when (delegate) {
                    ProcessingDelegate.GPU -> Delegate.GPU
                    ProcessingDelegate.CPU -> Delegate.CPU
                },
            )
            .build()
}

/** The landmark count did not match the face mesh: the model file is not the expected one. */
internal class UnexpectedLandmarkCountException(count: Int) :
    IllegalStateException("The face model returned $count landmarks; expected $FACE_LANDMARK_COUNT")

/** Converts MediaPipe results to [FaceObservation]: numbers only, no pixels. */
internal object FaceObservations {

    /** The first face of [result], or null when no face was found. */
    fun from(result: FaceLandmarkerResult): FaceObservation? {
        val faces = result.faceLandmarks()
        if (faces.isEmpty()) return null
        return from(
            landmarks = faces[0],
            blendshapes = result.faceBlendshapes().orElse(null)?.firstOrNull(),
            transformMatrix = result.facialTransformationMatrixes().orElse(null)?.firstOrNull(),
        )
    }

    /**
     * Copies one face's values. Throws [UnexpectedLandmarkCountException] unless there are
     * [FACE_LANDMARK_COUNT] landmarks. A matrix that does not have 16 values is dropped.
     */
    fun from(
        landmarks: List<NormalizedLandmark>,
        blendshapes: List<Category>?,
        transformMatrix: FloatArray?,
    ): FaceObservation {
        if (landmarks.size != FACE_LANDMARK_COUNT) throw UnexpectedLandmarkCountException(landmarks.size)
        val values = FloatArray(FACE_LANDMARK_COUNT * 3)
        landmarks.forEachIndexed { index, landmark ->
            values[3 * index] = landmark.x()
            values[3 * index + 1] = landmark.y()
            values[3 * index + 2] = landmark.z()
        }
        val scores = blendshapes.orEmpty().associate { it.categoryName() to it.score() }
        val matrix = transformMatrix?.takeIf { it.size == 16 }?.copyOf()
        return FaceObservation(values, scores, matrix)
    }
}
