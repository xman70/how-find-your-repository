package eyeaccess.app.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import eyeaccess.app.R
import eyeaccess.core.ui.components.ButtonLabel
import eyeaccess.core.ui.components.DwellButton
import eyeaccess.core.ui.components.EyeAccessScreen
import eyeaccess.core.ui.components.NoticeCard

/**
 * First-run introduction: what EyeAccess is for, what works in this version, a note for
 * caregivers and the notice that it is not a medical or emergency device.
 */
@Composable
fun OnboardingScreen(onContinue: () -> Unit, modifier: Modifier = Modifier) {
    EyeAccessScreen(title = stringResource(R.string.onboarding_title), modifier = modifier) {
        Text(
            text = stringResource(R.string.onboarding_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        NoticeCard(
            title = stringResource(R.string.onboarding_status_title),
            body = stringResource(R.string.onboarding_status_body),
        )
        NoticeCard(
            title = stringResource(R.string.onboarding_caregiver_title),
            body = stringResource(R.string.onboarding_caregiver_body),
        )
        NoticeCard(
            title = stringResource(R.string.onboarding_safety_title),
            body = stringResource(R.string.onboarding_safety_body),
        )
        DwellButton(onClick = onContinue, gazeId = "onboarding.continue", modifier = Modifier.fillMaxWidth()) {
            ButtonLabel(stringResource(R.string.onboarding_continue))
        }
    }
}
