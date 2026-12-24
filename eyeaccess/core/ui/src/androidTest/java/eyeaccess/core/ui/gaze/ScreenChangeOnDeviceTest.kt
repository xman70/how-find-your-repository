package eyeaccess.core.ui.gaze

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.theme.EyeAccessTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device test of a screen change with an animation: for a moment two screens are laid out, and both
 * have targets of the same name, such as Back. The one that stays must answer to the pointer, whichever
 * way the two move. The samples are written by the test, as in [GazeTargetOnDeviceTest].
 */
@RunWith(AndroidJUnit4::class)
class ScreenChangeOnDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    private val samples = MutableStateFlow<GazeSample?>(null)
    private var screen by mutableIntStateOf(1)
    private val selected = mutableListOf<Int>()
    private var millis = 0L

    @Test
    fun backAnswersAfterTheOldScreenFadedOut() = backAnswersAfter(fadeIn(tween(700)) togetherWith fadeOut(tween(700)))

    @Test
    fun backAnswersAfterTheOldScreenShrank() = backAnswersAfter(fadeIn(tween(700)) togetherWith scaleOut(targetScale = 0.7f))

    @Test
    fun backAnswersAfterTheOldScreenSlidAway() =
        backAnswersAfter(slideInHorizontally { it / 4 } + fadeIn() togetherWith slideOutHorizontally { -it / 4 } + fadeOut())

    private fun backAnswersAfter(change: ContentTransform) {
        compose.setContent {
            EyeAccessTheme {
                InteractionHost(samples = samples, dwellTimeMillis = 1_000) {
                    AnimatedContent(targetState = screen, transitionSpec = { change }) { shown ->
                        Column(Modifier.fillMaxSize()) {
                            DwellButton(onClick = { selected += shown }, gazeId = "screen.back", modifier = Modifier.testTag("back $shown")) {
                                Text("Back")
                            }
                        }
                    }
                }
            }
        }
        for (next in 1..4) {
            compose.runOnIdle { screen = next }
            compose.waitForIdle()
            val bounds = compose.onNodeWithTag("back $next").fetchSemanticsNode().boundsInWindow
            look(ScreenPoint(bounds.center.x, bounds.bottom + bounds.height))
            look(ScreenPoint(bounds.center.x, bounds.center.y))
            assertEquals("Back after ${next - 1} screen change(s)", (1..next).toList(), compose.runOnIdle { selected.toList() })
        }
    }

    /** Sends one sample every 50 ms for 1.4 s and lets the UI process each. */
    private fun look(point: ScreenPoint) {
        repeat(28) {
            millis += 50
            samples.value = GazeSample(millis * 1_000_000L, point, 1f, TrackingState.TRACKING, InputKind.EYE_GAZE)
            compose.waitForIdle()
        }
    }
}
