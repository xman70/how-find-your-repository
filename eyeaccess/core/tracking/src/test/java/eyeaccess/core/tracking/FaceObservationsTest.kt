package eyeaccess.core.tracking

import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import eyeaccess.core.model.FACE_LANDMARK_COUNT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The mapping from MediaPipe result types to FaceObservation (numbers only). */
class FaceObservationsTest {

    private fun landmarks(count: Int = FACE_LANDMARK_COUNT): List<NormalizedLandmark> =
        List(count) { i -> NormalizedLandmark.create(i / 1000f, i / 2000f, -i / 4000f) }

    @Test
    fun copiesEveryLandmarkInOrder() {
        val face = FaceObservations.from(landmarks(), null, null)
        assertEquals(FACE_LANDMARK_COUNT * 3, face.landmarks.size)
        assertEquals(0.473f, face.x(473), 1e-6f)
        assertEquals(0.2365f, face.y(473), 1e-6f)
        assertEquals(-0.11825f, face.z(473), 1e-6f)
        assertEquals(0f, face.x(0), 0f)
    }

    @Test
    fun keepsBlendshapeScoresByName() {
        val categories = listOf(
            Category.create(0.9f, 9, "eyeBlinkLeft", ""),
            Category.create(0.1f, 10, "eyeBlinkRight", ""),
        )
        val face = FaceObservations.from(landmarks(), categories, null)
        assertEquals(0.9f, face.blendshapes.getValue("eyeBlinkLeft"), 0f)
        assertEquals(0.1f, face.blendshapes.getValue("eyeBlinkRight"), 0f)
    }

    @Test
    fun keepsA16ValueMatrixAsACopyAndDropsAnyOther() {
        val matrix = FloatArray(16) { it.toFloat() }
        val face = FaceObservations.from(landmarks(), null, matrix)
        matrix[0] = 99f
        assertEquals(0f, face.transformMatrix!![0], 0f)
        assertNull(FaceObservations.from(landmarks(), null, FloatArray(9)).transformMatrix)
        assertTrue(FaceObservations.from(landmarks(), null, null).blendshapes.isEmpty())
    }

    @Test(expected = UnexpectedLandmarkCountException::class)
    fun aMeshWithoutIrisLandmarksIsRejected() {
        FaceObservations.from(landmarks(468), null, null)
    }
}
