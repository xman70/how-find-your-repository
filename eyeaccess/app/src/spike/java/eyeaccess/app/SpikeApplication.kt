package eyeaccess.app

import android.Manifest
import android.app.Activity
import android.app.Application.ActivityLifecycleCallbacks
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import eyeaccess.app.gaze.screenGeometryOf
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.GazeTracker
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.StoredProfiles
import eyeaccess.spike.pointer.SystemPointerHost
import eyeaccess.spike.pointer.SystemPointerHosts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The Phase 7 `spike` build's application (ADR-046): the normal app, plus the host that lets the
 * system pointer use the app's own camera session, calibration and settings. The pointer pauses
 * while any EyeAccess screen is visible, since the app's own gaze control is then in use.
 */
class SpikeApplication : EyeAccessApplication() {

    private val visibleActivities = MutableStateFlow(0)
    private val appVisible = MutableStateFlow(false)

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = changeVisible(+1)
            override fun onActivityStopped(activity: Activity) = changeVisible(-1)
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        val container = container
        SystemPointerHosts.host = object : SystemPointerHost {
            override val gazeTracker: GazeTracker get() = container.gazeTracker
            override val profiles: Flow<StoredProfiles> get() = container.calibrationRepository.profiles
            override val settings: StateFlow<AppSettings?> get() = container.settings
            override val appVisible: StateFlow<Boolean> = this@SpikeApplication.appVisible.asStateFlow()

            override fun screenGeometry(widthPx: Int, heightPx: Int): ScreenGeometry =
                screenGeometryOf(this@SpikeApplication, widthPx, heightPx)

            override fun cameraGranted(): Boolean =
                ContextCompat.checkSelfPermission(this@SpikeApplication, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

            override suspend fun runCamera(lifecycleOwner: LifecycleOwner) = container.faceTracker.runGazeSession(lifecycleOwner)
        }
    }

    private fun changeVisible(delta: Int) {
        val count = (visibleActivities.value + delta).coerceAtLeast(0)
        visibleActivities.value = count
        appVisible.value = count > 0
    }
}
