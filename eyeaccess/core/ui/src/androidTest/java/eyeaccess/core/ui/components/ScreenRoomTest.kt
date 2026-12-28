package eyeaccess.core.ui.components

import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eyeaccess.core.model.TargetScale
import eyeaccess.core.ui.R
import eyeaccess.core.ui.theme.EyeAccessTheme
import eyeaccess.core.ui.theme.targetHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TP-INST-19: the room that the shared screen layout leaves for a screen's content on small phones,
 * upright and sideways, in the phone's largest type. Before, a long title and the buttons could take
 * all of it, and nothing on the screen could be seen or reached.
 */
@RunWith(AndroidJUnit4::class)
class ScreenRoomTest {

    @get:Rule
    val compose = createComposeRule()

    private data class Case(val window: DpSize, val fontScale: Float, val targets: TargetScale, val hasBack: Boolean)

    private var case by mutableStateOf(Case(UPRIGHT, 1f, TargetScale.LARGE, hasBack = true))
    private var chosen by mutableStateOf("")
    private var pixelsPerDp = 1f
    private var target = 0.dp

    @Test
    fun theContentHasRoomAndEverythingCanBeReached() {
        showCases()
        for (window in listOf(SMALL_UPRIGHT, UPRIGHT, SMALL_SIDEWAYS, SIDEWAYS)) for (fontScale in listOf(1f, 1.3f, LARGEST_TYPE)) {
            for (targets in listOf(TargetScale.LARGE, TargetScale.EXTRA_LARGE)) for (hasBack in listOf(true, false)) {
                val next = Case(window, fontScale, targets, hasBack)
                compose.runOnIdle { case = next }
                compose.waitForIdle()
                val area = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
                assertTrue("Only ${dp(area.height)} for the content in $next", dp(area.height) >= target * 1.5f)
                assertTrue("The content lies under the pause button in $next", dp(area.top) >= target + 8.dp)
                compose.onAllNodes(isHeading()).assertCountEquals(1)
                for (button in listOfNotNull(R.string.core_ui_back.takeIf { hasBack }, R.string.core_ui_scroll_up, R.string.core_ui_scroll_down)) {
                    val node = compose.onNode(button(button)).fetchSemanticsNode()
                    assertTrue("\"${text(button)}\" is cut in $next", node.isWhole())
                    assertTrue("\"${text(button)}\" is ${dp(node.boundsInRoot.height)} high in $next", dp(node.boundsInRoot.height) >= LEAST_BUTTON)
                }
                if (fontScale == LARGEST_TYPE) assertTheLastChoiceCanBeReached(next)
                Log.i(TAG, "TP-INST-19 $window, type x $fontScale, $targets, Back $hasBack: ${dp(area.height)} for the content")
            }
        }
    }

    @Test
    fun theContentKeepsWhatItRemembersWhenThePhoneIsTurned() {
        showCases(rebuild = false)
        repeat(2) { compose.onNode(hasText(COUNTER, substring = true) and hasClickAction()).performClick() }
        compose.runOnIdle { case = case.copy(window = SIDEWAYS) }
        compose.waitForIdle()
        compose.onNode(hasText("$COUNTER 2") and hasClickAction()).assertExists("The content was built anew")
    }

    private fun assertTheLastChoiceCanBeReached(case: Case) {
        var presses = 0
        while (compose.onAllNodes(button(R.string.core_ui_scroll_down) and isEnabled()).fetchSemanticsNodes().isNotEmpty()) {
            assertTrue("The content does not end in $case", ++presses < MOST_PRESSES)
            compose.onNode(button(R.string.core_ui_scroll_down)).performClick()
        }
        val last = hasText(LAST_CHOICE) and hasClickAction()
        assertTrue("The last button is cut in $case", compose.onNode(last).fetchSemanticsNode().isWhole())
        compose.onNode(last).performClick()
        compose.runOnIdle {
            assertEquals("The last button was not chosen in $case", LAST_CHOICE, chosen)
            chosen = ""
        }
    }

    /** Each window is drawn as large as the display allows, so that all of it can be touched. */
    private fun showCases(rebuild: Boolean = true) {
        compose.setContent {
            // The display's own bars are kept clear here, so the screen itself adds nothing for them.
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val shown = case
                    val scale = minOf(constraints.maxWidth / shown.window.width.value, constraints.maxHeight / shown.window.height.value)
                    CompositionLocalProvider(LocalDensity provides Density(scale, shown.fontScale)) {
                        EyeAccessTheme(targetScale = shown.targets, reducedMotion = true) {
                            val height = targetHeight()
                            SideEffect {
                                pixelsPerDp = scale
                                target = height
                            }
                            key(if (rebuild) shown else Unit) { Screen(shown) }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Screen(shown: Case) {
        EyeAccessScreen(title = LONG_TITLE, modifier = Modifier.size(shown.window), onBack = if (shown.hasBack) ({}) else null) {
            var count by remember { mutableIntStateOf(0) }
            DwellButton(onClick = { count++ }, gazeId = "test.counter", modifier = Modifier.fillMaxWidth()) { ButtonLabel("$COUNTER $count") }
            for (choice in listOf("Second", "Third", "Fourth", LAST_CHOICE)) {
                DwellButton(onClick = { chosen = choice }, gazeId = "test.$choice", modifier = Modifier.fillMaxWidth()) { ButtonLabel(choice) }
            }
        }
    }

    private fun text(id: Int): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun button(id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun dp(pixels: Float): Dp = (pixels / pixelsPerDp).dp

    private fun SemanticsNode.isWhole(): Boolean = boundsInRoot.height >= size.height - 1 && boundsInRoot.width >= size.width - 1

    private companion object {
        const val TAG = "EyeAccessTest"

        /** The longest title of the app: the results of the typing test. */
        const val LONG_TITLE = "Αποτελέσματα δοκιμής πληκτρολόγησης"
        const val COUNTER = "Pressed"
        const val LAST_CHOICE = "Last"
        const val LARGEST_TYPE = 2f
        const val MOST_PRESSES = 20

        /** What the bars of a small phone and of a common one leave, upright and sideways. */
        val SMALL_UPRIGHT = DpSize(320.dp, 500.dp)
        val UPRIGHT = DpSize(360.dp, 592.dp)
        val SMALL_SIDEWAYS = DpSize(520.dp, 296.dp)
        val SIDEWAYS = DpSize(592.dp, 336.dp)

        /** The height of large targets, the default, less what rounding to pixels can take. */
        val LEAST_BUTTON = 79.dp
    }
}
