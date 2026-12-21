package eyeaccess.spike.pointer

import eyeaccess.core.engine.interaction.millisToNanos
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.PointerConfig
import eyeaccess.core.model.PointerMode
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.SelectionMode
import eyeaccess.core.model.StoredProfiles

/** What the system pointer can do at the moment (ADR-046). */
sealed interface PointerAvailability {

    /**
     * Nothing is shown and the camera is off: the screen is off, or EyeAccess itself is open
     * and its own gaze control is in use.
     */
    data object Hidden : PointerAvailability

    /** The bar is shown with [reason]; the camera is off and nothing can be selected by gaze. */
    data class Unavailable(val reason: Reason) : PointerAvailability

    /**
     * The pointer runs: the camera is on and [pointer] drives it, with [profile] for the eye
     * pointer. [dwellNanos] is the user's dwell time.
     */
    data class Ready(
        val profile: CalibrationProfile?,
        val pointer: PointerConfig,
        val dwellNanos: Long,
        val screen: ScreenGeometry,
    ) : PointerAvailability

    enum class Reason { STARTING, EYE_CONTROL_OFF, NO_CAMERA_PERMISSION, DWELL_ONLY, NO_CALIBRATION, NO_HEAD_CENTRE }

    companion object {
        /**
         * Decides from the app's own settings and calibration, so the pointer follows every
         * choice the user made in EyeAccess: eye control off, head control, the dwell time.
         *
         * @param screen the whole screen, which the pointer moves over, or null until measured.
         */
        fun of(
            settings: AppSettings?,
            profiles: StoredProfiles,
            screen: ScreenGeometry?,
            appVisible: Boolean,
            interactive: Boolean,
            cameraGranted: Boolean,
        ): PointerAvailability = when {
            !interactive || appVisible -> Hidden
            settings == null || screen == null -> Unavailable(Reason.STARTING)
            !settings.eyeControlEnabled -> Unavailable(Reason.EYE_CONTROL_OFF)
            !cameraGranted -> Unavailable(Reason.NO_CAMERA_PERMISSION)
            // Scanning needs EyeAccess's own screens (ADR-036); this spike selects by dwell only.
            settings.selectionMode != SelectionMode.DWELL -> Unavailable(Reason.DWELL_ONLY)
            else -> ready(settings, profiles, screen)
        }

        private fun ready(settings: AppSettings, profiles: StoredProfiles, screen: ScreenGeometry): PointerAvailability {
            val dwellNanos = millisToNanos(settings.dwellTimeMillis.toLong())
            return when (settings.pointerMode) {
                PointerMode.EYES -> {
                    val profile = profiles.forScreen(screen) ?: return Unavailable(Reason.NO_CALIBRATION)
                    Ready(profile, PointerConfig.Eyes, dwellNanos, screen)
                }
                PointerMode.HEAD -> {
                    val centre = settings.headCentre ?: return Unavailable(Reason.NO_HEAD_CENTRE)
                    Ready(profiles.forScreen(screen), PointerConfig.Head(centre, settings.headRangeDegrees, screen), dwellNanos, screen)
                }
            }
        }
    }
}
