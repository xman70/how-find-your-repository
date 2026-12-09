package eyeaccess.feature.calibration

import org.junit.Assert.assertEquals
import org.junit.Test

/** The decision behind the camera permission screens: the unit part of TEST_PLAN TP-INST-04. */
class CameraPermissionStateTest {

    @Test
    fun grantedWinsWhateverElseIsTrue() {
        for (requested in listOf(false, true)) {
            for (rationale in listOf(false, true)) {
                assertEquals(CameraPermissionState.GRANTED, cameraPermissionState(true, requested, rationale))
            }
        }
    }

    @Test
    fun noRequestAndNoRationaleMeansNotAskedYet() {
        assertEquals(CameraPermissionState.NOT_ASKED, cameraPermissionState(false, false, false))
    }

    @Test
    fun theRationaleFlagMeansAnEarlierRefusalThatMayBeAskedAgain() {
        assertEquals(CameraPermissionState.DENIED, cameraPermissionState(false, false, true))
        assertEquals(CameraPermissionState.DENIED, cameraPermissionState(false, true, true))
    }

    @Test
    fun stillRefusedAfterARequestWithoutTheRationaleFlagIsBlocked() {
        assertEquals(CameraPermissionState.BLOCKED, cameraPermissionState(false, true, false))
    }
}
