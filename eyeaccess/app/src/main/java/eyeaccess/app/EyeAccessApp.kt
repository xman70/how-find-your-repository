package eyeaccess.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eyeaccess.app.navigation.AppNavigation
import eyeaccess.core.ui.gaze.InteractionHost
import eyeaccess.core.ui.theme.EyeAccessTheme

/** Root composable: theme from the user's settings, the interaction host and navigation. */
@Composable
fun EyeAccessApp(container: AppContainer) {
    val settings by container.settings.collectAsStateWithLifecycle()
    val current = settings
    if (current == null) {
        EyeAccessTheme {
            Loading()
        }
        return
    }
    EyeAccessTheme(
        highContrast = current.highContrast,
        targetScale = current.targetScale,
        reducedMotion = current.reducedMotion,
    ) {
        InteractionHost(samples = container.gazeSamples, dwellTimeMillis = current.dwellTimeMillis) {
            AppNavigation(settings = current, container = container)
        }
    }
}

@Composable
private fun Loading() {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.app_loading), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
