package eyeaccess.app

import eyeaccess.core.model.AxisModel
import eyeaccess.core.model.CalibrationProfile
import eyeaccess.core.model.GazeModel
import eyeaccess.core.model.IrisPoint
import eyeaccess.core.model.ModelTerms
import eyeaccess.core.model.ScreenGeometry
import eyeaccess.core.model.ValidationSummary

/**
 * A calibration for [window], so that a test sees the app as it is once someone has calibrated. The
 * numbers are plausible and made up. The emulators of these tests show no face, so they never point
 * anywhere.
 */
internal fun fixtureProfile(window: ScreenGeometry): CalibrationProfile {
    fun axis(intercept: Double) = AxisModel(ModelTerms.LINEAR, 1.0, listOf(0.0, 0.0), listOf(1.0, 1.0), listOf(intercept, 0.0, 0.0), 10.0)
    return CalibrationProfile(
        screen = window,
        model = GazeModel(IrisPoint.RING_MEAN, axis(window.widthPx / 2.0), axis(window.heightPx / 2.0)),
        opennessBaseline = 0.3,
        validation = ValidationSummary(12, 12, 0.5, 0.6, null, null, 0.2, 0.3, null, 0.0, null, List(9) { 0.5 }, 1.8),
        createdAtEpochMillis = System.currentTimeMillis(),
        appVersion = BuildConfig.VERSION_NAME,
    )
}
