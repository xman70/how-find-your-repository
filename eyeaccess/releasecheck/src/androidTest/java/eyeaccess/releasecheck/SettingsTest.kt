package eyeaccess.releasecheck

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Settings in the release build: they are stored, and Delete all data removes them (TP-REL-03). */
@RunWith(AndroidJUnit4::class)
class SettingsTest : ReleaseTest() {

    @Test
    fun aSettingSurvivesARestartAndDeleteAllDataRemovesIt() {
        startAtHome()
        openFromHome("home_settings", "settings_title")
        val highContrast = app.texts["settings_high_contrast"]
        assertTrue("High contrast is off before the test; its default is on", app.isOn(highContrast))
        app.click(highContrast)
        app.awaitCondition("High contrast to be off") { !app.isOn(highContrast) }

        app.stop()
        app.start()
        // The welcome screen is not shown again, so that choice was stored too.
        awaitHome()
        openFromHome("home_settings", "settings_title")
        assertFalse("The setting was not kept over a restart", app.isOn(highContrast))

        app.click(app.texts["settings_delete_all"])
        app.click(app.texts["settings_delete_confirm_yes"])
        app.awaitHeading(app.texts["onboarding_title"])
        app.click(app.texts["onboarding_continue"])
        awaitHome()
        openFromHome("home_settings", "settings_title")
        assertTrue("Delete all data did not restore the default", app.isOn(highContrast))
    }

    @Test
    fun theScreenStaysOpenWhenTheDeviceIsTurned() {
        startAtHome()
        openFromHome("home_settings", "settings_title")
        try {
            app.device.setOrientationLandscape()
            app.awaitHeading(app.texts["settings_title"])
            app.device.setOrientationNatural()
            app.awaitHeading(app.texts["settings_title"])
        } finally {
            app.device.unfreezeRotation()
        }
        back()
        awaitHome()
    }
}
