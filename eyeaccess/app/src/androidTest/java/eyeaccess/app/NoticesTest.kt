package eyeaccess.app

import android.content.Context
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.app.notices.NoticeContent
import eyeaccess.app.notices.NoticeLibrary
import eyeaccess.core.model.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import eyeaccess.core.ui.R as CoreUiR

/** TEST_PLAN TP-REL-04: the third-party licences and notices are in the app and can be read there. */
@RunWith(AndroidJUnit4::class)
class NoticesTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val driver by lazy { ScreenDriver(compose, context) }

    @Test
    fun everyTextOfTheRegisterIsInTheApp() = runBlocking {
        val library = NoticeLibrary(context.assets)
        val register = library.register()
        for (component in register.components) {
            assertTrue("${component.name} has no licence", register.licencesOf(component).isNotEmpty())
        }
        val paths = register.licences.mapNotNull { it.file } + register.components.flatMap { it.notices }
        for (path in paths) {
            when (val content = library.file(path)) {
                is NoticeContent.Reading -> assertTrue("$path is empty", content.parts.isNotEmpty())
                is NoticeContent.Contents -> for (section in content.sections) {
                    val text = library.section(path, section.firstLine, section.lineCount) as NoticeContent.Reading
                    assertTrue("$path: the section ${section.name} is empty", text.parts.isNotEmpty())
                }
            }
        }
        // MediaPipe's notice names the projects inside its native library, such as OpenCV.
        val mediaPipe = library.file("notices/mediapipe.txt") as NoticeContent.Contents
        assertTrue("${mediaPipe.sections.size} sections", mediaPipe.sections.any { it.name == "OpenCV" })
    }

    @Test
    fun aLongTextIsReadPageByPage() {
        runBlocking {
            val container = (context as EyeAccessApplication).container
            container.dataEraser.deleteAllData()
            withTimeout(ScreenDriver.TIMEOUT_MILLIS) { container.settings.first { it == AppSettings.DEFAULT } }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            driver.click(driver.text(R.string.onboarding_continue))
            driver.click(driver.text(R.string.home_about))
            driver.click(driver.text(R.string.notices_title))
            driver.click("Apache License 2.0")
            driver.awaitNode(hasText("Version 2.0, January 2004", substring = true), "The first page of the licence")
            val previous = driver.text(R.string.notices_previous)
            val next = driver.text(R.string.notices_next)
            driver.awaitNode(hasText(previous) and hasClickAction() and isNotEnabled(), "\"$previous\" switched off on the first page")
            driver.click(next)
            driver.awaitNode(hasText(previous) and hasClickAction() and isEnabled(), "\"$previous\" on the second page")
            driver.click(previous)
            driver.awaitNode(hasText("Version 2.0, January 2004", substring = true), "The first page again")
            driver.click(driver.text(CoreUiR.string.core_ui_back))
            driver.assertHeading(R.string.notices_title)
        }
    }
}
