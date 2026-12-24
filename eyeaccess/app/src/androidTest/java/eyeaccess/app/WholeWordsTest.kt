package eyeaccess.app

import android.content.Context
import android.content.res.Configuration
import android.util.Log
import android.view.ContextThemeWrapper
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.model.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * TEST_PLAN TP-INST-13, on the screens of the app, as on a phone that is 360 dp wide:
 * - no word is broken inside, and no button's text is cut. Until Phase 8 long Greek words on the
 *   buttons of the browser and the settings were broken on every phone;
 * - the gaze pause button, which lies over every screen once eye control is calibrated, covers no
 *   control and no heading. Until Phase 8 the Greek one lay over Back on nearly every phone, and in
 *   both languages it lay over cells of the selection test.
 *
 * The app is shown in both of its languages, with every screen that [ScreenTour] knows. In the
 * largest type only the buttons count: a line of running text then holds about eight letters, and
 * Android has to break the longest words. The keyboard's keys and the quick answers have their own
 * test ([LabelsTest]).
 */
@RunWith(AndroidJUnit4::class)
class WholeWordsTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>
    private val container: AppContainer
        get() = (ApplicationProvider.getApplicationContext<Context>() as EyeAccessApplication).container

    private val findings = mutableListOf<String>()
    private var texts = 0

    /** The screens over which the pause button lay. */
    private val underPauseButton = mutableListOf<String>()

    @Before
    fun startFromAFreshInstall() {
        runBlocking {
            container.dataEraser.deleteAllData()
            withTimeout(ScreenDriver.TIMEOUT_MILLIS) { container.settings.first { it == AppSettings.DEFAULT } }
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun closeActivity() {
        if (::scenario.isInitialized) scenario.close()
        // The calibration is a test fixture; no other test may find it.
        runBlocking { container.dataEraser.deleteAllData() }
    }

    @Test
    fun everyScreenInEnglishShowsWholeWordsAndFreeControls() = visitEveryScreen("en")

    @Test
    fun everyScreenInGreekShowsWholeWordsAndFreeControls() = visitEveryScreen("el")

    @Test
    fun everyGreekButtonIsWholeAndFreeInTheLargestType() = visitEveryScreen("el", LARGEST_TYPE)

    private fun visitEveryScreen(language: String, fontScale: Float = 1f) {
        val localized = showTheApp(language, fontScale)
        val buttonsOnly = fontScale > 1f
        val driver = ScreenDriver(compose, localized, byTouch = !buttonsOnly)
        ScreenTour(driver, container, saveCalibration = { saveACalibration(driver) }) { screen ->
            checkWords(screen, buttonsOnly)
            checkPauseButton(screen, localized.getString(R.string.gaze_pause_description), buttonsOnly)
        }.visitEveryScreen()
        val what = "in \"$language\", type x $fontScale"
        Log.i(TAG, "TP-INST-13 screens $what: $texts texts, the pause button over ${underPauseButton.size} screens, ${findings.size} findings")
        assertTrue("Only $texts texts were checked", texts >= MANY_TEXTS)
        assertTrue("The pause button was over these screens only: $underPauseButton", underPauseButton.size >= MANY_SCREENS)
        assertTrue("Findings $what:\n" + findings.joinToString("\n"), findings.isEmpty())
    }

    /** Shows the whole app in [language], as on a phone [WIDTH_DP] wide; returns the context with its texts. */
    private fun showTheApp(language: String, fontScale: Float): Context {
        lateinit var localized: Context
        scenario.onActivity { activity ->
            val texts = ContextThemeWrapper(activity, 0)
            texts.applyOverrideConfiguration(Configuration().apply { setLocale(Locale.forLanguageTag(language)) })
            localized = texts
            val density = activity.resources.displayMetrics.widthPixels / WIDTH_DP
            activity.setContent {
                CompositionLocalProvider(
                    LocalContext provides texts,
                    LocalConfiguration provides texts.resources.configuration,
                    LocalDensity provides Density(density, fontScale),
                ) {
                    EyeAccessApp(container)
                }
            }
        }
        compose.waitForIdle()
        return localized
    }

    private fun saveACalibration(driver: ScreenDriver) {
        driver.awaitCondition("the window to be measured") { container.screenGeometry.value != null }
        runBlocking { container.calibrationRepository.save(fixtureProfile(container.screenGeometry.value!!)) }
        compose.waitForIdle()
    }

    private fun checkWords(screen: String, buttonsOnly: Boolean) {
        val nodes = compose.onAllNodes(HAS_TEXT_LAYOUT, useUnmergedTree = true).fetchSemanticsNodes()
        compose.runOnUiThread {
            for (node in nodes) {
                val inAButton = node.isInAButton()
                if (buttonsOnly && !inAButton) continue
                val layouts = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                for (layout in layouts) {
                    texts++
                    for (word in brokenWords(layout)) findings += "$screen: \"$word\" is broken inside"
                    // In the largest type, names that come from the web may be cut.
                    val cut = layout.lineCount > 0 && layout.isLineEllipsized(layout.lineCount - 1)
                    if (inAButton && !buttonsOnly && cut) findings += "$screen: \"${layout.layoutInput.text.text}\" is cut"
                }
            }
        }
    }

    private fun SemanticsNode.isInAButton(): Boolean =
        generateSequence(this) { it.parent }.any { it.config.contains(SemanticsActions.OnClick) }

    /** The words inside which a line ends. Web addresses and other names with signs inside do not count. */
    private fun brokenWords(layout: TextLayoutResult): List<String> {
        val text = layout.layoutInput.text.text
        return (0 until layout.lineCount - 1).mapNotNull { line ->
            val end = layout.getLineEnd(line)
            val before = text.take(end).takeLastWhile { !it.isWhitespace() }
            val after = text.drop(end).takeWhile { !it.isWhitespace() }
            val word = (before + after).trim { !it.isLetter() }
            word.takeIf { before.isNotEmpty() && after.isNotEmpty() && it.isNotEmpty() && it.all { sign -> sign.isLetter() || sign in APOSTROPHES } }
        }
    }

    /** What lies under the pause button cannot be selected. In the largest type a heading may reach under it. */
    private fun checkPauseButton(screen: String, name: String, controlsOnly: Boolean) {
        val pause = compose.onAllNodes(hasClickAction() and hasContentDescription(name)).fetchSemanticsNodes().singleOrNull() ?: return
        underPauseButton += screen
        val others = compose.onAllNodes(if (controlsOnly) hasClickAction() else hasClickAction() or isHeading()).fetchSemanticsNodes()
        for (other in others) {
            val place = other.boundsInRoot // Without the part that a scrolling list hides.
            if (other.id == pause.id || place.isEmpty || !place.overlaps(pause.boundsInRoot)) continue
            findings += "$screen: the pause button (${pause.boundsInRoot}) covers \"${nameOf(other)}\" ($place)"
        }
    }

    private fun nameOf(node: SemanticsNode): String =
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            ?: node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            ?: "a control without a name"

    private companion object {
        const val TAG = "EyeAccessTest"

        /** The width of a small phone. */
        const val WIDTH_DP = 360f

        /** The largest type size in Android's settings (Android 14 and later). */
        const val LARGEST_TYPE = 2f

        /** Fewer than the tour shows in any of the tests. */
        const val MANY_TEXTS = 60
        const val MANY_SCREENS = 15
        const val APOSTROPHES = "'’"
        val HAS_TEXT_LAYOUT = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
    }
}
