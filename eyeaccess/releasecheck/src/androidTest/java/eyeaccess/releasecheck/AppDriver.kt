package eyeaccess.releasecheck

import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import org.json.JSONObject
import java.util.concurrent.TimeoutException

/** The application ID of the app under test; scripts/release_check.py reads it from the App Bundle. */
internal val APP_ID: String by lazy {
    InstrumentationRegistry.getArguments().getString("appId") ?: "io.github.xman70.browser"
}

/** Runs a command as `adb shell` would and returns its output. */
internal fun shell(command: String): String {
    val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes().decodeToString() }
}

/**
 * Tells scripts/release_check.py a measurement. It travels in the output of `am instrument`, never
 * in the device log, so the log can still be searched for typed text (TP-PRIV-06).
 */
internal fun report(key: String, value: String) {
    val status = Bundle().apply { putString("eyeaccess.$key", JSONObject.quote(value)) }
    // 2 is "in progress": neither a result nor an error.
    InstrumentationRegistry.getInstrumentation().sendStatus(2, status)
}

/**
 * Drives the installed app from outside, by touch. It sees what Android's accessibility services
 * see and knows nothing of the app's code, so it works on the release build.
 */
internal class AppDriver(var texts: AppTexts) {

    val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /** A control of which less than this shows is cut by the edge of the page. */
    private val smallestTouch = SMALLEST_TOUCH_DP * InstrumentationRegistry.getInstrumentation().context.resources.displayMetrics.density

    /** Removes the app's data and permissions, as after a new installation. */
    fun reset() {
        shell("am force-stop $APP_ID")
        val answer = shell("pm clear $APP_ID").trim()
        check(answer == "Success") { "pm clear answered: $answer" }
        // The app's own language, in case an earlier test failed before it could restore it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) shell("cmd locale set-app-locales $APP_ID --user 0 --locales")
    }

    /** Opens the app as the launcher does and waits until it is in front. Returns what `am` reports. */
    fun start(): String {
        val answer = shell(
            "am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $APP_ID/eyeaccess.app.MainActivity",
        )
        await("the app in front (am start answered: $answer)", START_TIMEOUT_MILLIS) { device.findObject(By.pkg(APP_ID)) }
        return answer
    }

    fun stop() {
        shell("am force-stop $APP_ID")
    }

    /** Waits until [probe] finds something, and returns it. */
    fun <T : Any> await(what: String, timeoutMillis: Long = TIMEOUT_MILLIS, probe: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (true) {
            attempt(probe)?.let { return it }
            if (SystemClock.uptimeMillis() > deadline) {
                throw AssertionError("Not found within $timeoutMillis ms: $what. The screen shows:\n${screen()}")
            }
            SystemClock.sleep(POLL_MILLIS)
        }
    }

    /** [probe]'s result, or null if the screen changed while it was looking. */
    fun <T : Any> attempt(probe: () -> T?): T? = try {
        probe()
    } catch (_: StaleObjectException) {
        null
    }

    fun awaitCondition(what: String, timeoutMillis: Long = TIMEOUT_MILLIS, condition: () -> Boolean) {
        await(what, timeoutMillis) { if (condition()) Unit else null }
    }

    /** Whether [condition] was seen to be true within [timeoutMillis]: for what may pass too quickly to be seen. */
    fun comesTrue(timeoutMillis: Long, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (attempt(condition) != true) {
            if (SystemClock.uptimeMillis() > deadline) return false
            SystemClock.sleep(POLL_MILLIS)
        }
        return true
    }

    /** Waits for the screen with this heading. It stands at the top of every screen, above the content or as its beginning. */
    fun awaitHeading(text: String, timeoutMillis: Long = TIMEOUT_MILLIS) {
        awaitCondition("the heading \"$text\"", timeoutMillis) { showsHeading(text) }
        settle()
    }

    /** The heading of the screen in front: the first one, because every screen begins with its own. */
    fun heading(): String? = attempt { device.findObjects(By.pkg(APP_ID)).firstOrNull { it.accessibilityNodeInfo.isHeading }?.text }

