package eyeaccess.releasecheck

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.Parameters
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchyAndroid
import com.google.android.apps.common.testing.accessibility.framework.utils.contrast.BitmapImage
import java.util.Locale

/**
 * TEST_PLAN TP-A11Y-01 on the release build (TP-REL-06): the Accessibility Test Framework on the
 * window as Android's accessibility services receive it, with a picture of the screen for the
 * contrast checks. Accessibility Scanner uses the same framework.
 */
internal class AccessibilityScan {

    /** One finding: the check that made it, what it says and which element it is about. */
    data class Finding(val error: Boolean, val check: String, val message: String, val element: String) {
        override fun toString(): String = "${if (error) "ERROR" else "warning"} $check: $message [$element]"
    }

    private val checks = AccessibilityCheckPreset.getAccessibilityHierarchyChecksForPreset(AccessibilityCheckPreset.LATEST)

    /** Checks the app's window as it is now; [screen] is a picture of it. */
    fun run(screen: Bitmap?): List<Finding> {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val root = checkNotNull(instrumentation.uiAutomation.rootInActiveWindow) { "There is no window in front" }
        check(root.packageName == APP_ID) { "The window in front belongs to ${root.packageName}" }
        val hierarchy = AccessibilityHierarchyAndroid.newBuilder(root, instrumentation.context).build()
        val parameters = Parameters()
        if (screen != null) parameters.putScreenCapture(BitmapImage(screen))
        return checks.flatMap { check ->
            check.runCheckOnHierarchy(hierarchy, null, parameters)
                .filter { it.type == AccessibilityCheckResultType.ERROR || it.type == AccessibilityCheckResultType.WARNING }
                .map { result ->
                    val element = result.element
                    val label = listOfNotNull(element?.text, element?.contentDescription).joinToString(" / ").take(MAX_LABEL)
                    Finding(
                        error = result.type == AccessibilityCheckResultType.ERROR,
                        check = check.javaClass.simpleName,
                        message = result.getMessage(Locale.ENGLISH).toString(),
                        element = "$label ${element?.className} ${element?.boundsInScreen}",
                    )
                }
        }
    }

    private companion object {
        const val MAX_LABEL = 80
    }
}
