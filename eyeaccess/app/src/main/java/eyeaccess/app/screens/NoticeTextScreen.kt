package eyeaccess.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eyeaccess.app.R
import eyeaccess.app.notices.NoticeContent
import eyeaccess.app.notices.NoticeSection
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.EyeAccessScreen

/**
 * A licence or notice text, one page at a time, or the table of contents of a long notice file.
 * Paging keeps every page short enough to lay out quickly and to read by gaze.
 *
 * @param content null until it has been read.
 */
@Composable
fun NoticeTextScreen(
    title: String,
    content: NoticeContent?,
    onOpenSection: (NoticeSection) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val pages = when (content) {
        null -> 0
        is NoticeContent.Reading -> content.parts.size
        is NoticeContent.Contents -> (content.sections.size + SECTIONS_PER_PAGE - 1) / SECTIONS_PER_PAGE
    }
    // Each page has its own scroll position, so a new page starts at its top.
    key(page) {
        EyeAccessScreen(title = title, modifier = modifier, onBack = onBack) {
            if (pages > 1) {
                Text(
                    text = stringResource(R.string.notices_page, page + 1, pages),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            when (content) {
                null -> Unit
                is NoticeContent.Reading -> Text(
                    text = content.parts.getOrElse(page) { "" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                is NoticeContent.Contents -> for (section in content.sections.drop(page * SECTIONS_PER_PAGE).take(SECTIONS_PER_PAGE)) {
                    DwellButton(
                        onClick = { onOpenSection(section) },
                        gazeId = "notice.section.${section.firstLine}",
                        modifier = Modifier.fillMaxWidth(),
                        style = DwellButtonStyle.Secondary,
                    ) {
                        ButtonLabel(section.name.ifEmpty { stringResource(R.string.notices_beginning) })
                    }
                }
            }
            if (pages > 1) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    DwellButton(
                        onClick = { page-- },
                        gazeId = "notice.previous.$page",
                        modifier = Modifier.weight(1f),
                        enabled = page > 0,
                    ) {
                        ButtonLabel(stringResource(R.string.notices_previous))
                    }
                    DwellButton(
                        onClick = { page++ },
                        gazeId = "notice.next.$page",
                        modifier = Modifier.weight(1f),
                        enabled = page < pages - 1,
                    ) {
                        ButtonLabel(stringResource(R.string.notices_next))
                    }
                }
            }
        }
    }
}

private const val SECTIONS_PER_PAGE = 10
