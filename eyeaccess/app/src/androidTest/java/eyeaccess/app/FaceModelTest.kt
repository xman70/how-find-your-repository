package eyeaccess.app

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.Connection
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.core.logging.TasksStatsDummyLogger
import com.google.mediapipe.tasks.core.logging.TasksStatsLoggerFactory
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import eyeaccess.core.engine.tracking.FaceMeshTopology
import eyeaccess.core.engine.tracking.createWithFallback
import eyeaccess.core.engine.tracking.delegateOrder
import eyeaccess.core.model.ProcessingDelegate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The face model inside the built app (Phase 2): the bundled model loads, the GPU-to-CPU
 * fallback works on this device (TEST_PLAN TP-PERF-05, fallback part), the landmark indices
 * EyeAccess uses match MediaPipe's own lists (ARCHITECTURE §18), and MediaPipe's usage
 * logging is off (ADR-020).
 *
 * These tests use MediaPipe directly because they check the library as the app ships it:
 * the classes come from the app's APK, after the build has rewritten them.
 */
@RunWith(AndroidJUnit4::class)
class FaceModelTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun options(delegate: ProcessingDelegate): FaceLandmarker.FaceLandmarkerOptions =
        FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(
                BaseOptions.builder()
                    // The asset that :core:tracking bundles (FACE_MODEL_ASSET there).
                    .setModelAssetPath("face_landmarker.task")
                    .setDelegate(if (delegate == ProcessingDelegate.GPU) Delegate.GPU else Delegate.CPU)
                    .build(),
            )
            .setRunningMode(RunningMode.IMAGE)
            .setNumFaces(1)
            .build()

    @Test
    fun theBundledModelLoadsOnTheCpuAndFindsNoFaceInABlankImage() {
        FaceLandmarker.createFromOptions(context, options(ProcessingDelegate.CPU)).use { landmarker ->
            val blank = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
            val result = landmarker.detect(BitmapImageBuilder(blank).build())
            assertTrue("A face was found in a blank image", result.faceLandmarks().isEmpty())
        }
    }

    @Test
    fun aModelIsCreatedWithTheGpuOrTheCpuFallback() {
        val created = createWithFallback(delegateOrder(ProcessingDelegate.GPU)) { delegate ->
            FaceLandmarker.createFromOptions(context, options(delegate))
        }
        Log.i(TAG, "delegate fallback: created on ${created.delegate}; failures: ${created.failures.map { (d, e) -> "$d ${e.javaClass.simpleName}" }}")
        created.value.use { landmarker -> assertNotNull("Neither the GPU nor the CPU could run the model", landmarker) }
    }

    private fun indices(connections: Set<Connection>): Set<Int> = connections.flatMap { listOf(it.start(), it.end()) }.toSet()

    @Test
    fun theLandmarkIndicesMatchMediaPipe() {
        assertEquals(FaceMeshTopology.LEFT_IRIS_RING.toSet(), indices(FaceLandmarker.FACE_LANDMARKS_LEFT_IRIS))
        assertEquals(FaceMeshTopology.RIGHT_IRIS_RING.toSet(), indices(FaceLandmarker.FACE_LANDMARKS_RIGHT_IRIS))
        val leftEye = indices(FaceLandmarker.FACE_LANDMARKS_LEFT_EYE)
        assertTrue(leftEye.contains(FaceMeshTopology.LEFT_EYE_OUTER_CORNER) && leftEye.contains(FaceMeshTopology.LEFT_EYE_INNER_CORNER))
        val rightEye = indices(FaceLandmarker.FACE_LANDMARKS_RIGHT_EYE)
        assertTrue(rightEye.contains(FaceMeshTopology.RIGHT_EYE_OUTER_CORNER) && rightEye.contains(FaceMeshTopology.RIGHT_EYE_INNER_CORNER))
    }

    @Test
    fun mediaPipeUsesItsNoOpUsageLogger() {
        val logger = TasksStatsLoggerFactory.create(context, "FaceLandmarker", "IMAGE")
        assertTrue("MediaPipe created ${logger.javaClass.name}, not its no-op logger", logger is TasksStatsDummyLogger)
    }

    @Test
    fun theRemovedLibrariesAreNotInTheApp() {
        for (name in listOf(
            "com.google.android.datatransport.TransportFactory",
            "com.google.android.datatransport.runtime.TransportRuntime",
            "com.google.android.datatransport.cct.CctBackendFactory",
        )) {
            assertThrows("$name is in the app", ClassNotFoundException::class.java) { Class.forName(name) }
        }
        // LiteRT-LM (language models), which MediaPipe Tasks Vision declares but face landmarking does not use.
        assertThrows("The LiteRT-LM native library is in the app", UnsatisfiedLinkError::class.java) {
            System.loadLibrary("litertlm_jni")
        }
    }

    private companion object {
        const val TAG = "EyeAccessTest"
    }
}
