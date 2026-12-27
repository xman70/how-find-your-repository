package eyeaccess.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.model.KeyboardLanguage
import eyeaccess.core.model.SpeechOutput
import eyeaccess.core.model.TextEntryRequest
import eyeaccess.core.model.TextFieldKind
import eyeaccess.core.ui.theme.EyeAccessTheme
import eyeaccess.feature.keyboard.KeyboardScreen
import eyeaccess.feature.keyboard.MINIMUM_PITCH_CM
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import eyeaccess.core.ui.R as UiR
import eyeaccess.feature.keyboard.R as KeyboardR

/**
 * TEST_PLAN TP-INST-12: the gaze keyboard's layout on an emulator. The activity shows the
 * keyboard alone, with texts of several lengths:
 * - the keys stay in place while the text grows and the status line changes: a key that moves
 *   while the user looks at it is missed, or another one is selected;
 * - the end of a text that is longer than its preview stays in view;
 * - on a phone held sideways, the texts stand beside the keys. Above them, as before Phase 8, they
 *   left room for two keys on a page;
 * - on a small phone, in large type, with speech or with large keys there are always keys, *Speak*
 *   and a line of the typed text. Before Phase 8 there could be no key at all;
 * - the compact form, for the input-method spike (ADR-047), is only as high as its keys need and
 *   shows all of them on one page. Where there is less room it uses more pages, and its keys keep
 *   the smallest gaze size (ADR-008).
 */
