package eyeaccess.releasecheck

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * An update, as testers get one from Google Play (TP-REL-03): between the two tests
 * scripts/release_check.py installs the app over itself, while it waits in the background with its
 * Settings screen open. Both are the same version, so this does not show whether a later version
 * reads what an earlier one stored.
 */
@RunWith(AndroidJUnit4::class)
class UpdateTest : ReleaseTest() {

    @Test
    fun aSettingIsChangedAndTheAppWaitsInTheBackground() {
        startAtHome()
        openFromHome("home_settings", "settings_title")
        val highContrast = app.texts["settings_high_contrast"]
        app.click(highContrast)
        app.awaitCondition("High contrast to be off") { !app.isOn(highContrast) }
        app.device.pressHome()
        app.awaitCondition("the app in the background") { !app.showsHeading(app.texts["settings_title"]) }
    }

    @Test
    fun theAppOpensWithItsSettingsAfterTheUpdate() {
        app.start()
        // Android starts the app anew or, if it kept the state of its screens, brings Settings back.
        val heading = app.await("Home or Settings", AppDriver.START_TIMEOUT_MILLIS) {
            listOf("app_name", "settings_title").firstOrNull { app.showsHeading(app.texts[it]) }
        }
        report("after-an-update", if (heading == "app_name") "the app starts at Home" else "the app shows Settings again")
        app.settle()
        if (heading == "app_name") openFromHome("home_settings", "settings_title")
        assertFalse("The setting was lost in the update", app.isOn(app.texts["settings_high_contrast"]))
    }
}