    /** Whether the screen with this heading is in front now. */
    fun showsHeading(text: String): Boolean =
        attempt { all(By.text(text)).firstOrNull { it.accessibilityNodeInfo.isHeading } } != null

    /**
     * Turns the device and waits until the app's window has its new shape. UI Automator itself waits
     * only for the display; for a moment the app's old window still answers, with everything on it.
     */
    fun turn(sideways: Boolean) {
        if (sideways) device.setOrientationLandscape() else device.setOrientationNatural()
        awaitCondition("the app's window on the turned device") {
            val window = device.findObject(By.pkg(APP_ID).depth(0))?.visibleBounds
            window != null && if (sideways) window.width() > window.height() else window.height() > window.width()
        }
    }

    /** The visible node with this text, if there is one. */
    fun shown(text: String): UiObject2? = attempt { all(By.text(text)).firstOrNull() }

    /** Whether the text is on the visible part of the screen now. */
    fun shows(text: String): Boolean = shown(text) != null

    /** Selects the control with this text by touching it, after paging to it if needed. */
    fun click(text: String) {
        touch(find("the control \"$text\"") { all(By.text(text)).firstNotNullOfOrNull { it.reachableControl() } })
    }

    /**
     * Touches the middle of the visible part of [target], and waits until the app has answered and is
     * quiet again. What accessibility services see follows the screen by some tenths of a second on a
     * slow emulator. A test that does not wait for it still sees the key that was there before, and
     * its next touch lands on the key that took its place.
     */
    fun touch(target: UiObject2) {
        val place = target.visibleCenter
        try {
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeAndWaitForEvent(
                { device.click(place.x, place.y) },
                { event -> event.packageName?.toString() == APP_ID },
                ANSWER_TIMEOUT_MILLIS,
            )
        } catch (_: TimeoutException) {
            // Nothing on the screen changed. The caller looks for what it expects and says what is missing.
        }
        device.waitForIdle(IDLE_TIMEOUT_MILLIS)
    }

    /** Whether the switch or option with this text is on. */
    fun isOn(text: String): Boolean {
        val label = find("the switch \"$text\"") { all(By.text(text)).firstOrNull { node -> node.withAncestors().any { it.isCheckable } } }
        return label.withAncestors().first { it.isCheckable }.isChecked
    }

    /** Selects the control with this description, such as a key of the gaze keyboard. */
    fun clickDescription(description: String) {
        touch(find("the control described as \"$description\"") { described(description) })
    }

    /**
     * The visible node with this description that belongs to a control which can be selected now.
     * Compose gives the description of a control to a child of its own when the control has other
     * children, such as its text; that child cannot be selected itself.
     */
    fun described(description: String): UiObject2? = all(By.desc(description)).firstOrNull { it.control()?.isEnabled == true }

    /** As [described], for the first description that starts with [beginning]. */
    fun describedStarting(beginning: String): UiObject2? =
        all(By.descStartsWith(beginning)).firstOrNull { it.control()?.isEnabled == true }

    /** The text or description of the first visible node that has one starting with [beginning]. */
    fun textStarting(beginning: String): String? = attempt {
        all(By.textStartsWith(beginning)).firstOrNull()?.text ?: all(By.descStartsWith(beginning)).firstOrNull()?.contentDescription
    }

