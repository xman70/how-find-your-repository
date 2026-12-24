package eyeaccess.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eyeaccess.core.model.TargetScale

/** The user's target size. Every gaze target reads it to size itself (ARCHITECTURE.md §12). */
val LocalTargetScale = staticCompositionLocalOf { TargetScale.LARGE }

/** True when the user asked for reduced motion: screens then change without animation. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** Minimum height of a gaze target at [TargetScale.STANDARD]. Larger scales multiply it. */
val BaseTargetHeight: Dp = 64.dp

/** Minimum height of a gaze target at the current [LocalTargetScale]. */
@Composable
fun targetHeight(): Dp = BaseTargetHeight * LocalTargetScale.current.factor

/**
 * EyeAccess theme: high contrast by default, large type that follows the system font
 * scale, and light or dark following the system setting.
 *
 * Every text and background pair in the colour schemes below has a WCAG contrast ratio of
 * at least 4.5:1, and at least 7:1 in the high-contrast schemes. Component outlines reach at
 * least 3:1 against the background. The ratios are recorded in ARCHITECTURE.md §12.
 */
@Composable
fun EyeAccessTheme(
    highContrast: Boolean = true,
    targetScale: TargetScale = TargetScale.LARGE,
    reducedMotion: Boolean = false,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = when {
        darkTheme && highContrast -> HighContrastDarkColors
        darkTheme -> StandardDarkColors
        highContrast -> HighContrastLightColors
        else -> StandardLightColors
    }
    CompositionLocalProvider(
        LocalTargetScale provides targetScale,
        LocalReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = EyeAccessTypography,
            shapes = EyeAccessShapes,
            content = content,
        )
    }
}

private val HighContrastLightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF002E6E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF001A41),
    secondary = Color(0xFF002E6E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6E3FF),
    onSecondaryContainer = Color(0xFF001A41),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFEDEDF2),
    onSurfaceVariant = Color(0xFF111111),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F7FA),
    surfaceContainer = Color(0xFFF2F2F6),
    surfaceContainerHigh = Color(0xFFEDEDF2),
    surfaceContainerHighest = Color(0xFFE6E6EC),
    outline = Color(0xFF000000),
    outlineVariant = Color(0xFF3A3A3A),
    error = Color(0xFF8C0009),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val StandardLightColors: ColorScheme = lightColorScheme(
    // 9.2:1 against surface. The pointer and the scanning highlight are drawn in these two colours over
    // web pages of any colour. From 9:1 on, one of the two has 3:1 or more on every page (W3C, C40).
    primary = Color(0xFF1A4480),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8E2FF),
    onPrimaryContainer = Color(0xFF001A41),
    secondary = Color(0xFF1A4480),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8E2FF),
    onSecondaryContainer = Color(0xFF001A41),
    background = Color(0xFFFAFAFC),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFAFAFC),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFE1E2EC),
    onSurfaceVariant = Color(0xFF44474F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F4F8),
    surfaceContainer = Color(0xFFEEEEF2),
    surfaceContainerHigh = Color(0xFFE8E8EE),
    surfaceContainerHighest = Color(0xFFE1E2EC),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC4C6D0),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val HighContrastDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFFFE066),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF3A3000),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFFFE066),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF3A3000),
    onSecondaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFFF2F2F2),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0D0D0D),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF242424),
    outline = Color(0xFFFFFFFF),
    outlineVariant = Color(0xFFC8C8C8),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF5C0006),
    onErrorContainer = Color(0xFFFFFFFF),
)

private val StandardDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFAAC7FF),
    onPrimary = Color(0xFF0A305F),
    primaryContainer = Color(0xFF284777),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFAAC7FF),
    onSecondary = Color(0xFF0A305F),
    secondaryContainer = Color(0xFF284777),
    onSecondaryContainer = Color(0xFFD6E3FF),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474F),
    onSurfaceVariant = Color(0xFFC4C6D0),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A),
    // 3.7:1 against primaryContainer, so selected rows keep a 3:1 border (WCAG 1.4.11).
    outline = Color(0xFFA0A3AD),
    outlineVariant = Color(0xFF44474F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val BaseTypography = Typography()

/** Larger than the Material defaults; all sizes are in sp, so the system font scale applies. */
private val EyeAccessTypography = Typography(
    headlineLarge = BaseTypography.headlineLarge.copy(fontSize = 34.sp, lineHeight = 42.sp),
    headlineMedium = BaseTypography.headlineMedium.copy(fontSize = 30.sp, lineHeight = 38.sp),
    titleLarge = BaseTypography.titleLarge.copy(fontSize = 26.sp, lineHeight = 34.sp),
    titleMedium = BaseTypography.titleMedium.copy(fontSize = 22.sp, lineHeight = 30.sp),
    bodyLarge = BaseTypography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 30.sp),
    bodyMedium = BaseTypography.bodyMedium.copy(fontSize = 18.sp, lineHeight = 26.sp),
    labelLarge = BaseTypography.labelLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
)

private val EyeAccessShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)
