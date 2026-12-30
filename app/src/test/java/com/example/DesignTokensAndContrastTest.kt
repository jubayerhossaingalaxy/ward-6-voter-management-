package com.example

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AppElevation
import com.example.ui.theme.AppIconSize
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.BackgroundDark
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.DarkSemanticColors
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LightSemanticColors
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnDarkSecondary
import com.example.ui.theme.OnLightPrimary
import com.example.ui.theme.OnLightSecondary
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class DesignTokensAndContrastTest {

    private fun linearize(channel: Float): Double {
        return if (channel <= 0.03928f) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
    }

    private fun relativeLuminance(color: Color): Double {
        val r = linearize(color.red)
        val g = linearize(color.green)
        val b = linearize(color.blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun tokens_spacingAndTouchTargetsFollowGrid() {
        assertEquals(4f, AppSpacing.xs.value, 0.001f)
        assertEquals(8f, AppSpacing.sm.value, 0.001f)
        assertEquals(16f, AppSpacing.lg.value, 0.001f)
        assertTrue("Minimum touch target must be >= 48dp", AppSpacing.minTouchTarget.value >= 48f)
        assertTrue(AppRadius.small.value < AppRadius.medium.value)
        assertTrue(AppRadius.medium.value < AppRadius.card.value)
        assertTrue(AppElevation.none.value < AppElevation.high.value)
        assertTrue(AppMotion.fastMs < AppMotion.standardMs && AppMotion.standardMs < AppMotion.slowMs)
        assertTrue(AppIconSize.small.value < AppIconSize.medium.value && AppIconSize.medium.value < AppIconSize.extraLarge.value)
    }

    @Test
    fun contrast_lightThemeMeetsWcagAa() {
        assertTrue(contrastRatio(OnLightPrimary, BackgroundLight) >= 4.5)
        assertTrue(contrastRatio(OnLightPrimary, SurfaceLight) >= 4.5)
        assertTrue(contrastRatio(OnLightSecondary, SurfaceLight) >= 4.5)
        assertTrue(contrastRatio(Color.White, EmeraldPrimary) >= 4.5)

        assertTrue(contrastRatio(LightSemanticColors.success, LightSemanticColors.successContainer) >= 4.5)
        assertTrue(contrastRatio(LightSemanticColors.warning, LightSemanticColors.warningContainer) >= 4.5)
        assertTrue(contrastRatio(LightSemanticColors.error, LightSemanticColors.errorContainer) >= 4.5)
        assertTrue(contrastRatio(LightSemanticColors.info, LightSemanticColors.infoContainer) >= 4.5)
    }

    @Test
    fun contrast_darkThemeMeetsWcagAa() {
        assertTrue(contrastRatio(OnDarkPrimary, BackgroundDark) >= 4.5)
        assertTrue(contrastRatio(OnDarkPrimary, SurfaceDark) >= 4.5)
        assertTrue(contrastRatio(OnDarkSecondary, SurfaceDark) >= 4.5)
        assertTrue(contrastRatio(BackgroundDark, EmeraldAccent) >= 4.5)

        assertTrue(contrastRatio(DarkSemanticColors.success, DarkSemanticColors.successContainer) >= 4.5)
        assertTrue(contrastRatio(DarkSemanticColors.warning, DarkSemanticColors.warningContainer) >= 4.5)
        assertTrue(contrastRatio(DarkSemanticColors.error, DarkSemanticColors.errorContainer) >= 4.5)
        assertTrue(contrastRatio(DarkSemanticColors.info, DarkSemanticColors.infoContainer) >= 4.5)
    }
}