    /**
     * Finds something on the screen, and pages through the screen with its own Scroll down and
     * Scroll up targets, as a person who uses them would, when it is not on the visible part.
     */
    fun <T : Any> find(what: String, probe: () -> T?): T {
        val firstLook = SystemClock.uptimeMillis() + FIRST_LOOK_MILLIS
        do {
            look(probe)?.let { return it }
            SystemClock.sleep(POLL_MILLIS)
        } while (SystemClock.uptimeMillis() < firstLook)
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        do {
            for (direction in listOf(DOWN, UP)) {
                for (count in 1..MAX_PAGES) {
                    if (!page(direction)) break
                    look(probe)?.let { return it }
                }
            }
            SystemClock.sleep(POLL_MILLIS)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Not found on any page: $what. The screen shows:\n${screen()}")
    }

    /** Moves the screen's content by one page down; false when it is at its end or does not scroll. */
    fun pageDown(): Boolean = page(DOWN)

    fun toTop() {
        for (count in 1..MAX_PAGES) if (!page(UP)) return
    }

    private fun page(direction: String): Boolean {
        val target = look { all(By.text(texts[direction])).firstOrNull { it.control()?.isEnabled == true } } ?: return false
        attempt { touch(target) }
        return true
    }

    /** As [attempt], but looks again if the screen changed meanwhile, so that no page is passed over unseen. */
    private fun <T : Any> look(probe: () -> T?): T? {
        repeat(MAX_LOOKS) {
            try {
                return probe()
            } catch (_: StaleObjectException) {
                settle()
            }
        }
        return null
    }

    /** Gives the app time to finish what the last touch started. */
    fun settle() {
        device.waitForIdle(IDLE_TIMEOUT_MILLIS)
        SystemClock.sleep(SETTLE_MILLIS)
        device.waitForIdle(IDLE_TIMEOUT_MILLIS)
    }

    /** Every visible node of the app that matches. */
    fun all(selector: BySelector): List<UiObject2> = device.findObjects(selector.pkg(APP_ID))

    /** The control that a text belongs to: the nearest node, itself included, that can be selected. */
    private fun UiObject2.control(): UiObject2? = withAncestors().firstOrNull { it.isClickable }

    /**
     * Its control, if a person could select it now. At the edge of a page often only a strip of a
     * control shows; a person would scroll on instead of aiming at it.
     */
    private fun UiObject2.reachableControl(): UiObject2? =
        control()?.takeIf { it.isEnabled && it.visibleBounds.height() >= smallestTouch }

    private fun UiObject2.withAncestors(): Sequence<UiObject2> = generateSequence(this) { it.parent }

    /** Every text and description on the screen, for the message of a failed test. */
    @Suppress("DEPRECATION") // isChecked: its replacement, getChecked, needs API 36.
    fun screen(): String {
        val root = InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow ?: return "(no window in front)"
        val lines = mutableListOf("(window of ${root.packageName})")
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            val label = listOfNotNull(node.text, node.contentDescription).joinToString(" / ")
            if (node.isVisibleToUser && label.isNotBlank() && lines.size < MAX_SCREEN_LINES) {
                val kind = listOfNotNull(
                    "heading".takeIf { node.isHeading }, "control".takeIf { node.isClickable }, "disabled".takeIf { !node.isEnabled },
                    "on".takeIf { node.isChecked },
                )
                lines += "  ".repeat(minOf(depth, MAX_INDENT)) + label.take(MAX_LABEL) + if (kind.isEmpty()) "" else " $kind"
            }
            for (index in 0 until node.childCount) node.getChild(index)?.let { visit(it, depth + 1) }
        }
        visit(root, 0)
        return lines.joinToString("\n")
    }

    companion object {
        const val TIMEOUT_MILLIS = 20_000L
        const val START_TIMEOUT_MILLIS = 60_000L
        private const val FIRST_LOOK_MILLIS = 3_000L
        private const val POLL_MILLIS = 200L
        private const val SETTLE_MILLIS = 250L
        private const val IDLE_TIMEOUT_MILLIS = 5_000L

        /** How long a touch may take to change anything on a slow emulator. */
        private const val ANSWER_TIMEOUT_MILLIS = 3_000L

        /** The app's own targets are at least 48 dp high. */
        private const val SMALLEST_TOUCH_DP = 40
        private const val MAX_LOOKS = 5

        /** More than the longest screen has, so that a screen that never ends is noticed. */
        const val MAX_PAGES = 40
        private const val DOWN = "core_ui_scroll_down"
        private const val UP = "core_ui_scroll_up"
        private const val MAX_SCREEN_LINES = 80
        private const val MAX_INDENT = 8
        private const val MAX_LABEL = 100
    }
}
