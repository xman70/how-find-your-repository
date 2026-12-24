package eyeaccess.core.ui.gaze

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.InputKind
import eyeaccess.core.model.ScreenPoint
import eyeaccess.core.model.TrackingState
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.theme.EyeAccessTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * TEST_PLAN TP-A11Y-03: what EyeAccess draws over a web page can be seen on any page. The app's own
 * screens have the theme's colours, but a page can have every colour, and it does not follow the
 * phone's dark mode. In each of the four colour schemes, the pointer, the scanning highlight and
 * the frame of an area are drawn over a white page, a black one and the grey that is the hardest for the
 * scheme. Then the picture is compared with the page's colour, pixel by pixel. An outlined button, like
 * the one that pauses the pointer, must hide the page, or its word and the page's would mix.
 *
 * W3C's technique C40 gives the reason why two colours are enough: "As long as the two indicator colors
 * have a contrast ratio of at least 9:1 with each other, at least one of the two colors is guaranteed to
 * meet 3:1 contrast with any solid background color."
 */
@RunWith(AndroidJUnit4::class)
class OverPagesTest {

    @get:Rule
    val compose = createComposeRule()

    private val samples = MutableStateFlow<GazeSample?>(null)
    private var dark by mutableStateOf(false)
    private var highContrast by mutableStateOf(true)
    private var page by mutableStateOf(Color.White)
    private var line = Color.Unspecified
    private var border = Color.Unspecified
    private var pixelsPerDp = 1f

    @Test
    fun whatLiesOverAPageShowsOnEveryPage() {
        setUp()
        for (darkMode in listOf(false, true)) for (high in listOf(true, false)) {
            compose.runOnIdle {
                dark = darkMode
                highContrast = high
            }
            compose.waitForIdle()
            val scheme = (if (high) "high contrast" else "standard") + if (darkMode) ", dark" else ", light"
            val pair = contrast(line, border)
            assertTrue("$scheme: the pointer's two colours have only $pair:1", pair >= 9f)

            val pages = listOf("white" to Color.White, "black" to Color.Black, "grey" to greyBetween(line, border))
            val pause = pages.map { (name, colour) ->
                compose.runOnIdle { page = colour }
                compose.waitForIdle()
                val picture = compose.onNodeWithTag("page").captureToImage().toPixelMap()
                val pointer = visible(picture, around(POINTER, 19f))
                val item = boundsOf("item")
                val highlight = visible(picture, item.inflate(9f * pixelsPerDp), except = item)
                val area = boundsOf("area")
                val frame = visible(picture, area)
                Log.i(TAG, "TP-A11Y-03 $scheme, $name page: pointer $pointer dp², highlight $highlight dp², area $frame dp²")
                // The pointer's ring alone has 264 dp². C40 asks for bands of 2 CSS pixels; the area's outline is one.
                assertTrue("$scheme, $name page: of the pointer only $pointer dp² can be seen", pointer >= 200)
                assertTrue("$scheme, $name page: of the highlight only $highlight dp² can be seen", highlight >= 2 * circumference(item))
                assertTrue("$scheme, $name page: of the area's frame only $frame dp² can be seen", frame >= 1.5f * circumference(area))
                picture to boundsOf("pause").deflate(6f * pixelsPerDp)
            }
            for ((picture, inside) in pause.drop(1)) {
                assertEquals("$scheme: pixels of the pause button that change with the page", 0, differences(pause[0].first, picture, inside))
            }
        }
    }

    private fun setUp() {
        compose.setContent {
            EyeAccessTheme(highContrast = highContrast, darkTheme = dark) {
                line = MaterialTheme.colorScheme.primary
                border = MaterialTheme.colorScheme.surface
                var origin by remember { mutableStateOf(IntOffset.Zero) }
                Box(
                    Modifier.size(320.dp, 300.dp).onGloballyPositioned { origin = it.positionInWindow().round() }.background(page).testTag("page"),
                ) {
                    pixelsPerDp = LocalDensity.current.density
                    DwellButton({}, "pause", Modifier.align(Alignment.TopEnd).testTag("pause"), style = DwellButtonStyle.Secondary) { ButtonLabel("Pause") }
                    DwellButton({}, "area", Modifier.align(Alignment.BottomStart).size(120.dp, 90.dp).testTag("area"), style = DwellButtonStyle.Frame) {}
                    InteractionHost(samples = samples, dwellTimeMillis = 1_000, scanStepMillis = 1_000) {
                        DwellButton({}, "item", Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("item")) { ButtonLabel("Item") }
                        // The highlight is drawn in the window's coordinates.
                        ScanHighlight(Modifier.offset { -origin })
                    }
                    GazePointer(ScreenPoint(POINTER.x * pixelsPerDp, POINTER.y * pixelsPerDp))
                }
            }
        }
        compose.waitForIdle()
        for (millis in 0L..1_000L step 50L) {
            samples.value = GazeSample(millis * 1_000_000L, ScreenPoint(0f, 0f), 1f, TrackingState.TRACKING, InputKind.EYE_GAZE)
            compose.waitForIdle()
        }
    }

    /** How many square dp of [region] stand out from the page by 3:1 or more, without those in [except]. */
    private fun visible(picture: PixelMap, region: Rect, except: Rect? = null): Int {
        var pixels = 0
        forEachPixel(picture, region) { x, y ->
            val hidden = except != null && except.contains(Offset(x + 0.5f, y + 0.5f))
            if (!hidden && contrast(picture[x, y], page) >= 3f) pixels++
        }
        return (pixels / (pixelsPerDp * pixelsPerDp)).toInt()
    }

    private fun differences(first: PixelMap, second: PixelMap, region: Rect): Int {
        var pixels = 0
        forEachPixel(first, region) { x, y -> if (first[x, y] != second[x, y]) pixels++ }
        return pixels
    }

    private inline fun forEachPixel(picture: PixelMap, region: Rect, visit: (Int, Int) -> Unit) {
        for (y in max(0, region.top.toInt()) until min(picture.height, region.bottom.toInt())) {
            for (x in max(0, region.left.toInt()) until min(picture.width, region.right.toInt())) visit(x, y)
        }
    }

    private fun around(point: Offset, reach: Float) = Rect(point * pixelsPerDp, reach * pixelsPerDp)

    private fun circumference(bounds: Rect): Float = 2 * (bounds.width + bounds.height) / pixelsPerDp

    /** Where the element is in the picture of the page. */
    private fun boundsOf(tag: String): Rect {
        val origin = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot.topLeft
        return compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.translate(-origin)
    }

    /** The contrast ratio of WCAG 2.x. */
    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance() + 0.05f
        val b = second.luminance() + 0.05f
        return max(a, b) / min(a, b)
    }

    /** The grey that has the same contrast with both colours. No page is harder for the pair. */
    private fun greyBetween(first: Color, second: Color): Color {
        val luminance = sqrt((first.luminance() + 0.05f) * (second.luminance() + 0.05f)) - 0.05f
        val value = 1.055f * luminance.pow(1 / 2.4f) - 0.055f
        return Color(value, value, value)
    }

    private companion object {
        const val TAG = "EyeAccessTest"

        /** Where the pointer is, in dp from the page's corner. */
        val POINTER = Offset(80f, 100f)
    }
}
