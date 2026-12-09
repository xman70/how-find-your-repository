package eyeaccess.core.ui.gaze

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/**
 * Draws dwell progress as a line that runs around the inside of the element's outline,
 * like a progress ring that follows the shape of the button. Nothing is drawn at progress 0,
 * so the element looks the same as without gaze input.
 *
 * [progress] is read while drawing, so progress changes only redraw the element; they do
 * not recompose or re-layout it.
 */
fun Modifier.dwellProgressOutline(
    progress: () -> Float,
    color: Color,
    shape: Shape,
    strokeWidth: Dp,
): Modifier = drawWithCache {
    val strokePx = strokeWidth.toPx()
    val inset = strokePx / 2f
    val innerSize = Size(
        width = (size.width - strokePx).coerceAtLeast(0f),
        height = (size.height - strokePx).coerceAtLeast(0f),
    )
    val outlinePath = Path().apply {
        addOutline(shape.createOutline(innerSize, layoutDirection, this@drawWithCache))
        translate(Offset(inset, inset))
    }
    val measure = PathMeasure().apply { setPath(outlinePath, true) }
    val length = measure.length
    val segment = Path()
    val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)

    onDrawWithContent {
        drawContent()
        val fraction = progress().coerceIn(0f, 1f)
        if (fraction > 0f && length > 0f) {
            segment.reset()
            measure.getSegment(0f, length * fraction, segment, true)
            drawPath(segment, color, style = stroke)
        }
    }
}
