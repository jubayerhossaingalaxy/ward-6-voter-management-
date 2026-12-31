package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.datastore.ThemeMode
import com.example.ui.demo.DemoTab
import com.example.ui.demo.DemoViewModel
import com.example.ui.demo.DemoWorkspace
import com.example.ui.theme.WardVoterTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * MW-03 / MW-04 (JVM half): the responsive shell of [DemoWorkspace], which uses the same
 * `useRail = maxWidth >= 840.dp` pattern as the production shell in `AppRoot.kt` (static audit, MW-01).
 *
 * A window frame whose size changes while composed reproduces the layout effect of a split-screen
 * divider drag or a freeform resize: the constraints handed to `BoxWithConstraints` change without
 * recreating the Activity. The Activity-recreation case (fold / rotate) is covered by
 * [DemoSessionRecreationTest] through the Activity-scoped ViewModel that `MainActivity` relies on.
 *
 * Not verifiable here: real device insets, hover/pointer visuals, animation smoothness, TalkBack focus order
 * across the resize. Those stay physical-device checks in `MULTI_WINDOW_TEST_REPORT.md`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1300dp-h900dp")
class MultiWindowResizeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    /** Resizable window frame: what the app sees when a divider is dragged or a freeform window is resized. */
    @Composable
    private fun ResizableWindow(width: Dp, height: Dp, content: @Composable () -> Unit) {
        Box(modifier = Modifier.width(width).height(height)) { content() }
    }

    private val demoVm = DemoViewModel()

    private fun showDemoWindow(width: MutableState<Dp>, height: Dp = 700.dp) {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                ResizableWindow(width.value, height) {
                    DemoWorkspace(demoViewModel = demoVm, onExitDemoToLogin = {})
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun expandedWindow_showsNavigationRailInsteadOfNavigationBar() {
        showDemoWindow(mutableStateOf(1280.dp))

        composeTestRule.onNodeWithTag("demo_rail_HOME").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertIsDisplayed().assertIsNotSelected()
        composeTestRule.onNodeWithTag("demo_nav_HOME").assertDoesNotExist()

        composeTestRule.onNodeWithTag("demo_rail_SEARCH").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertIsSelected()
        composeTestRule.onNodeWithTag("demo_rail_HOME").assertIsNotSelected()
        composeTestRule.onNodeWithTag("demo_search_input").assertIsDisplayed()
        assertEquals(DemoTab.SEARCH, demoVm.selectedTab.value)
    }

    @Test
    fun compactAndMediumWindows_keepTheNavigationBar_railStartsAt840dp() {
        val width = mutableStateOf(360.dp)
        showDemoWindow(width)

        composeTestRule.onNodeWithTag("demo_nav_HOME").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithTag("demo_rail_HOME").assertDoesNotExist()

        width.value = 839.dp // medium (split-screen / unfolded), one dp under the rail threshold
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").assertIsDisplayed()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertDoesNotExist()

        width.value = 840.dp // threshold is inclusive
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertIsDisplayed()
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").assertDoesNotExist()
    }

    @Test
    fun resizeAcrossTheRailThreshold_keepsTabQueryResultsAndFocus() {
        val width = mutableStateOf(700.dp)
        showDemoWindow(width)

        composeTestRule.onNodeWithTag("demo_nav_SEARCH").performClick()
        composeTestRule.onNodeWithTag("demo_search_input").performTextInput("DEMO-REF-0001")
        composeTestRule.waitUntil(3_000) { demoVm.filteredRecords.value.size == 1 }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_record_card_DEMO-REF-0001").assertIsDisplayed()

        // Unfold / widen: bottom bar is replaced by the rail
        width.value = 1100.dp
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").assertDoesNotExist()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithTag("demo_search_input").assertIsDisplayed().assertIsFocused()
            .assertTextContains("DEMO-REF-0001")
        composeTestRule.onNodeWithTag("demo_record_card_DEMO-REF-0001").assertIsDisplayed()
        assertEquals(DemoTab.SEARCH, demoVm.selectedTab.value)

        // Fold back: rail is replaced by the bottom bar
        width.value = 700.dp
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertDoesNotExist()
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithTag("demo_search_input").assertIsFocused().assertTextContains("DEMO-REF-0001")
        composeTestRule.onNodeWithTag("demo_record_card_DEMO-REF-0001").assertIsDisplayed()
        assertEquals(DemoTab.SEARCH, demoVm.selectedTab.value)
    }

    @Test
    fun freeformResizing_switchesChromeOnEveryStepWithoutLosingTheSearch() {
        val width = mutableStateOf(900.dp)
        showDemoWindow(width)

        composeTestRule.onNodeWithTag("demo_rail_SEARCH").performClick()
        composeTestRule.onNodeWithTag("demo_search_input").performTextInput("DEMO-REF")
        composeTestRule.waitUntil(3_000) { demoVm.filteredRecords.value.isNotEmpty() }
        val matching = demoVm.filteredRecords.value.size

        for (stepDp in listOf(500, 1200, 650, 840, 390, 1000)) {
            width.value = stepDp.dp
            composeTestRule.waitForIdle()
            val rail = stepDp >= 840
            composeTestRule.onNodeWithTag(if (rail) "demo_rail_SEARCH" else "demo_nav_SEARCH")
                .assertIsDisplayed().assertIsSelected()
            composeTestRule.onNodeWithTag(if (rail) "demo_nav_SEARCH" else "demo_rail_SEARCH").assertDoesNotExist()
            composeTestRule.onNodeWithTag("demo_search_input").assertIsDisplayed().assertTextContains("DEMO-REF")
            assertEquals("filtered result count after resizing to ${stepDp}dp", matching, demoVm.filteredRecords.value.size)
            assertEquals(DemoTab.SEARCH, demoVm.selectedTab.value)
        }
    }

    @Test
    fun splitScreenLandscape_shortWindow_keepsBannerAndNavigationUsable() {
        val width = mutableStateOf(780.dp)
        showDemoWindow(width, height = 340.dp)

        composeTestRule.onNodeWithTag("demo_mode_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("demo_nav_SETTINGS").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(DemoTab.SETTINGS, demoVm.selectedTab.value)

        composeTestRule.onNodeWithTag("demo_nav_SEARCH").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_search_input").assertIsDisplayed()
    }
}
