package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.example.core.datastore.ThemeMode

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldPrimary,
    secondary = EmeraldSecondary,
    onSecondary = Color.White,
    secondaryContainer = EmeraldMintSoft,
    onSecondaryContainer = EmeraldPrimary,
    tertiary = GoldAccent,
    onTertiary = Color.White,
    background = BackgroundLight,
    onBackground = OnLightPrimary,
    surface = SurfaceLight,
    onSurface = OnLightPrimary,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnLightSecondary,
    outline = OutlineLight,
    error = StatusError,
    onError = Color.White,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusErrorTextDark
)

private val DarkColors = darkColorScheme(
    primary = EmeraldAccent,
    onPrimary = BackgroundDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldMintSoft,
    secondary = EmeraldSecondary,
    onSecondary = BackgroundDark,
    secondaryContainer = EmeraldSecondaryContainerDark,
    onSecondaryContainer = EmeraldMintSoft,
    tertiary = GoldAccent,
    onTertiary = BackgroundDark,
    background = BackgroundDark,
    onBackground = OnDarkPrimary,
    surface = SurfaceDark,
    onSurface = OnDarkPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnDarkSecondary,
    outline = OutlineDark,
    error = StatusErrorDark,
    onError = StatusErrorOnDark,
    errorContainer = StatusErrorContainerDark,
    onErrorContainer = StatusErrorOnContainerDark
)

val WardShapes = Shapes(
    extraSmall = RoundedCornerShape(AppRadius.small),
    small = RoundedCornerShape(AppRadius.medium),
    medium = RoundedCornerShape(AppRadius.large),
    large = RoundedCornerShape(AppRadius.card),
    extraLarge = RoundedCornerShape(AppRadius.extraLarge)
)

@Composable
fun WardVoterTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val semanticColors = if (isDark) DarkSemanticColors else LightSemanticColors
    CompositionLocalProvider(LocalWardSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColors else LightColors,
            typography = WardTypography,
            shapes = WardShapes,
            content = content
        )
    }
}
