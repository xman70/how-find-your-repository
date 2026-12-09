package eyeaccess.app

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.model.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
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
 * TP-INST-02 (every actionable element has a label) and the DataStore part of TP-INST-07
 * (delete all data). Launching MainActivity in these tests is also the launch check of
 * Gate G1 on the API 28 and API 36 emulators.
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
            withTimeout(10_000) { container.settings.first { it == AppSettings.DEFAULT } }
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun closeActivity() {
        scenario.close()
    }

    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun assertHeading(@StringRes id: Int) {
        compose.onNode(hasText(text(id)) and isHeading()).assertIsDisplayed()
    }

    private fun click(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun completeOnboarding() {
        assertHeading(R.string.onboarding_title)
        click(text(R.string.onboarding_continue))
        compose.onNode(hasText(text(R.string.home_settings)) and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun onboardingLeadsToHomeAndBothBackRoutesWork() {
        completeOnboarding()

        // On-screen Back target.
        click(text(R.string.home_settings))
        assertHeading(SettingsR.string.settings_title)
        click(text(CoreUiR.string.core_ui_back))
        compose.onNode(hasText(text(R.string.home_settings)) and hasClickAction()).assertIsDisplayed()

        // System back.
        click(text(R.string.home_settings))
        assertHeading(SettingsR.string.settings_title)
        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNode(hasText(text(R.string.home_settings)) and hasClickAction()).assertIsDisplayed()

        // Privacy and About, each closed with a different route.
        click(text(R.string.home_privacy))
        assertHeading(SettingsR.string.privacy_title)
        click(text(CoreUiR.string.core_ui_back))
        click(text(R.string.home_about))
        assertHeading(R.string.about_title)
        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNode(hasText(text(R.string.home_about)) and hasClickAction()).assertIsDisplayed()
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
        assertHeading(SettingsR.string.settings_title)
        click(text(CoreUiR.string.core_ui_back))
        compose.onNode(hasText(text(R.string.home_settings)) and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun settingsAreStoredAndDeleteAllDataRestartsOnboarding() {
        completeOnboarding()
        click(text(R.string.home_settings))

        click(text(SettingsR.string.settings_dwell_longer))
        val oneAndATenth = NumberFormat.getNumberInstance(context.resources.configuration.locales[0]).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }.format(1.1)
        compose.onNodeWithText(text(SettingsR.string.settings_dwell_value, oneAndATenth)).assertIsDisplayed()

        val highContrast = compose.onNode(hasText(text(SettingsR.string.settings_high_contrast)) and isToggleable())
        highContrast.performScrollTo().assertIsOn().performClick()
        compose.waitForIdle()
        highContrast.assertIsOff()

        val stored = runBlocking {
            withTimeout(10_000) {
                container.settingsRepository.settings.first { it.dwellTimeMillis == 1_100 && !it.highContrast }
            }
        }
        assertTrue(stored.onboardingCompleted)

        click(text(SettingsR.string.settings_delete_all))
        click(text(SettingsR.string.settings_delete_confirm_yes))
        assertHeading(R.string.onboarding_title)
        val afterDelete = runBlocking { withTimeout(10_000) { container.settingsRepository.settings.first() } }
        assertEquals(AppSettings.DEFAULT, afterDelete)
    }

    @Test
    fun everyActionableElementHasALabel() {
        assertActionsLabelled("Onboarding")
        completeOnboarding()
        assertActionsLabelled("Home")
        click(text(R.string.home_settings))
        assertActionsLabelled("Settings")
        click(text(SettingsR.string.settings_privacy))
        assertActionsLabelled("Privacy")
        click(text(CoreUiR.string.core_ui_back))
        click(text(CoreUiR.string.core_ui_back))
        click(text(R.string.home_about))
        assertActionsLabelled("About")
    }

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
}
