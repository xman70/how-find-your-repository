package eyeaccess.feature.calibration

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Where the camera permission stands, as far as the app can tell. */
enum class CameraPermissionState {
    /** Granted: the camera may be used. */
    GRANTED,

    /** Not granted, and the app may ask: no request yet in this visit, and none refused for good. */
    NOT_ASKED,

    /** Refused, but Android will show its permission window again if asked. */
    DENIED,

    /**
     * Still not granted after a request in this visit, without the rationale flag. Usually refused
     * for good, so that Android no longer shows its window and only the app's settings page can
     * grant it; but the app cannot tell this apart from a window that was closed without an
     * answer, so the screen offers both the settings page and another request.
     */
    BLOCKED,
}

/**
 * Decides the [CameraPermissionState]. Android does not report "refused for good" directly. The
 * rationale flag means an earlier refusal after which the app may ask again; still refused after
 * a request in this visit without that flag usually means the window will not be shown again
 * (Android permissions guide, "Request runtime permissions").
 */
fun cameraPermissionState(granted: Boolean, requestedThisVisit: Boolean, shouldShowRationale: Boolean): CameraPermissionState =
    when {
        granted -> CameraPermissionState.GRANTED
        shouldShowRationale -> CameraPermissionState.DENIED
        requestedThisVisit -> CameraPermissionState.BLOCKED
        else -> CameraPermissionState.NOT_ASKED
    }

/** The camera permission for the current activity, with the actions the screen offers. */
@Stable
class CameraPermissionController internal constructor(initial: CameraPermissionState) {
    var state: CameraPermissionState by mutableStateOf(initial)
        internal set

    internal var requestAction: () -> Unit = {}
    internal var settingsAction: () -> Unit = {}

    /** Shows Android's permission window, which cannot be operated by gaze; the screen says so. */
    fun request() = requestAction()

    /** Opens this app's page in Android's settings, where a blocked permission can be turned on. */
    fun openAppSettings() = settingsAction()
}

/**
 * Remembers the camera permission state. It is read again after each answer and whenever the
 * screen resumes, so a change made in Android's settings shows up on return.
 */
@Composable
fun rememberCameraPermission(): CameraPermissionController {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var requestedThisVisit by rememberSaveable { mutableStateOf(false) }

    fun currentState() = cameraPermissionState(
        granted = isCameraGranted(context),
        requestedThisVisit = requestedThisVisit,
        shouldShowRationale = activity?.let(::shouldShowCameraRationale) ?: false,
    )

    val controller = remember { CameraPermissionController(currentState()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        controller.state = currentState()
    }
    controller.requestAction = {
        requestedThisVisit = true
        launcher.launch(Manifest.permission.CAMERA)
    }
    controller.settingsAction = { openAppSettings(context) }
    LifecycleResumeEffect(Unit) {
        controller.state = currentState()
        onPauseOrDispose { }
    }
    return controller
}

private fun isCameraGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun shouldShowCameraRationale(activity: Activity): Boolean =
    ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (ignored: ActivityNotFoundException) {
        // No settings app: nothing more the app can do; the text still explains the steps.
    }
}
