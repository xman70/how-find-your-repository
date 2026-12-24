package eyeaccess.app.gaze

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eyeaccess.app.R
import eyeaccess.core.model.DisplayRotation
import eyeaccess.core.model.GazeSample
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.engine.interaction.TargetRole
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import kotlinx.coroutines.flow.StateFlow

/**
 * The window's geometry for calibration and the pointer: its size in pixels (gaze points and
 * gaze targets both use window coordinates), the display's physical density and its rotation.
 * Null until the window has been measured.
 *
 * The density comes from [android.util.DisplayMetrics.xdpi] and ydpi. Some devices report
 * these wrongly; values more than a factor of two from the logical density are replaced by the
 * logical density, and the report then shows sizes that may be off (ARCHITECTURE §8).
 */
@Composable
fun rememberScreenGeometry(windowSizePx: IntSize): ScreenGeometry? {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(windowSizePx, configuration.orientation, configuration.densityDpi) {
        if (windowSizePx.width <= 0 || windowSizePx.height <= 0) {
            null
        } else {
            screenGeometryOf(context, windowSizePx.width, windowSizePx.height)
        }
    }
}

/**
 * The geometry of a window of this size on the default display, measured as the app measures
 * its own window; also used by the Phase 7 system pointer spike (ADR-046).
 */
internal fun screenGeometryOf(context: Context, widthPx: Int, heightPx: Int): ScreenGeometry =
    ScreenGeometry(widthPx, heightPx, physicalPpi(context), displayRotation(context))

private fun physicalPpi(context: Context): Double {
    val metrics = context.resources.displayMetrics
    val logical = metrics.densityDpi.toDouble()
    val physical = (metrics.xdpi + metrics.ydpi) / 2.0
    return if (physical.isFinite() && physical in logical / 2.0..logical * 2.0) physical else logical
}

private fun displayRotation(context: Context): DisplayRotation {
    val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    return DisplayRotation.fromSurfaceRotation(display?.rotation ?: Surface.ROTATION_0)
}

/** Whether the camera permission is granted, checked again each time the app comes back. */
@Composable
fun rememberCameraGranted(): Boolean {
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    return remember(lifecycleState) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
}

/**
 * Draws where the gaze pointer is, so the user can see what the app thinks they look at. The
 * ring is drawn above all content and takes no input. Nothing is drawn without a point.
 */
@Composable
fun GazeCursor(samples: StateFlow<GazeSample?>, modifier: Modifier = Modifier) {
    val sample by samples.collectAsStateWithLifecycle()
    val point = sample?.point ?: return
    val radius = with(LocalDensity.current) { 14.dp.toPx() }
    val stroke = with(LocalDensity.current) { 3.dp.toPx() }
    val ring = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier.fillMaxSize()) {
        val centre = Offset(point.x, point.y)
        drawCircle(Color.White, radius = radius + stroke, center = centre, style = Stroke(stroke))
        drawCircle(ring, radius = radius, center = centre, style = Stroke(stroke))
    }
}

/**
 * Pause and resume for gaze control. While paused, the camera keeps running but only the
 * resume button reacts to gaze, so a user who cannot touch the screen can still resume.
 * [onBounds] reports the button's window bounds for that filter. It is a control of gaze
 * interaction itself, so scanning skips it and it responds to dwell in scanning mode too
 * (ADR-036).
 */
@Composable
fun GazePauseButton(
    paused: Boolean,
    headControl: Boolean,
    onToggle: () -> Unit,
    onBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    DwellButton(
        onClick = onToggle,
        gazeId = "gaze-pause",
        modifier = modifier.onGloballyPositioned { onBounds(it.boundsInWindow()) },
        style = if (paused) DwellButtonStyle.Primary else DwellButtonStyle.Secondary,
        gazeRole = TargetRole.SWITCH,
    ) {
        // One word, because the button lies over the top of every screen and web page. Accessibility
        // services read what is paused; head control is never called eye control (ADR-037).
        val description = stringResource(
            when {
                headControl && paused -> R.string.gaze_resume_head_description
                headControl -> R.string.gaze_pause_head_description
                paused -> R.string.gaze_resume_description
                else -> R.string.gaze_pause_description
            },
        )
        ButtonLabel(
            text = stringResource(if (paused) R.string.gaze_resume else R.string.gaze_pause),
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}
