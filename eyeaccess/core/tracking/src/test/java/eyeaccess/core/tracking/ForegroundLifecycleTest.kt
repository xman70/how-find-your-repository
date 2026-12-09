package eyeaccess.core.tracking

import androidx.lifecycle.Lifecycle.State.CREATED
import androidx.lifecycle.Lifecycle.State.DESTROYED
import androidx.lifecycle.Lifecycle.State.INITIALIZED
import androidx.lifecycle.Lifecycle.State.RESUMED
import androidx.lifecycle.Lifecycle.State.STARTED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The rules of the camera's lifecycle (TEST_PLAN TP-INST-05). */
class ForegroundLifecycleTest {

    @Test
    fun theCameraIsStartedOnlyWhileTheScreenAndTheActivityBothAre() {
        assertEquals(RESUMED, boundedState(listOf(RESUMED, RESUMED)))
        assertEquals(STARTED, boundedState(listOf(RESUMED, STARTED)))
        // The activity is in the background while the screen's own lifecycle still says resumed.
        assertEquals(CREATED, boundedState(listOf(RESUMED, CREATED)))
        assertEquals(CREATED, boundedState(listOf(CREATED, RESUMED)))
        assertEquals(DESTROYED, boundedState(listOf(RESUMED, DESTROYED)))
        assertEquals(INITIALIZED, boundedState(listOf(INITIALIZED, RESUMED)))
    }

    @Test
    fun withoutSourcesTheLifecycleIsOver() {
        assertEquals(DESTROYED, boundedState(emptyList()))
    }

    @Test
    fun movesThatALifecycleAllowsAreMade() {
        assertEquals(RESUMED, nextState(INITIALIZED, RESUMED))
        assertEquals(CREATED, nextState(RESUMED, CREATED))
        assertEquals(STARTED, nextState(CREATED, STARTED))
        assertEquals(DESTROYED, nextState(STARTED, DESTROYED))
    }

    @Test
    fun movesThatALifecycleRejectsAreSkipped() {
        assertNull("no change", nextState(STARTED, STARTED))
        assertNull("a destroyed lifecycle never restarts", nextState(DESTROYED, RESUMED))
        assertNull("no lifecycle returns to INITIALIZED", nextState(CREATED, INITIALIZED))
        assertNull("a lifecycle that never began has nothing to destroy", nextState(INITIALIZED, DESTROYED))
    }
}
