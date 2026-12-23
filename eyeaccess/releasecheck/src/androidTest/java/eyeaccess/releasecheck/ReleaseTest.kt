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
     * Saves a picture of the screen in front and runs the accessibility checks on each of its pages.
     * Everything found is reported; errors are kept for [assertAccessible].
     */
    internal fun inspect(name: String) {
        val warnings = mutableMapOf<String, Int>()
        var page = 1
        do {
            val picture = Screenshots.capture()
            Screenshots.save("${app.texts.language}-$name" + if (page == 1) "" else "-$page", picture)
            for (finding in scan.run(picture)) {
                if (finding.error) {
                    accessibilityErrors += "$name (${app.texts.language}), page $page: $finding"
                } else {
                    warnings.merge("${finding.check}: ${finding.message}", 1, Int::plus)
                }
            }
            page++
        } while (page <= MAX_PAGES && app.pageDown())
        val summary = if (warnings.isEmpty()) "no warnings" else warnings.entries.joinToString("; ") { "${it.value} × ${it.key}" }
        report("accessibility", "$name (${app.texts.language}), pages: ${page - 1}, $summary")
    }

    internal fun assertAccessible() {
        assertTrue(
            "The Accessibility Test Framework found ${accessibilityErrors.size} errors:\n" + accessibilityErrors.joinToString("\n"),
            accessibilityErrors.isEmpty(),
        )
    }

    /** Keeps the app in front, doing nothing, for [seconds]. */
    internal fun rest(seconds: Long) = SystemClock.sleep(seconds * 1_000)

    private companion object {
        const val MAX_PAGES = 12
    }
}
