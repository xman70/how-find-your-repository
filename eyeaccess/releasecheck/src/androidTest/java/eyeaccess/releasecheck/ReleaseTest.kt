package eyeaccess.releasecheck

import android.os.SystemClock
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.Description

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

    internal fun back() = app.click(app.texts["core_ui_back"])

    /**
     * Saves a picture of the screen in front and runs the accessibility checks on each of its pages,
     * or on the first [maxPages]. Everything found is reported, with the texts of the elements it is
     * about; errors are kept for [assertAccessible].
     */
    internal fun inspect(name: String, maxPages: Int = AppDriver.MAX_PAGES) {
        val warnings = mutableMapOf<String, MutableSet<String>>()
        val inactive = mutableSetOf<String>()
        var pages = 0
        do {
            pages++
            val picture = Screenshots.capture()
            Screenshots.save("${app.texts.language}-$name" + if (pages == 1) "" else "-$pages", picture)
            for (finding in scan.run(picture)) {
                when {
                    finding.error -> accessibilityErrors += "$name (${app.texts.language}), page $pages: $finding"
                    finding.inactive -> inactive += finding.label
                    else -> warnings.getOrPut("${finding.check}: ${finding.message}") { mutableSetOf() } += finding.label
                }
            }
            val more = app.pageDown()
        } while (more && pages < maxPages)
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
}
