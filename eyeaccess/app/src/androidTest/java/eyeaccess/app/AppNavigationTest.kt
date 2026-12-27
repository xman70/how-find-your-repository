package eyeaccess.app

import android.content.Context
import android.os.Build
import android.util.Log
import android.view.WindowManager
import android.view.contentcapture.ContentCaptureManager
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import eyeaccess.core.model.AppSettings
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.text.NumberFormat
import eyeaccess.core.ui.R as CoreUiR
import eyeaccess.feature.settings.R as SettingsR

/**
 * TEST_PLAN TP-INST-01 (navigation and both back routes, state after recreation),
 * TP-INST-02 (every actionable element has a label), the DataStore part of TP-INST-07
 * (delete all data), the settings-reset notice (ARCHITECTURE §14) and Content Capture being off
 * (ADR-048). Launching MainActivity
 * in these tests is also the launch check of Gate G1 on the API 28 and API 36 emulators.
 *
 * Two facts shape the helpers below.
 * - A settings change goes through DataStore on a background thread, which waitForIdle
 *   does not track, so the screen can show the new value a moment later. The helpers
 *   therefore wait for the expected node (Compose testing guide, "Wait for conditions").
 * - Every screen scrolls, and a screen keeps its scroll position when the user comes back
 *   to it. A node can therefore exist above or below the visible part, so the helpers
 *   scroll it into view before checking that it is displayed.
 * When a check fails, the message includes the semantics tree of every window, so the CI
 * log shows what was on screen.
 */
