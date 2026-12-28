package eyeaccess.core.ui.components

import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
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
 * upright and sideways, up to the phone's largest type, also beside or above the Select bar of
 * scanning. Until Phase 8 a long title and the buttons could take all of it, and nothing on the
 * screen could be seen or reached.
 */
@RunWith(AndroidJUnit4::class)
class ScreenRoomTest {

    @get:Rule
    val compose = createComposeRule()

    /** What stands over or in the top of a screen: most have Back, Home has only the gaze pause button, and before a calibration there is neither. */
    private enum class Top { BACK, PAUSE_ONLY, NOTHING }

    private data class Case(val window: DpSize, val fontScale: Float, val targets: TargetScale, val top: Top, val scanning: Boolean = false) {
        val isSideways get() = window.width > window.height
        val hasPause get() = top != Top.NOTHING
    }

    private var case by mutableStateOf(Case(UPRIGHT, 1f, TargetScale.LARGE, Top.BACK))
    private var chosen by mutableStateOf("")
    private var pixelsPerDp = 1f
    private var target = 0.dp

    @Test
    fun theContentHasRoomAndEverythingCanBeReached() =
        check(listOf(SMALL_UPRIGHT, UPRIGHT, SMALL_SIDEWAYS, SIDEWAYS), listOf(1f, 1.3f, LARGEST_TYPE), scanning = false)

    @Test
    fun theContentHasRoomBesideTheSelectBarToo() = check(listOf(SMALL_UPRIGHT, SMALL_SIDEWAYS), listOf(1f, LARGEST_TYPE), scanning = true)

    private fun check(windows: List<DpSize>, fontScales: List<Float>, scanning: Boolean) {
        showCases()
        for (window in windows) for (fontScale in fontScales) {
            for (targets in listOf(TargetScale.LARGE, TargetScale.EXTRA_LARGE)) for (top in Top.entries) {
                val next = Case(window, fontScale, targets, top, scanning)
                compose.runOnIdle { case = next }
                compose.waitForIdle()
                val area = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
                // Upright, the Select bar takes a part of the height, and one button must have room.
                val least = if (scanning && !next.isSideways) target else target * 1.5f
                assertTrue("Only ${dp(area.height)} for the content in $next", dp(area.height) >= least)
                if (next.hasPause) assertTrue("The content lies under the pause button in $next", dp(area.top) >= target + 8.dp)
                // Unmerged, as Android's accessibility services see it: the title and the heading mark belong to one node.
                compose.onAllNodes(hasText(LONG_TITLE) and isHeading(), useUnmergedTree = true).assertCountEquals(1)
                compose.onAllNodes(isHeading(), useUnmergedTree = true).assertCountEquals(1)
                for (button in listOfNotNull(R.string.core_ui_back.takeIf { top == Top.BACK }, R.string.core_ui_scroll_up, R.string.core_ui_scroll_down)) {
                    val node = compose.onNode(button(button)).fetchSemanticsNode()
                    assertTrue("\"${text(button)}\" is cut in $next", node.isWhole())
                    assertTrue("\"${text(button)}\" is ${dp(node.boundsInRoot.height)} high in $next", dp(node.boundsInRoot.height) >= LEAST_BUTTON)
                }
                if (next.hasPause) assertNothingLiesUnderThePauseButton(next)
                if (scanning) assertTheSelectBarStandsFree(next)
                if (fontScale == LARGEST_TYPE) assertTheLastChoiceCanBeReached(next)
                Log.i(TAG, "TP-INST-19 $window, type x $fontScale, $targets, $top, scanning $scanning: ${dp(area.height)} for the content")
            }
        }
    }

