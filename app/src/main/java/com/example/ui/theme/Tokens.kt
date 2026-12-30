package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Centralized 4dp/8dp spacing design tokens.
 */
object AppSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val minTouchTarget = 48.dp
}

/**
 * Centralized corner radius tokens.
 */
object AppRadius {
    val small = 10.dp
    val medium = 14.dp
    val large = 18.dp
    val card = 20.dp
    val extraLarge = 24.dp
}

/**
 * Centralized elevation tokens.
 */
object AppElevation {
    val none = 0.dp
    val low = 1.dp
    val medium = 3.dp
    val high = 6.dp
}

/**
 * Centralized animation duration tokens (milliseconds).
 */
object AppMotion {
    const val fastMs = 150
    const val standardMs = 240
    const val slowMs = 360
}

/**
 * Centralized icon size tokens.
 */
object AppIconSize {
    val small = 14.dp
    val medium = 20.dp
    val large = 24.dp
    val extraLarge = 32.dp
    val heroEmblem = 96.dp
}

/**
 * Theme-aware semantic color tokens so StatusBadge, OfflineBanner, and states
 * maintain accessible WCAG 2.2 contrast in BOTH Light and Dark themes.
 */
@Immutable
data class WardSemanticColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val disabled: Color,
    val heroOnPrimary: Color,
    val heroOnSecondary: Color,
    val heroOnMuted: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color
)

val LightSemanticColors = WardSemanticColors(
    success = StatusSuccess,
    successContainer = StatusSuccessContainer,
    warning = StatusWarning,
    warningContainer = StatusWarningContainer,
    error = StatusError,
    errorContainer = StatusErrorContainer,
    info = StatusInfo,
    infoContainer = StatusInfoContainer,
    disabled = DisabledContentLight,
    heroOnPrimary = Color.White,
    heroOnSecondary = EmeraldMintSoft,
    heroOnMuted = EmeraldMintMuted,
    heroStart = EmeraldPrimary,
    heroMid = EmeraldHeroMid,
    heroEnd = EmeraldHeroEnd
)

val DarkSemanticColors = WardSemanticColors(
    success = StatusSuccessDark,
    successContainer = StatusSuccessContainerDark,
    warning = StatusWarningDark,
    warningContainer = StatusWarningContainerDark,
    error = StatusErrorDark,
    errorContainer = StatusErrorContainerDark,
    info = StatusInfoDark,
    infoContainer = StatusInfoContainerDark,
    disabled = DisabledContentDark,
    heroOnPrimary = Color.White,
    heroOnSecondary = EmeraldMintSoft,
    heroOnMuted = EmeraldMintMuted,
    heroStart = EmeraldPrimary,
    heroMid = EmeraldHeroMid,
    heroEnd = EmeraldHeroEnd
)

val LocalWardSemanticColors = staticCompositionLocalOf { LightSemanticColors }

object WardTheme {
    val semantic: WardSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalWardSemanticColors.current
}
