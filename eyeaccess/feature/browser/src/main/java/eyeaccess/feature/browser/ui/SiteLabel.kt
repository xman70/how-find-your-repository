package eyeaccess.feature.browser.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eyeaccess.core.engine.interaction.LabelFit

/**
 * The website's name on the address button, whole, in the largest type that has room: a line ends
 * after a dot or a hyphen if it can, and inside a name only if it must. Should there be too little
 * room for any type, the beginning is hidden and never the end, which says whose website it is
 * (ADR-030).
 *
 * The label's size does not follow the name, so the toolbar and the page below it keep theirs.
 */
@Composable
internal fun SiteLabel(site: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val style = LocalTextStyle.current.merge(TextStyle(textAlign = TextAlign.Center, letterSpacing = 0.sp))
        val text = remember(site) { site.replace(".", ".$ZERO_WIDTH_SPACE") }
        val layout = remember(text, style, density, measurer, constraints) {
            val width = Constraints(maxWidth = constraints.maxWidth)
            val largest = with(density) { style.fontSize.toDp() }
            val sizes = generateSequence(largest) { it - 1.dp }.takeWhile { it > SMALLEST } + SMALLEST
            fun inSize(size: Dp): TextLayoutResult = measurer.measure(text, style.inSize(size, density), constraints = width)
            val fitting = sizes.map(::inSize).filter { it.size.height <= constraints.maxHeight }.toList()
            val whole = fitting.firstOrNull { it.breaksNoName() }
            // One line is easier to read than two, unless its type is clearly smaller.
            val oneLine = fitting.firstOrNull { it.lineCount == 1 }
                ?.takeIf { whole == null || it.typeSize >= whole.typeSize * ONE_LINE_TYPE }
            oneLine ?: whole ?: fitting.firstOrNull() ?: inSize(SMALLEST)
        }
        val place = if (layout.size.height <= constraints.maxHeight) Alignment.CenterVertically else Alignment.Bottom
        Text(
            text = text,
            modifier = Modifier.wrapContentHeight(place, unbounded = true),
            style = layout.layoutInput.style,
        )
    }
}

private fun TextStyle.inSize(size: Dp, density: Density): TextStyle =
    with(density) { copy(fontSize = size.toSp(), lineHeight = (size * LabelFit.LINE_HEIGHT).toSp()) }

private fun TextLayoutResult.breaksNoName(): Boolean =
    (0 until lineCount - 1).all { layoutInput.text[getLineEnd(it) - 1] in LINE_ENDS }

private val TextLayoutResult.typeSize: Float get() = layoutInput.style.fontSize.value

/** Lets a line end here without showing anything. */
private const val ZERO_WIDTH_SPACE = '\u200B'
private const val LINE_ENDS = "$ZERO_WIDTH_SPACE-"

private val SMALLEST = 10.dp

/** The least that the type on one line may be of the type that several lines allow. */
private const val ONE_LINE_TYPE = 0.8f
