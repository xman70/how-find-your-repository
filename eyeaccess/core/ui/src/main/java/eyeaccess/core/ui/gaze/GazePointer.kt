package eyeaccess.core.ui.gaze

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import eyeaccess.core.model.ScreenPoint

/**
 * Draws where the pointer is, so that the user can see what the app thinks they look at: a ring
 * above all content, which takes no input. Place it in a box that fills the window.
 *
 * Like the scanning highlight it has the theme's primary colour and a border of the surface's
 * colour, because it also moves over web pages, which can have any colour. Until Phase 8 the border
 * was white in every scheme, and in dark mode the light ring could not be seen on a white page.
 */
@Composable
fun GazePointer(point: ScreenPoint, modifier: Modifier = Modifier) {
    val ring = MaterialTheme.colorScheme.primary
    val border = MaterialTheme.colorScheme.surface
    Canvas(modifier = modifier.fillMaxSize()) {
        val radius = 14.dp.toPx()
        val stroke = 3.dp.toPx()
        val centre = Offset(point.x, point.y)
        drawCircle(border, radius = radius + stroke, center = centre, style = Stroke(stroke))
        drawCircle(ring, radius = radius, center = centre, style = Stroke(stroke))
    }
}
