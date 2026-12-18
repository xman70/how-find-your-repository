package eyeaccess.core.ui.gaze

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * Draws the scanning highlight (ADR-036): a thick frame round the highlighted row or item, in
 * the theme's primary colour inside a white border, so it shows on light and dark content. It is
 * drawn in window coordinates above the content, takes no input and is not announced: it is for
 * the person who scans, and screen reader users do not scan. Place it in a box that fills the
 * window, like the gaze cursor.
 */
@Composable
fun ScanHighlight(modifier: Modifier = Modifier) {
    val host = LocalInteractionHost.current ?: return
    val focus = host.scanFocus ?: return
    val density = LocalDensity.current
    val outer = with(density) { 10.dp.toPx() }
    val inner = with(density) { 6.dp.toPx() }
    val margin = with(density) { 4.dp.toPx() }
    val colour = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier.fillMaxSize()) {
        val bounds = focus.bounds
        val topLeft = Offset(bounds.left - margin, bounds.top - margin)
        val size = Size(bounds.right - bounds.left + 2 * margin, bounds.bottom - bounds.top + 2 * margin)
        drawRect(Color.White, topLeft = topLeft, size = size, style = Stroke(outer))
        drawRect(colour, topLeft = topLeft, size = size, style = Stroke(inner))
    }
}
