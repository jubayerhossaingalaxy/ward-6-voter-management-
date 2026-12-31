package com.example

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.core.datastore.ThemeMode
import com.example.ui.auth.LoginScreen
import com.example.ui.theme.BackgroundDark
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.OnDarkPrimary
import com.example.ui.theme.OnLightPrimary
import com.example.ui.theme.WardVoterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.pow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeVisibilityAndContrastTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun linearize(c: Float): Double =
        if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(color: Color): Double =
        0.2126 * linearize(color.red) + 0.7152 * linearize(color.green) + 0.0722 * linearize(color.blue)

    private fun contrast(fg: Color, bg: Color): Double {
        val l1 = luminance(fg)
        val l2 = luminance(bg)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    @Test
    fun darkTheme_rootLocalContentColorIsLightNotBlack() {
        var resolvedContentColor: Color = Color.Unspecified
        var resolvedBgColor: Color = Color.Unspecified
        composeRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.DARK) {
                val contentColor = LocalContentColor.current
                val bgColor = MaterialTheme.colorScheme.background
                SideEffect {
                    resolvedContentColor = contentColor
                    resolvedBgColor = bgColor
                }
                LoginScreen(
                    onAuthSuccess = {},
                    onShowHelp = {},
                    onShowPrivacy = {},
                    onExploreDemo = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(BackgroundDark, resolvedBgColor)
        assertEquals(OnDarkPrimary, resolvedContentColor)
        assertNotEquals("Dark theme must never default text color to Black", Color.Black, resolvedContentColor)
        assertTrue(contrast(resolvedContentColor, resolvedBgColor) >= 12.0)
        composeRule.onNodeWithText("৬ নং ওয়ার্ড ভোটার অনুসন্ধান").assertIsDisplayed()
    }

    @Test
    fun lightTheme_rootLocalContentColorIsHighContrastDarkEmerald() {
        var resolvedContentColor: Color = Color.Unspecified
        var resolvedBgColor: Color = Color.Unspecified
        composeRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                val contentColor = LocalContentColor.current
                val bgColor = MaterialTheme.colorScheme.background
                SideEffect {
                    resolvedContentColor = contentColor
                    resolvedBgColor = bgColor
                }
                LoginScreen(
                    onAuthSuccess = {},
                    onShowHelp = {},
                    onShowPrivacy = {},
                    onExploreDemo = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(BackgroundLight, resolvedBgColor)
        assertEquals(OnLightPrimary, resolvedContentColor)
        assertTrue(contrast(resolvedContentColor, resolvedBgColor) >= 12.0)
        composeRule.onNodeWithText("৬ নং ওয়ার্ড ভোটার অনুসন্ধান").assertIsDisplayed()
    }
}
