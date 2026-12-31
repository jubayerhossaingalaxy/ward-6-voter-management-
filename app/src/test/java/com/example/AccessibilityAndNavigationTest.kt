package com.example

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.ui.auth.LoginScreen
import com.example.ui.studio.CandidateProfileScreen
import com.example.ui.studio.DesignStudioScreen
import com.example.ui.theme.WardVoterTheme
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccessibilityAndNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loginScreen_primaryButtonsMeet48dpTouchTargetAndTriggerDemo() {
        var demoClicked = false
        composeRule.setContent {
            WardVoterTheme {
                LoginScreen(
                    onAuthSuccess = {},
                    onShowHelp = {},
                    onShowPrivacy = {},
                    onExploreDemo = { demoClicked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("explore_demo_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(demoClicked)
    }

    @Test
    fun designStudio_backButtonClosesEditorInsteadOfExitingScreen() {
        var dispatcher: OnBackPressedDispatcher? = null
        composeRule.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            WardVoterTheme {
                DesignStudioScreen(
                    templates = emptyList(),
                    onSaveTemplate = {},
                    onDuplicateTemplate = {},
                    onDeleteTemplate = {},
                    onExportPdf = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_template_button")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_title_input").assertIsDisplayed()

        // Dispatch system Back -> must close editor back to template list
        assertNotNull(dispatcher)
        composeRule.runOnIdle { dispatcher?.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_template_button").assertIsDisplayed()
    }

    @Test
    fun candidateProfile_backButtonClosesFormInsteadOfExitingScreen() {
        var dispatcher: OnBackPressedDispatcher? = null
        composeRule.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            WardVoterTheme {
                CandidateProfileScreen(
                    profiles = emptyList(),
                    onSaveProfile = {},
                    onDeleteProfile = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toggle_candidate_form_button")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candidate_name_input").assertIsDisplayed()

        assertNotNull(dispatcher)
        composeRule.runOnIdle { dispatcher?.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toggle_candidate_form_button").assertIsDisplayed()
    }
}
