package eyeaccess.core.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eyeaccess.core.engine.interaction.LabelFit

/**
 * The label of a control whose size is fixed, such as a key: as large as [maxSize] and
 * [maxHeightShare] of the control's height allow, and smaller where a word would otherwise be
 * broken or cut ([LabelFit]). Only a word that would need type too small to read is shortened, in
 * its middle, because Greek and English words differ at their ends. The size follows the control,
 * not the phone's font size. Controls that grow with their text need only a normal Text.
 */
@Composable
fun FittedLabel(
    text: String,
    maxSize: Dp,
    modifier: Modifier = Modifier,
    maxHeightShare: Float = 1f,
    color: Color = LocalContentColor.current,
    fontWeight: FontWeight = FontWeight.Medium,
) {
    val observer = LocalLabelObserver.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        // No extra space between letters: it would not grow with the type.
        val style = LocalTextStyle.current.merge(
            TextStyle(fontWeight = fontWeight, letterSpacing = 0.sp, textAlign = TextAlign.Center),
        )
        val wordWidths = remember(text, style, density, measurer) {
            with(density) {
                val measured = style.copy(fontSize = MEASURED_SIZE.toSp())
                text.split(' ').filter { it.isNotEmpty() }.map { word ->
                    measurer.measure(word, measured, softWrap = false, maxLines = 1).size.width / MEASURED_SIZE.toPx()
                }
            }
        }
        val largest = minOf(maxSize, maxHeight * maxHeightShare)
        val fitting = with(density) {
            LabelFit.typeSize(wordWidths, maxWidth.toPx(), maxHeight.toPx(), largest.toPx(), MAX_LINES).toDp()
        }
        val shortened = fitting < SMALLEST_SIZE
        val size = with(density) { maxOf(fitting, SMALLEST_SIZE).toSp() }
        Text(
            text = text,
            color = color,
            fontSize = size,
            lineHeight = size * LabelFit.LINE_HEIGHT,
            softWrap = !shortened,
            maxLines = if (shortened) 1 else MAX_LINES,
            overflow = TextOverflow.MiddleEllipsis,
            onTextLayout = { observer(text, it) },
            style = style,
        )
    }
}

/**
 * Told how every [FittedLabel] is laid out. Only tests set it, to find labels that are broken
 * inside a word or cut, which no accessibility service or screen reader can report.
 */
val LocalLabelObserver = staticCompositionLocalOf<(String, TextLayoutResult) -> Unit> { { _, _ -> } }

private const val MAX_LINES = 2

/** The size at which the words are measured; large, so that rounding hardly matters. */
private val MEASURED_SIZE = 100.dp

/** Smaller type could not be read. */
private val SMALLEST_SIZE = 10.dp
