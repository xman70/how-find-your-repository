package eyeaccess.feature.browser

import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.engine.browser.NavigationPolicy
import eyeaccess.core.ui.theme.EyeAccessTheme
import eyeaccess.feature.browser.ui.SiteLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * The website's name on the address button (ADR-030, TP-INST-09). A name that is cut can be taken
 * for another website's, so it is shown whole, and of a name that is too long for the button in
 * any type the end stays in view.
 */
@RunWith(AndroidJUnit4::class)
class SiteLabelTest {

    @get:Rule
    val compose = createComposeRule()

    private var site by mutableStateOf("")
    private var place by mutableStateOf(NORMAL)

    @Before
    fun showTheLabel() = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, place.fontScale)) {
            EyeAccessTheme {
                CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.labelLarge) {
                    SiteLabel(site, Modifier.size(DpSize(place.width, HEIGHT)))
                }
            }
        }
    }

    @Test
    fun theNameIsWhole() {
        for (address in ORDINARY) {
            for (where in listOf(NORMAL, GREEK, LARGEST_TYPE)) {
                val (lines, typeSize) = assertWhole(address, where)
                assertTrue("A name is broken: $lines", lines.dropLast(1).all { it.last() in ".-" })
                assertTrue("$lines, ${where.name}: only $typeSize dp", typeSize >= READABLE)
            }
        }
        for (where in listOf(NORMAL, GREEK, LARGEST_TYPE)) assertWhole(LONG_OWNER, where)
    }

    @Test
    fun ofANameThatIsTooLongTheEndStaysInView() {
        val text = show(ENDLESS, LARGEST_TYPE)
        assertTrue("The name fits, so this shows nothing", text.size.height > heightPixels())
        assertEquals("Its last line is not at the lower edge", heightPixels(), text.positionInRoot.y + text.size.height, 1.5f)
    }

    /** The lines of the label, which hold the whole name of the website, and the size of its type in dp. */
    private fun assertWhole(address: String, where: Place): Pair<List<String>, Float> {
        val text = show(address, where)
        val layout = layoutOf(text)
        val lines = (0 until layout.lineCount).map { line ->
            layout.layoutInput.text.substring(layout.getLineStart(line), layout.getLineEnd(line)).replace(ZERO_WIDTH_SPACE, "")
        }
        val typeSize = layout.layoutInput.style.fontSize.value * where.fontScale
        val what = "$lines, ${where.name}, type of ${"%.0f".format(Locale.ROOT, typeSize)} dp"
        logResult("TP-INST-09 the website's name: $what")
        val widest = (0 until layout.lineCount).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
        assertTrue("$what are higher than the button", text.size.height <= heightPixels())
        assertTrue("$what are wider than the button: $widest px", widest <= with(compose.density) { where.width.toPx() } + 0.5f)
        assertEquals("$what do not hold all of it", site, lines.joinToString(""))
        return lines to typeSize
    }

    private fun show(address: String, where: Place): SemanticsNode {
        compose.runOnUiThread {
            site = NavigationPolicy.shownSite(address)
            place = where
        }
        compose.waitForIdle()
        return compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)).fetchSemanticsNode()
    }

    private fun layoutOf(text: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.runOnUiThread { text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) }
        return layouts.single()
    }

    private fun heightPixels(): Float = with(compose.density) { HEIGHT.roundToPx().toFloat() }

    private class Place(val name: String, val width: Dp, val fontScale: Float = 1f)

    private companion object {
        /** The height of the label in a button with the default targets. */
        val HEIGHT = 64.dp

        /** What a phone 360 dp wide leaves for the label between Back and Menu, or a little less. */
        val NORMAL = Place("small phone", 160.dp)
        val GREEK = Place("small phone in Greek", 148.dp)
        val LARGEST_TYPE = Place("small phone in the largest type", 96.dp, fontScale = 2f)

        val ORDINARY = listOf(
            "https://www.gov.uk/help",
            "https://en.wikipedia.org/wiki/Main_Page",
            "https://www.thessaloniki.gr/",
            "https://example.com/",
            "https://accounts.example.com.sign-in.other-site.org/accounts.example.com",
        )
        const val LONG_OWNER = "https://www.not-really-the-website-that-it-says-it-is.co.uk/"
        private const val LONG_NAME = "a-long-name-a-long-name-a-long-name-a-long-name-a-long-name"
        const val ENDLESS = "https://$LONG_NAME.$LONG_NAME.org/"
        const val ZERO_WIDTH_SPACE = "\u200B"
        const val READABLE = 14.5f
    }
}