@RunWith(AndroidJUnit4::class)
class KeyboardLayoutTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val container: AppContainer get() = (context as EyeAccessApplication).container
    private val screens: ScreenDriver by lazy { ScreenDriver(compose, context) }
    private lateinit var scenario: ActivityScenario<MainActivity>
    private var pixelsPerDp = 1f

    @Before
    fun startTheActivity() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun closeActivity() {
        if (::scenario.isInitialized) scenario.close()
    }

    @Test
    fun theKeysStayInPlaceWhileTheTextGrows() {
        // An empty text field starts with a capital, so its status line is the longest.
        show("")
        val places = keyPlaces()
        assertTrue("Only ${places.size} keys are shown", places.size > MANY_KEYS)
        // One letter: the status line is short. Then a text of two lines, and one of many.
        for (length in listOf(1, 45, LONG_TEXT.length)) {
            show(LONG_TEXT.take(length))
            assertEquals("The keys moved for a text of $length characters", places, keyPlaces())
        }
        Log.i(TAG, "TP-INST-12 layout: ${places.size} keys stay in place for 0 to ${LONG_TEXT.length} characters")
    }

    @Test
    fun theEndOfALongTextStaysInView() {
        for ((compactHeight, window) in listOf(null to null, ROOMY to null, null to SIDEWAYS)) {
            val form = "compact: ${compactHeight != null}, sideways: ${window != null}"
            show(LONG_TEXT, compactHeight, window)
            val image = previewImage(LONG_TEXT)
            // Showing the same text again gives the same picture, so a difference means something.
            show("", compactHeight, window)
            show(LONG_TEXT, compactHeight, window)
            assertTrue("The same text looks different ($form)", image.sameAs(previewImage(LONG_TEXT)))
            show(LONG_TEXT + "m", compactHeight, window)
            assertFalse("Another letter at the end of a long text cannot be seen ($form)", image.sameAs(previewImage(LONG_TEXT + "m")))
        }
    }

    @Test
    fun onAPhoneHeldSidewaysTheTextsStandBesideTheKeys() {
        for ((window, fewestKeys) in listOf(SIDEWAYS to MANY_KEYS, SMALL_SIDEWAYS to 8)) {
            show("", window = window)
            val places = keyPlaces()
            val left = places.minOf { it.left }
            val top = compose.onNode(hasTestTag(KEYBOARD)).fetchSemanticsNode().boundsInRoot.top
            val cancel = compose.onNode(cancelButton()).fetchSemanticsNode().boundsInRoot
            val typed = compose.onNode(preview("")).fetchSemanticsNode().boundsInRoot
            Log.i(
                TAG,
                "TP-INST-12 sideways, $window: ${places.size} keys on the first page, at least ${smallestPitch(places)} apart; " +
                    "the typed text has ${dp(typed.width)} x ${dp(typed.height)}",
            )
            assertTrue("Only ${places.size} keys on a page of $window", places.size >= fewestKeys)
            assertTrue("The keys are smaller than the smallest gaze size: ${smallestPitch(places)}", smallestPitch(places) >= SMALLEST_PITCH - ROUNDING)
            assertTrue("The gaze pause button would cover keys on $window", dp(places.minOf { it.top } - top) >= PAUSE_BUTTON_BOTTOM - ROUNDING)
            assertTrue("Cancel is not beside the keys on $window: $cancel", cancel.right <= left && dp(cancel.height) >= TARGET_HEIGHT - ROUNDING)
            assertTrue("The typed text is not beside the keys on $window: $typed", typed.right <= left && dp(typed.height) >= ONE_LINE - ROUNDING)
            for (length in listOf(1, 45, LONG_TEXT.length)) {
                show(LONG_TEXT.take(length), window = window)
                assertEquals("The keys moved for a text of $length characters on $window", places, keyPlaces())
            }
            show(LONG_TEXT.take(1), window = window)
            val state = stateLine()
            assertFalse(
                "The line of state is cut on $window: \"${state.layoutInput.text}\" in ${state.lineCount} lines",
                state.isLineEllipsized(state.lineCount - 1),
            )
        }
    }

    @Test
    fun thereAreAlwaysKeysWhateverTheTextsNeed() {
        for (window in listOf(SMALL_UPRIGHT, UPRIGHT, SMALL_SIDEWAYS, SIDEWAYS)) for (fontScale in listOf(1f, 1.3f, LARGEST_TYPE)) {
            for (pitchCm in listOf(null, LARGE_PITCH_CM)) {
                val places = listOf(null, FixedVoices.EVERY_LANGUAGE, FixedVoices.NO_LANGUAGE).associateWith { speech ->
                    val where = "on $window, type x $fontScale, ${pitchCm ?: "the smallest"} cm per key, speech: $speech"
                    show("", window = window, fontScale = fontScale, pitchCm = pitchCm, speech = speech, language = KeyboardLanguage.GREEK)
                    val keys = keyPlaces()
                    // Large keys: at least one and More. They may be smaller where not even two have room.
                    val smallest = if (pitchCm == null) SMALLEST_PITCH - ROUNDING else LEAST_LARGE_KEY
                    assertTrue("Only ${keys.size} keys $where", keys.size >= if (pitchCm == null) 4 else 2)
                    assertTrue("Keys only ${smallestPitch(keys)} apart $where", smallestPitch(keys) >= smallest)
                    assertTrue("Keys only ${dp(keys.minOf { it.height })} high $where", dp(keys.minOf { it.height }) >= KEY_HEIGHT)
                    val typed = compose.onNode(preview("")).fetchSemanticsNode().boundsInRoot
                    assertTrue("The typed text has only ${dp(typed.height)} $where", dp(typed.height) >= LINE_OF_TEXT - ROUNDING)
                    if (speech == FixedVoices.EVERY_LANGUAGE) assertSpeakIsWhole(where)
                    keys
                }
                assertEquals(
                    "The keys move when a voice is missing on $window, type x $fontScale",
                    places[FixedVoices.EVERY_LANGUAGE], places[FixedVoices.NO_LANGUAGE],
                )
                Log.i(
                    TAG,
                    "TP-INST-12 room for keys, $window, type x $fontScale, ${pitchCm ?: "the smallest"} cm: " +
                        places.entries.joinToString { (speech, keys) -> "${keys.size} keys (speech: $speech)" },
                )
            }
        }
    }

    private fun assertSpeakIsWhole(where: String) {
        val speak = compose.onNode(hasText(screens.text(UiR.string.core_ui_speak)) and hasClickAction()).fetchSemanticsNode()
        assertTrue(
            "Speak is cut $where: ${speak.boundsInRoot} of ${speak.size}",
            dp(speak.boundsInRoot.height) >= TARGET_HEIGHT - ROUNDING && speak.boundsInRoot.height >= speak.size.height - 1,
        )
    }

    @Test
    fun theCompactKeyboardIsAsHighAsItsKeysNeed() {
        show("", ROOMY)
        val keys = keyPlaces()
        val height = keyboardHeight()
        Log.i(TAG, "TP-INST-12 compact: ${keys.size} keys on one page, $height high, keys at least ${smallestPitch(keys)} apart")
        assertFalse("The compact keyboard needs more than one page although there is room", exists(moreKey()))
        assertTrue("The compact keyboard fills $height of the $ROOMY it may take", height < ROOMY - SPARE)
        assertTrue("The keys are smaller than the smallest gaze size: ${smallestPitch(keys)}", smallestPitch(keys) >= SMALLEST_PITCH - ROUNDING)

        // The header with Cancel is left out: the window's own bar has Hide.
        assertFalse("The compact keyboard shows Cancel", exists(cancelButton()))

        // Too little room for all the keys: more pages, and keys of the same smallest size.
        show("", CRAMPED)
        val crampedKeys = keyPlaces()
        assertTrue("The keys that do not fit cannot be reached", exists(moreKey()))
        assertTrue("The compact keyboard is higher than the $CRAMPED it may take: ${keyboardHeight()}", keyboardHeight() <= CRAMPED + ROUNDING)
        assertTrue("The keys became too small: ${smallestPitch(crampedKeys)}", smallestPitch(crampedKeys) >= SMALLEST_PITCH - ROUNDING)
    }

    /**
     * Shows the keyboard alone with [text]; compact and at most [compactHeight] high when that is
     * given. A [window] of another shape is drawn smaller, so that all of it is on the display.
     * With a [fontScale], the type is as large as on a phone with that setting.
     */
    private fun show(
        text: String, compactHeight: Dp? = null, window: DpSize? = null, fontScale: Float? = null, pitchCm: Double? = null,
        speech: SpeechOutput? = null, language: KeyboardLanguage = KeyboardLanguage.ENGLISH,
    ) {
        scenario.onActivity { activity ->
            val display = activity.resources.displayMetrics
            pixelsPerDp = if (window == null) display.density else {
                minOf(display.widthPixels / window.width.value, display.heightPixels * BETWEEN_THE_BARS / window.height.value)
            }
            val phone = activity.createConfigurationContext(
                Configuration().apply { this.fontScale = fontScale ?: activity.resources.configuration.fontScale },
            )
            val density = PhoneDensity(pixelsPerDp, Density(phone))
            val size = when {
                window != null -> Modifier.size(window)
                compactHeight != null -> Modifier.heightIn(max = compactHeight)
                else -> Modifier
            }
            activity.setContent {
                CompositionLocalProvider(LocalDensity provides density) {
                    EyeAccessTheme {
                        // The window's insets are applied here, so the keyboard itself adds none.
                        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                            KeyboardScreen(
                                request = remember(text, language) {
                                    TextEntryRequest(label = LABEL, initialText = text, kind = TextFieldKind.TEXT, language = language)
                                },
                                wordLists = container.wordLists,
                                screen = null,
                                pitchCm = pitchCm,
                                onResult = {},
                                speech = speech,
                                modifier = size.testTag(KEYBOARD),
                                compact = compactHeight != null,
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        screens.awaitNode(preview(text), "The preview of a text of ${text.length} characters")
        screens.awaitNode(isKey(), "The keys")
        compose.waitForIdle()
    }

    /** The line under the typed text: the language and the number of characters. */
    private fun stateLine(): TextLayoutResult {
        val language = hasText(screens.text(KeyboardR.string.keyboard_status_language_english), substring = true)
        val node = compose.onNode(language and SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.runOnUiThread { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) }
        return layouts.single()
    }

    /** Where each key is, in the order of the grid. */
    private fun keyPlaces(): List<Rect> = compose.onAllNodes(isKey()).fetchSemanticsNodes().map { it.boundsInRoot }

    private fun keyboardHeight(): Dp = dp(compose.onNode(hasTestTag(KEYBOARD)).fetchSemanticsNode().size.height.toFloat())

    /** The smallest distance between neighbouring keys, across and down where there is more than one row. */
    private fun smallestPitch(places: List<Rect>): Dp {
        fun gap(edges: List<Float>) = edges.distinct().sorted().zipWithNext { a, b -> b - a }.minOrNull() ?: Float.MAX_VALUE
        return dp(minOf(gap(places.map { it.left }), gap(places.map { it.top })))
    }

    private fun dp(pixels: Float): Dp = (pixels / pixelsPerDp).dp

    private fun previewImage(text: String): Bitmap = compose.onNode(preview(text)).captureToImage().asAndroidBitmap()

    private fun preview(text: String): SemanticsMatcher = hasContentDescription(
        if (text.isEmpty()) screens.text(KeyboardR.string.keyboard_preview_empty) else screens.text(KeyboardR.string.keyboard_preview_description, text),
    )

    private fun cancelButton(): SemanticsMatcher = hasText(screens.text(KeyboardR.string.keyboard_cancel)) and hasClickAction()

    /** A key: the only nodes with a click action and a content description on this screen. */
    private fun isKey(): SemanticsMatcher = hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)

    private fun moreKey(): SemanticsMatcher {
        val prefix = screens.text(KeyboardR.string.keyboard_key_more, 0, 0).substringBefore("0")
        return SemanticsMatcher("the More key") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(prefix) }
        } and hasClickAction()
    }

    private fun exists(matcher: SemanticsMatcher): Boolean = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    /** [density] pixels to a dp and the type sizes of [phone], whose setting enlarges large letters less than small ones. */
    private class PhoneDensity(override val density: Float, private val phone: Density) : Density {
        override val fontScale: Float get() = phone.fontScale
        override fun Dp.toSp(): TextUnit = with(phone) { toSp() }
        override fun TextUnit.toDp(): Dp = with(phone) { toDp() }
    }

    private companion object {
        const val TAG = "EyeAccessTest"
        const val KEYBOARD = "keyboard"
        const val LABEL = "Layout test"

        /** More keys than any other view of the keyboard has: the main view is shown. */
        const val MANY_KEYS = 12

        /** Longer than the preview shows on a phone, and shorter than the 120 characters it is given. */
        val LONG_TEXT = "the quick brown fox jumps over the lazy dog ".repeat(3).take(110)

        /** More room than the compact keyboard needs on a phone, by at least [SPARE]. */
        val ROOMY = 560.dp
        val SPARE = 100.dp

        /** Room for the text, the status line and one row of keys. */
        val CRAMPED = 200.dp

        /** What phones of 640 x 360 dp and 568 x 320 dp, held sideways, leave between their bars. */
        val SIDEWAYS = DpSize(592.dp, 336.dp)
        val SMALL_SIDEWAYS = DpSize(520.dp, 296.dp)

        /** What phones of 320 x 570 dp and 360 x 640 dp leave between their bars. */
        val SMALL_UPRIGHT = DpSize(320.dp, 500.dp)
        val UPRIGHT = DpSize(360.dp, 592.dp)

        /** The part of the display's height that a window may take here, so that no bar covers it. */
        const val BETWEEN_THE_BARS = 0.85f

        /** The largest type size in Android's settings (Android 14 and later). */
        const val LARGEST_TYPE = 2f

        /** Keys for a tracker that is a little less accurate than the pilot's goal. */
        const val LARGE_PITCH_CM = 2.5
        val LEAST_LARGE_KEY = 100.dp
        val KEY_HEIGHT = 60.dp

        /** A line of the typed text without its frame, in the normal type size. */
        val LINE_OF_TEXT = 32.dp

        /** The height of a button with the default targets, and where the pause button ends: 8 dp lower. */
        val TARGET_HEIGHT = 80.dp
        val PAUSE_BUTTON_BOTTOM = 88.dp

        /** A line of the typed text in its frame. */
        val ONE_LINE = 40.dp

        /** The smallest pitch at the nominal 160 dots per inch, where 1 dp is one dot. */
        val SMALLEST_PITCH = (MINIMUM_PITCH_CM * 160.0 / 2.54).toFloat().dp
        val ROUNDING = 1.dp
    }
}
