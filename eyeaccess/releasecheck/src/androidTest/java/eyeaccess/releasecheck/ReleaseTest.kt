package eyeaccess.releasecheck

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.util.regex.Pattern

/** What the tests of the release build share. */
abstract class ReleaseTest {

    internal val app = AppDriver(AppTexts.load(AppTexts.ENGLISH))
    private val scan = AccessibilityScan()
    private val accessibilityErrors = mutableListOf<String>()

    /** A picture of the screen at the moment a test fails. */
    @get:Rule
    val failurePicture = object : TestWatcher() {
        override fun failed(e: Throwable, description: Description) {
            runCatching { Screenshots.save("failed-${description.methodName}") }
        }
    }

    /** Whether scripts/release_check.py has put a still portrait in front of the camera. */
    internal val portrait = InstrumentationRegistry.getArguments().getString("portrait") == "true"

    internal fun assumeFrontCamera() {
        val cameras = shell("dumpsys media.camera")
        assumeTrue("This device has no front camera", "Facing: Front" in cameras || "FRONT" in cameras)
    }

    /** Starts the app as after a new installation, goes through the welcome screen and waits for Home. */
    internal fun startAtHome() {
        app.reset()
        app.start()
        app.awaitHeading(app.texts["onboarding_title"], AppDriver.START_TIMEOUT_MILLIS)
        app.click(app.texts["onboarding_continue"])
        awaitHome()
    }

    internal fun awaitHome() = app.awaitHeading(app.texts["app_name"])

    internal fun openFromHome(button: String, heading: String) {
        app.click(app.texts[button])
        app.awaitHeading(app.texts[heading])
    }

    /** Opens the gaze keyboard for this field of the practice screen. */
    internal fun openPracticeField(label: String) {
        openFromHome("home_keyboard_practice", "practice_title")
        app.click(app.texts[label])
        app.awaitHeading(app.texts[label])
        TouchTyping(app).awaitKeys()
    }

    internal fun back() = app.click(app.texts["core_ui_back"])

    /** Asks for the camera on a screen that needs it, and says yes to Android's own question. */
    internal fun allowCamera() {
        app.click(app.texts["permission_allow"])
        val allow = app.await("Android's permission question") { app.device.findObject(By.res(ALLOW_BUTTON)) }
        Screenshots.save("en-16-permission")
        app.touch(allow)
    }

    /**
     * Saves a picture of the screen in front and runs the accessibility checks on each of its pages,
     * or on the first [maxPages]. Everything found is reported, with the texts of the elements it is
     * about; errors are kept for [assertAccessible]. An element that the edge of a page cuts is
     * judged on the page that shows more of it: half a line of text has no contrast to measure.
     */
    internal fun inspect(name: String, maxPages: Int = AppDriver.MAX_PAGES) {
        val findings = mutableListOf<Pair<Int, AccessibilityScan.Finding>>()
        val heights = mutableMapOf<AccessibilityScan.Element, Int>()
        var pages = 0
        do {
            pages++
            val picture = Screenshots.captureStill()
            Screenshots.save("${app.texts.language}-$name" + if (pages == 1) "" else "-$pages", picture)
            val page = scan.run(picture)
            page.findings.mapTo(findings) { pages to it }
            for ((element, height) in page.heights) heights.merge(element, height, ::maxOf)
            val more = app.pageDown()
        } while (more && pages < maxPages)

        val warnings = mutableMapOf<String, MutableSet<String>>()
        val inactive = mutableSetOf<String>()
        for ((page, finding) in findings) {
            if (finding.atEdge && finding.height < (heights[finding.element] ?: 0)) continue
            when {
                finding.error -> accessibilityErrors += "$name (${app.texts.language}), page $page: $finding"
                finding.inactive -> inactive += finding.element.label
                else -> warnings.getOrPut("${finding.check}: ${finding.message}") { mutableSetOf() } +=
                    finding.element.label + finding.measured?.let { " [$it]" }.orEmpty()
            }
        }
        val found = warnings.entries.map { (warning, labels) -> "$warning (${labels.joinToString()})" }.toMutableList()
        if (inactive.isNotEmpty()) found += "only while the control is inactive: ${inactive.joinToString()}"
        report("accessibility", "$name (${app.texts.language}), pages: $pages, ${found.joinToString("; ").ifEmpty { "no warnings" }}")
    }

    internal fun assertAccessible() {
        assertTrue(
            "The Accessibility Test Framework found ${accessibilityErrors.size} errors:\n" + accessibilityErrors.joinToString("\n"),
            accessibilityErrors.isEmpty(),
        )
    }

    /** Keeps the app in front, doing nothing, for [seconds]. */
    internal fun rest(seconds: Long) = SystemClock.sleep(seconds * 1_000)

    internal companion object {
        /** The camera and the face model take their time to start on an emulator. */
        const val CAMERA_TIMEOUT_MILLIS = 120_000L

        /** The button's name differs between Android versions. */
        private val ALLOW_BUTTON: Pattern = Pattern.compile(".*:id/permission_allow(_foreground_only)?_button")
    }
}