@RunWith(AndroidJUnit4::class)
class AppNavigationTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val container: AppContainer get() = (context as EyeAccessApplication).container

    @Before
    fun startFromAFreshInstall() {
        runBlocking {
            container.dataEraser.deleteAllData()
            withTimeout(TIMEOUT_MILLIS) { container.settings.first { it == AppSettings.DEFAULT } }
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun closeActivity() {
        scenario.close()
    }

    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    /** The semantics tree of every window, for failure messages. */
    private fun screen(): String =
        runCatching { compose.onAllNodes(isRoot()).printToString(maxDepth = Int.MAX_VALUE) }
            .getOrElse { "(semantics tree unavailable: $it)" }

    private fun awaitNode(matcher: SemanticsMatcher, what: String) {
        try {
            compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        } catch (failure: Throwable) {
            throw AssertionError("$what did not appear within $TIMEOUT_MILLIS ms. Screen:\n${screen()}", failure)
        }
    }

    /** Waits for the node, scrolls it into view and checks that it is displayed. */
    private fun assertShown(matcher: SemanticsMatcher, what: String) {
        awaitNode(matcher, what)
        try {
            compose.onNode(matcher).scrollToIfScrollable().assertIsDisplayed()
        } catch (failure: Throwable) {
            throw AssertionError("$what is not displayed. Screen:\n${screen()}", failure)
        }
    }

    /** Waits until the stored settings satisfy [predicate]; this checks the write, not the screen. */
    private fun awaitStored(what: String, predicate: (AppSettings) -> Boolean): AppSettings =
        try {
            runBlocking { withTimeout(TIMEOUT_MILLIS) { container.settingsRepository.settings.first(predicate) } }
        } catch (failure: TimeoutCancellationException) {
            throw AssertionError("$what was not stored within $TIMEOUT_MILLIS ms. Screen:\n${screen()}", failure)
        }

    private fun assertHeading(@StringRes id: Int) {
        val title = text(id)
        assertShown(hasText(title) and isHeading(), "Heading \"$title\"")
    }

    private fun click(label: String) {
        val matcher = hasText(label) and hasClickAction()
        awaitNode(matcher, "Control \"$label\"")
        compose.onNode(matcher).scrollToIfScrollable().performClick()
        compose.waitForIdle()
    }

    private fun assertHomeShown() {
        val label = text(R.string.home_settings)
        assertShown(hasText(label) and hasClickAction(), "Home control \"$label\"")
    }

    private fun completeOnboarding() {
        assertHeading(R.string.onboarding_title)
        click(text(R.string.onboarding_continue))
        assertHomeShown()
    }

    @Test
    fun onboardingLeadsToHomeAndBothBackRoutesWork() {
        completeOnboarding()

        // On-screen Back target.
        click(text(R.string.home_settings))
        assertHeading(SettingsR.string.settings_title)
        click(text(CoreUiR.string.core_ui_back))
        assertHomeShown()

        // System back.
        click(text(R.string.home_settings))
        assertHeading(SettingsR.string.settings_title)
        Espresso.pressBack()
        compose.waitForIdle()
        assertHomeShown()

        // Privacy and About, each closed with a different route.
        click(text(R.string.home_privacy))
        assertHeading(SettingsR.string.privacy_title)
        click(text(CoreUiR.string.core_ui_back))
        click(text(R.string.home_about))
        assertHeading(R.string.about_title)
        Espresso.pressBack()
        compose.waitForIdle()
        val about = text(R.string.home_about)
        assertShown(hasText(about) and hasClickAction(), "Home control \"$about\"")
    }

    @Test
    fun backStackSurvivesActivityRecreation() {
        completeOnboarding()
        click(text(R.string.home_settings))
        click(text(SettingsR.string.settings_privacy))
        assertHeading(SettingsR.string.privacy_title)

        scenario.recreate()
        compose.waitForIdle()

        assertHeading(SettingsR.string.privacy_title)
        click(text(CoreUiR.string.core_ui_back))
        // Settings comes back scrolled to where the user left it (at the Privacy button), so
        // assertHeading scrolls up to the heading before checking it.
        assertHeading(SettingsR.string.settings_title)
        click(text(CoreUiR.string.core_ui_back))
        assertHomeShown()
    }

    @Test
    fun settingsAreStoredAndDeleteAllDataRestartsOnboarding() {
        completeOnboarding()
        click(text(R.string.home_settings))

        // Each change is checked twice: first that it was stored, then that the open screen
        // shows it.
        click(text(SettingsR.string.settings_dwell_longer))
        awaitStored("Dwell time 1,100 ms after Longer") { it.dwellTimeMillis == 1_100 }
        val oneAndATenth = NumberFormat.getNumberInstance(context.resources.configuration.locales[0]).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }.format(1.1)
        val dwellValue = text(SettingsR.string.settings_dwell_value, oneAndATenth)
        assertShown(hasText(dwellValue), "Dwell time \"$dwellValue\"")

        val highContrast = text(SettingsR.string.settings_high_contrast)
        val highContrastOn = hasText(highContrast) and isToggleable() and isOn()
        assertShown(highContrastOn, "\"$highContrast\" switched on (the default)")
        compose.onNode(highContrastOn).performClick()
        compose.waitForIdle()
        val stored = awaitStored("High contrast off") { !it.highContrast }
        assertShown(hasText(highContrast) and isToggleable() and isOff(), "\"$highContrast\" switched off")
        assertEquals(1_100, stored.dwellTimeMillis)
        assertTrue(stored.onboardingCompleted)

        click(text(SettingsR.string.settings_delete_all))
        click(text(SettingsR.string.settings_delete_confirm_yes))
        assertHeading(R.string.onboarding_title)
        val afterDelete = runBlocking { withTimeout(TIMEOUT_MILLIS) { container.settingsRepository.settings.first() } }
        assertEquals(AppSettings.DEFAULT, afterDelete)
    }

    @Test
    fun resetNoticeAppearsAndCanBeDismissed() {
        completeOnboarding()
        // The notice shown after a damaged settings file was replaced with defaults
        // (ARCHITECTURE §14). The test sets the flag in the repository while Home is open;
        // the replacement of a damaged file is covered by DataStoreSettingsRepositoryTest.
        runBlocking { withTimeout(TIMEOUT_MILLIS) { container.settingsRepository.update { it.copy(settingsWereReset = true) } } }
        val title = text(R.string.home_settings_reset_title)
        val notice = hasText(title) and isHeading()
        assertShown(notice, "Notice \"$title\"")

        click(text(R.string.home_settings_reset_ok))
        awaitStored("The acknowledged notice") { !it.settingsWereReset }
        try {
            compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(notice).fetchSemanticsNodes().isEmpty() }
        } catch (failure: Throwable) {
            throw AssertionError("Notice \"$title\" is still shown after OK. Screen:\n${screen()}", failure)
        }
        assertHomeShown()
    }

    /**
     * ADR-048: Android's Content Capture is off for the activity. The manager exists only where
     * the device has a Content Capture service that accepts the app; the log says which case this
     * emulator is.
     */
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
    @Test
    fun contentCaptureIsOff() {
        scenario.onActivity { activity ->
            val manager = activity.getSystemService(ContentCaptureManager::class.java)
            Log.i(TAG, "Content Capture manager on API ${Build.VERSION.SDK_INT}: ${if (manager == null) "absent" else "present"}")
            assertFalse("Content Capture is on for the activity", manager?.isContentCaptureEnabled == true)
        }
    }

    /** The phone's own keyboard can never open over the app, where the pointer could not use it (ADR-054). */
    @Test
    fun thePhonesKeyboardStaysClosed() {
        scenario.onActivity { activity ->
            val flag = WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
            assertEquals("The window can have the phone's keyboard", flag, activity.window.attributes.flags and flag)
        }
    }

    @Test
    fun everyActionableElementHasALabel() {
        assertActionsLabelled("Onboarding")
        completeOnboarding()
        assertActionsLabelled("Home")
        click(text(R.string.home_settings))
        assertHeading(SettingsR.string.settings_title)
        assertActionsLabelled("Settings")
        click(text(SettingsR.string.settings_privacy))
        assertHeading(SettingsR.string.privacy_title)
        assertActionsLabelled("Privacy")
        click(text(CoreUiR.string.core_ui_back))
        click(text(CoreUiR.string.core_ui_back))
        click(text(R.string.home_about))
        assertHeading(R.string.about_title)
        assertActionsLabelled("About")
    }

    /** Checks every node with a click action in the whole screen, including the parts scrolled out of view. */
    private fun assertActionsLabelled(screen: String) {
        compose.waitForIdle()
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("$screen shows no actionable element", nodes.isNotEmpty())
        for (node in nodes) {
            val label = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            val description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
            assertTrue("$screen has an actionable element without a label: $node", label.isNotBlank() || description.isNotBlank())
        }
    }

    private companion object {
        const val TAG = "EyeAccessTest"
        const val TIMEOUT_MILLIS = 10_000L
    }
}
