package eyeaccess.core.ui.components

import android.content.Context
import android.content.res.Configuration
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.ui.theme.EyeAccessTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.abs

/**
 * TP-INST-13: layouts keep the right height for a line of text, also with the larger type of a
 * phone's settings, which enlarges large letters less than small ones. A plain
 * `Density(density, fontScale)` enlarges all of them alike and would hide a mistake.
 */
@RunWith(AndroidJUnit4::class)
class LineHeightTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aLineIsAsHighAsLayoutsExpect() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expected = mutableMapOf<String, Dp>()
        compose.setContent {
            EyeAccessTheme {
                val type = MaterialTheme.typography
                val styles = mapOf("typed text" to type.headlineSmall, "title" to type.titleLarge, "state" to type.titleMedium, "label" to type.labelLarge)
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (fontScale in listOf(1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f)) {
                        val phone = Density(context.createConfigurationContext(Configuration().apply { this.fontScale = fontScale }))
                        CompositionLocalProvider(LocalDensity provides phone) {
                            for ((name, style) in styles) {
                                val tag = "$name, type x $fontScale"
                                expected[tag] = style.lineHeightIn(phone)
                                Text("Ag\n".repeat(LINES).trim(), Modifier.testTag(tag), style = style)
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val density = context.resources.displayMetrics.density
        val measured = expected.keys.associateWith { (compose.onNodeWithTag(it).fetchSemanticsNode().size.height / density / LINES).dp }
        Log.i(
            "EyeAccessTest",
            "TP-INST-13 line heights, expected and measured: " + expected.entries.filter { "typed" in it.key }
                .joinToString("; ") { "%s: %.1f, %.1f dp".format(Locale.ROOT, it.key, it.value.value, measured.getValue(it.key).value) },
        )
        val wrong = expected.filter { (tag, height) -> abs(measured.getValue(tag).value - height.value) > ROUNDING }
        assertTrue("Lines of another height than expected: ${wrong.map { "${it.key}: ${it.value}, not ${measured[it.key]}" }}", wrong.isEmpty())
    }

    private companion object {
        const val LINES = 3

        /** A line is laid out in whole pixels. */
        const val ROUNDING = 1f
    }
}
