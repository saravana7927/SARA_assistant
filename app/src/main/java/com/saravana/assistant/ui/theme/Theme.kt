package com.saravana.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class SaraColors(
    val success: Color,
    val warning: Color
)

@Immutable
data class SaraSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val screen: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val buttonHeight: Dp = 48.dp,
    val buttonHeightLarge: Dp = 56.dp
)

internal val LightColorScheme: ColorScheme = lightColorScheme(
    primary = SaraNavy,
    onPrimary = SaraWhite,
    secondary = SaraTeal,
    onSecondary = SaraDeepNavy,
    tertiary = SaraTeal,
    onTertiary = SaraDeepNavy,
    background = SaraIvory,
    onBackground = SaraInk,
    surface = SaraWhite,
    onSurface = SaraInk,
    surfaceVariant = SaraMist,
    onSurfaceVariant = SaraSlate,
    surfaceContainerLowest = SaraWhite,
    surfaceContainerLow = SaraIvory,
    surfaceContainer = SaraIvory,
    surfaceContainerHigh = SaraMist,
    surfaceContainerHighest = SaraMist,
    outline = SaraSlate,
    outlineVariant = SaraMist,
    error = SaraError,
    onError = SaraWhite
)

internal val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = SaraActionBlue,
    onPrimary = SaraIvory,
    secondary = SaraTealBright,
    onSecondary = SaraDeepNavy,
    tertiary = SaraTealBright,
    onTertiary = SaraDeepNavy,
    background = SaraDeepNavy,
    onBackground = SaraIvory,
    surface = SaraNightSurface,
    onSurface = SaraIvory,
    surfaceVariant = SaraNightVariant,
    onSurfaceVariant = SaraLightSlate,
    surfaceContainerLowest = SaraDeepNavy,
    surfaceContainerLow = SaraNightSurface,
    surfaceContainer = SaraNightSurface,
    surfaceContainerHigh = SaraNightVariant,
    surfaceContainerHighest = SaraNightVariant,
    outline = SaraLightSlate,
    outlineVariant = SaraNightVariant,
    error = SaraError,
    onError = SaraWhite
)

val SaraShapes = Shapes(
    small = RoundedCornerShape(12.dp),   // inputs
    medium = RoundedCornerShape(16.dp),  // cards
    large = RoundedCornerShape(24.dp)    // large containers / pills
)

private val LocalSaraColors = staticCompositionLocalOf {
    SaraColors(success = SaraSuccess, warning = SaraWarning)
}

private val LocalSaraSpacing = staticCompositionLocalOf {
    SaraSpacing()
}

private val LocalSaraIsDark = staticCompositionLocalOf {
    false
}

object SaraTheme {
    val colors: SaraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSaraColors.current

    val spacing: SaraSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalSaraSpacing.current

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalSaraIsDark.current
}

@Composable
fun AssistantTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val saraColors = SaraColors(
        success = SaraSuccess,
        warning = SaraWarning
    )
    val saraSpacing = SaraSpacing()

    CompositionLocalProvider(
        LocalSaraColors provides saraColors,
        LocalSaraSpacing provides saraSpacing,
        LocalSaraIsDark provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = SaraShapes,
            content = content
        )
    }
}
