package eyeaccess.releasecheck

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.Parameters
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchyAndroid
import com.google.android.apps.common.testing.accessibility.framework.uielement.ViewHierarchyElement
import com.google.android.apps.common.testing.accessibility.framework.utils.contrast.BitmapImage
import java.util.Locale

/**
 * TEST_PLAN TP-A11Y-01 on the release build (TP-REL-06): the Accessibility Test Framework on the
 * window as Android's accessibility services receive it, with a picture of the screen for the
 * contrast checks. Accessibility Scanner uses the same framework.
 */
internal class AccessibilityScan {

    /** What a page shows of an element. The same element on another page differs only in its height. */
    data class Element(val label: String, val kind: String, val left: Int, val right: Int)

    /**
     * One finding: the check that made it, what it says and which element it is about.
     *
     * @property height how much of the element shows, in pixels.
     * @property atEdge the element touches an edge beyond which the page scrolls, so it may be cut there.
     * @property inactive the element is part of a control that cannot be selected now. Compose marks
     *   the control as disabled, but not the text inside it, so the framework checks that text like
     *   any other. WCAG 2.1 sets no contrast for inactive controls (success criterion 1.4.3).
     */
    data class Finding(
        val error: Boolean, val inactive: Boolean, val check: String, val message: String, val element: Element, val height: Int,
        val atEdge: Boolean,
    ) {
        override fun toString(): String =
            "${if (error) "ERROR" else "warning"} $check: $message [${element.label} ${element.kind}, $height pixels high, " +
                "from ${element.left} to ${element.right}]"
    }

    /** The [findings] on one page, and how much shows of each element that is on it. */
    class Page(val findings: List<Finding>, val heights: Map<Element, Int>)

    private val checks = AccessibilityCheckPreset.getAccessibilityHierarchyChecksForPreset(AccessibilityCheckPreset.LATEST)

    /** Checks the app's window as it is now; [screen] is a picture of it. */
    fun run(screen: Bitmap?): Page {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val root = checkNotNull(instrumentation.uiAutomation.rootInActiveWindow) { "There is no window in front" }
        check(root.packageName == APP_ID) { "The window in front belongs to ${root.packageName}" }
        val hierarchy = AccessibilityHierarchyAndroid.newBuilder(root, instrumentation.context).build()
        val parameters = Parameters()
        if (screen != null) parameters.putScreenCapture(BitmapImage(screen))
        val findings = checks.flatMap { check ->
            check.runCheckOnHierarchy(hierarchy, null, parameters)
                .filter { it.type == AccessibilityCheckResultType.ERROR || it.type == AccessibilityCheckResultType.WARNING }
                .map { result ->
                    val element = result.element
                    Finding(
                        error = result.type == AccessibilityCheckResultType.ERROR,
                        inactive = isInactive(element),
                        check = check.javaClass.simpleName,
                        message = result.getMessage(Locale.ENGLISH).toString(),
                        element = describe(element),
                        height = element?.boundsInScreen?.height ?: 0,
                        atEdge = element?.isAgainstScrollableEdge == true,
                    )
                }
        }
        val heights = mutableMapOf<Element, Int>()
        for (view in hierarchy.activeWindow.allViews) heights.merge(describe(view), view.boundsInScreen.height, ::maxOf)
        return Page(findings, heights)
    }

    private fun describe(view: ViewHierarchyElement?) = Element(
        label = listOfNotNull(view?.text, view?.contentDescription).joinToString(" / ").take(MAX_LABEL),
        kind = view?.className?.toString().orEmpty(),
        left = view?.boundsInScreen?.left ?: 0,
        right = view?.boundsInScreen?.right ?: 0,
    )

    private fun isInactive(element: ViewHierarchyElement?): Boolean =
        generateSequence(element) { it.parentView }.any { it.isEnabled() == false }

    private companion object {
        const val MAX_LABEL = 80
    }
}