    @Test
    fun theContentKeepsWhatItRemembersWhenThePhoneIsTurned() {
        showCases(rebuild = false)
        repeat(2) { compose.onNode(hasText(COUNTER, substring = true) and hasClickAction()).performClick() }
        // The phone is turned, scanning comes and goes, the phone is turned back, and on Home the pause button comes.
        val home = case.copy(top = Top.NOTHING)
        for (next in listOf(case.copy(window = SIDEWAYS), case.copy(window = SIDEWAYS, scanning = true), case.copy(scanning = true), home, home.copy(top = Top.PAUSE_ONLY))) {
            compose.runOnIdle { case = next }
            compose.waitForIdle()
            compose.onNode(hasText("$COUNTER 2") and hasClickAction()).assertExists("The content was built anew for $next")
        }
    }

    /** Neither Back nor the title, however wide the pause button is in a language and type size. */
    private fun assertNothingLiesUnderThePauseButton(case: Case) {
        val pause = compose.onNode(hasText(PAUSE) and hasClickAction()).fetchSemanticsNode()
        val others = compose.onAllNodes(hasClickAction() or isHeading()).fetchSemanticsNodes().filter { it.id != pause.id }.map { it.boundsInRoot }
        val place = pause.boundsInRoot.deflate(ROUNDING.value * pixelsPerDp)
        assertTrue("The pause button $place covers something in $case: $others", others.none { it.overlaps(place) })
    }

    /** At the left of a sideways window, over its whole height, and otherwise at the bottom, over its whole width. */
    private fun assertTheSelectBarStandsFree(case: Case) {
        val bar = compose.onNode(button(R.string.core_ui_scan_select)).fetchSemanticsNode()
        assertTrue("The Select bar is cut in $case", bar.isWhole())
        val place = bar.boundsInRoot
        val shorter = dp(minOf(place.width, place.height))
        assertTrue("The Select bar is only $shorter wide in $case", shorter >= SELECT_BAR * case.targets.factor - ROUNDING)
        val others = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.id != bar.id }.map { it.boundsInRoot }
        assertTrue("The Select bar $place covers a control in $case: $others", others.none { it.overlaps(place) })
        assertEquals("Whether the Select bar stands upright in $case", case.isSideways, place.height > place.width)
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
        ScreensWithSelectBar(shown.scanning, paused = false, Modifier.size(shown.window)) {
            CompositionLocalProvider(LocalPauseButtonShown provides shown.hasPause) {
                EyeAccessScreen(title = LONG_TITLE, onBack = if (shown.top == Top.BACK) ({}) else null) {
                    var count by remember { mutableIntStateOf(0) }
                    DwellButton(onClick = { count++ }, gazeId = "test.counter", modifier = Modifier.fillMaxWidth()) { ButtonLabel("$COUNTER $count") }
                    for (choice in listOf("Second", "Third", "Fourth", LAST_CHOICE)) {
                        DwellButton(onClick = { chosen = choice }, gazeId = "test.$choice", modifier = Modifier.fillMaxWidth()) { ButtonLabel(choice) }
                    }
                }
            }
            if (shown.hasPause) {
                // In the place of the gaze pause button, as the app puts it over its screens, and as wide as it may ever be.
                DwellButton(onClick = {}, gazeId = "test.pause", modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).endHalf().fillMaxWidth()) {
                    ButtonLabel(PAUSE)
                }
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
        const val PAUSE = "Παύση"
        const val COUNTER = "Pressed"
        const val LAST_CHOICE = "Last"
        const val LARGEST_TYPE = 2f
        const val MOST_PRESSES = 20

        /** What the bars of a small phone and of a common one leave, upright and sideways. */
        val SMALL_UPRIGHT = DpSize(320.dp, 500.dp)
        val UPRIGHT = DpSize(360.dp, 592.dp)
        val SMALL_SIDEWAYS = DpSize(520.dp, 296.dp)
        val SIDEWAYS = DpSize(592.dp, 336.dp)

        /** What rounding to pixels can take. */
        val ROUNDING = 1.dp

        /** The height of large targets, the default. */
        val LEAST_BUTTON = 80.dp - ROUNDING

        /** The shorter side of the Select bar at the standard target size (ADR-036). */
        val SELECT_BAR = 96.dp
    }
}
