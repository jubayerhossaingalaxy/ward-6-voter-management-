package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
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
fun isWardDarkTheme(themeMode: ThemeMode = ThemeMode.SYSTEM): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun WardVoterTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = isWardDarkTheme(themeMode)
    val activeColors = if (isDark) DarkColors else LightColors
    val semanticColors = if (isDark) DarkSemanticColors else LightSemanticColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }
    CompositionLocalProvider(
        LocalWardSemanticColors provides semanticColors,
        LocalContentColor provides activeColors.onBackground
    ) {
        MaterialTheme(
            colorScheme = activeColors,
            typography = WardTypography,
            shapes = WardShapes
        ) {
            Surface(
                color = activeColors.background,
                contentColor = activeColors.onBackground,
                content = content
            )
        }
    }
}
