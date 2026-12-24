package eyeaccess.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import eyeaccess.core.ui.theme.EyeAccessTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** TP-INST-13: the label of a button that is narrower than its text or than a word of it. */
@RunWith(AndroidJUnit4::class)
class ButtonLabelTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aWordStaysWholeInANarrowButton() {
        compose.setContent {
            EyeAccessTheme {
                val type = MaterialTheme.typography
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (fontScale in listOf(1f, 2f)) {
                        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                            for (style in listOf(type.labelLarge, type.bodyMedium, type.bodyLarge, type.titleMedium)) {
                                for ((word, width) in WORDS) Box(Modifier.width(width.dp)) { ButtonLabel(word, style = style) }
                            }
                        }
                    }
                }
            }
        }
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)).fetchSemanticsNodes()
        assertEquals("Labels shown", 2 * 4 * WORDS.size, texts.size)
        val broken = texts.mapNotNull { node ->
            val layout = node.layout()
            val word = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString()
            if (layout.lineCount == 1) null else "\"$word\", ${layout.layoutInput.style.fontSize} in ${layout.size.width} px"
        }
        assertEquals("Words that go on in a second line", emptyList<String>(), broken)
    }

    @Test
    fun theLinesOfALongLabelAreCentredInTheButton() {
        compose.setContent {
            EyeAccessTheme {
                val ownStyle = MaterialTheme.typography.titleMedium
                Column {
                    for (style in DwellButtonStyle.entries) {
                        DwellButton(onClick = {}, gazeId = "test.$style.1", modifier = Modifier.width(260.dp), style = style) {
                            ButtonLabel(LONG_LABEL)
                        }
                        DwellButton(onClick = {}, gazeId = "test.$style.2", modifier = Modifier.width(260.dp), style = style) {
                            ButtonLabel(LONG_LABEL, style = ownStyle)
                        }
                    }
                }
            }
        }
        val labels = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)).fetchSemanticsNodes()
        assertEquals("Labels shown", 2 * DwellButtonStyle.entries.size, labels.size)
        for (label in labels) {
            val text = label.layout()
            assertTrue("The label needs more than one line", text.lineCount > 1)
            for (line in 0 until text.lineCount) {
                assertEquals("Space at both ends of line $line", text.getLineLeft(line), text.size.width - text.getLineRight(line), 1f)
            }
        }
    }

    private fun SemanticsNode.layout(): TextLayoutResult =
        mutableListOf<TextLayoutResult>().also { config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }.single()

    private companion object {
        const val LONG_LABEL = "Βαθμονόμηση ελέγχου με το βλέμμα"

        /** A word and a width in dp in which it needs type smaller than normal, but not under 10 dp. */
        val WORDS = listOf("Τρέχουσα" to 52, "Προηγούμενη" to 72, "Κλείσιμο" to 56, "Previous" to 52, "Calibration" to 64)
    }
}
