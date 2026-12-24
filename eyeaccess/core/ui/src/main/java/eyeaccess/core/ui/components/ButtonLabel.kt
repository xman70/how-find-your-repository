package eyeaccess.core.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import eyeaccess.core.engine.interaction.LabelFit

/**
 * The label of a [DwellButton], [DwellToggle] or [DwellOption]. The control grows with its text, and
 * the text is in [style] and follows the phone's font size. Only where a single word is wider than
 * the control is the type smaller, so that the word stays whole ([LabelFit.wholeWordShare]): in
 * half the width of a phone, "Προηγούμενη" was broken inside. A word that would need type too small
 * to read, such as a long web address, keeps the normal type and goes on in the next line.
 *
 * Controls of a fixed size, such as keys, use [FittedLabel].
 */
@Composable
fun ButtonLabel(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    BoxWithConstraints {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val longestWord = remember(text, style, density, measurer) {
            text.split(' ', '\n').filter { it.isNotEmpty() }
                .maxOfOrNull { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width } ?: 0
        }
        val fitting = LabelFit.wholeWordShare(longestWord.toFloat(), constraints.maxWidth.toFloat())
        val share = with(density) { if (style.fontSize.toPx() * fitting >= SMALLEST_SIZE.toPx()) fitting else 1f }
        Text(
            text = text,
            modifier = modifier,
            fontSize = style.fontSize.shrunk(share, density),
            letterSpacing = style.letterSpacing.shrunk(share, density),
            // Centred in a button, also when the label has a style of its own.
            textAlign = LocalTextStyle.current.textAlign,
            lineHeight = style.lineHeight.shrunk(share, density),
            maxLines = maxLines,
            overflow = overflow,
            style = style,
        )
    }
}

/**
 * This size times [share]. Unspecified, which leaves the style as it is, for the whole size and for
 * a size that is not in sp (a spacing in em follows the type by itself). By way of pixels, because
 * Android 14 and later enlarge small type more than large type.
 */
private fun TextUnit.shrunk(share: Float, density: Density): TextUnit =
    if (share >= 1f || !isSp) TextUnit.Unspecified else with(density) { (toPx() * share).toSp() }
