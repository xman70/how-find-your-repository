package eyeaccess.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eyeaccess.core.model.AppSettings
import eyeaccess.core.model.DwellTimeLimits
import eyeaccess.core.model.TargetScale
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.DwellButtonStyle
import eyeaccess.core.ui.components.DwellOption
import eyeaccess.core.ui.components.DwellToggle
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard

/**
 * Settings: eye control on or off, dwell time, target size, high contrast, reduced motion, the
 * privacy explanation and delete-all-data. Stateless: [settings] comes from the repository and every
 * change goes through [onUpdate].
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenPrivacy: () -> Unit,
    onDeleteAllData: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EyeAccessScreen(
        title = stringResource(R.string.settings_title),
        modifier = modifier,
        onBack = onBack,
    ) {
        EyeControlSection(
            enabled = settings.eyeControlEnabled,
            onChange = { value -> onUpdate { it.copy(eyeControlEnabled = value) } },
        )

        DwellTimeSection(
            dwellTimeMillis = settings.dwellTimeMillis,
            onChange = { millis -> onUpdate { it.copy(dwellTimeMillis = millis) } },
        )

        SectionHeading(stringResource(R.string.settings_scale_title))
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TargetScale.entries.forEach { scale ->
                DwellOption(
                    selected = settings.targetScale == scale,
                    onSelect = { onUpdate { it.copy(targetScale = scale) } },
                    label = stringResource(scale.labelRes()),
                    gazeId = "settings.scale.${scale.name}",
                )
            }
        }

        SectionHeading(stringResource(R.string.settings_display_title))
        DwellToggle(
            checked = settings.highContrast,
            onCheckedChange = { value -> onUpdate { it.copy(highContrast = value) } },
            label = stringResource(R.string.settings_high_contrast),
            gazeId = "settings.highContrast",
        )
        DwellToggle(
            checked = settings.reducedMotion,
            onCheckedChange = { value -> onUpdate { it.copy(reducedMotion = value) } },
            label = stringResource(R.string.settings_reduced_motion),
            gazeId = "settings.reducedMotion",
        )

        SafeBrowsingSection(
            enabled = settings.safeBrowsingEnabled,
            onChange = { value -> onUpdate { it.copy(safeBrowsingEnabled = value) } },
        )

        SectionHeading(stringResource(R.string.settings_data_title))
        DwellButton(
            onClick = onOpenPrivacy,
            gazeId = "settings.privacy",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) {
            Text(stringResource(R.string.settings_privacy))
        }
        DeleteAllDataSection(onDeleteAllData = onDeleteAllData)
    }
}

/**
 * The browser's Safe Browsing switch (ADR-032). It is off until the user turns it on, because
 * with it on Android System WebView checks the pages the user opens with Google Safe Browsing,
 * a Google service, and optional cloud services need the user's informed consent.
 */
@Composable
private fun SafeBrowsingSection(enabled: Boolean, onChange: (Boolean) -> Unit) {
    SectionHeading(stringResource(R.string.settings_browser_title))
    Text(
        text = stringResource(R.string.settings_safe_browsing_explanation),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onBackground,
    )
    DwellToggle(
        checked = enabled,
        onCheckedChange = onChange,
        label = stringResource(R.string.settings_safe_browsing),
        gazeId = "settings.safeBrowsing",
    )
}

@Composable
private fun DwellTimeSection(dwellTimeMillis: Int, onChange: (Int) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    SectionHeading(stringResource(R.string.settings_dwell_title))
    Text(
        text = stringResource(R.string.settings_dwell_value, formatDwellSeconds(dwellTimeMillis, locale)),
        // Announce the new value after Shorter or Longer is pressed.
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DwellButton(
            onClick = { onChange(DwellTimeLimits.shorter(dwellTimeMillis)) },
            gazeId = "settings.dwell.shorter",
            modifier = Modifier.weight(1f),
            enabled = dwellTimeMillis > DwellTimeLimits.MIN_MILLIS,
        ) {
            Text(stringResource(R.string.settings_dwell_shorter))
        }
        DwellButton(
            onClick = { onChange(DwellTimeLimits.longer(dwellTimeMillis)) },
            gazeId = "settings.dwell.longer",
            modifier = Modifier.weight(1f),
            enabled = dwellTimeMillis < DwellTimeLimits.MAX_MILLIS,
        ) {
            Text(stringResource(R.string.settings_dwell_longer))
        }
    }
    Text(
        text = stringResource(
            R.string.settings_dwell_help,
            formatDwellSeconds(DwellTimeLimits.MIN_MILLIS, locale),
            formatDwellSeconds(DwellTimeLimits.MAX_MILLIS, locale),
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

/**
 * Eye control on or off. Off stops the background camera and hides the gaze cursor and pause
 * button, and keeps the calibration. Gaze cannot turn it back on, so turning it off asks first,
 * with the harmless choice first, as for deletion; turning it on needs no question.
 */
@Composable
private fun EyeControlSection(enabled: Boolean, onChange: (Boolean) -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    SectionHeading(stringResource(R.string.settings_eye_control_title))
    if (!confirming) {
        DwellToggle(
            checked = enabled,
            onCheckedChange = { value -> if (value) onChange(true) else confirming = true },
            label = stringResource(R.string.settings_eye_control),
            gazeId = "settings.eyeControl",
        )
        Text(
            text = stringResource(if (enabled) R.string.settings_eye_control_on_help else R.string.settings_eye_control_off_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    } else {
        NoticeCard(
            title = stringResource(R.string.settings_eye_control_off_title),
            body = stringResource(R.string.settings_eye_control_off_body),
        ) {
            DwellButton(
                onClick = { confirming = false },
                gazeId = "settings.eyeControl.keep",
                modifier = Modifier.fillMaxWidth(),
                style = DwellButtonStyle.Secondary,
            ) {
                Text(stringResource(R.string.settings_eye_control_keep))
            }
            DwellButton(
                onClick = {
                    confirming = false
                    onChange(false)
                },
                gazeId = "settings.eyeControl.off",
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_eye_control_turn_off))
            }
        }
    }
}

/**
 * Two-step deletion inside the page (no dialog window). In the confirmation, Cancel comes
 * first, so a gaze that stays where "Delete all data" was lands on the harmless choice.
 */
@Composable
private fun DeleteAllDataSection(onDeleteAllData: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    if (!confirming) {
        DwellButton(
            onClick = { confirming = true },
            gazeId = "settings.delete",
            modifier = Modifier.fillMaxWidth(),
            style = DwellButtonStyle.Secondary,
        ) {
            Text(stringResource(R.string.settings_delete_all))
        }
    } else {
        NoticeCard(
            title = stringResource(R.string.settings_delete_confirm_title),
            body = stringResource(R.string.settings_delete_confirm_body),
        ) {
            DwellButton(
                onClick = { confirming = false },
                gazeId = "settings.delete.cancel",
                modifier = Modifier.fillMaxWidth(),
                style = DwellButtonStyle.Secondary,
            ) {
                Text(stringResource(R.string.settings_delete_cancel))
            }
            DwellButton(
                onClick = {
                    confirming = false
                    onDeleteAllData()
                },
                gazeId = "settings.delete.confirm",
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_delete_confirm_yes))
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

private fun TargetScale.labelRes(): Int = when (this) {
    TargetScale.STANDARD -> R.string.settings_scale_standard
    TargetScale.LARGE -> R.string.settings_scale_large
    TargetScale.EXTRA_LARGE -> R.string.settings_scale_extra_large
}
