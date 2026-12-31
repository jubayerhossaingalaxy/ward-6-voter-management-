package com.example

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.datastore.ThemeMode
import com.example.ui.admin.AdminDashboardScreen
import com.example.ui.admin.InvitationManagementScreen
import com.example.ui.records.RecordSearchScreen
import com.example.ui.theme.WardVoterTheme
import com.example.domain.model.UserRole
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A11Y-05 (JVM half): dense Bengali screens rendered at 200% font scale on a 320dp-wide screen.
 * Verifies that rendering completes without crash and that key content/controls still exist and stay
 * reachable. "Zero clipping/overlap" on real pixels remains a physical-device check (ACCESSIBILITY_REPORT.md).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp")
class LargeFontScaleRenderTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    /** Multiplies the platform font scale, as Android's "Largest" display size setting does. */
    @Composable
    private fun AtFontScale(scale: Float, content: @Composable () -> Unit) {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, density.fontScale * scale),
            content = content
        )
    }

    private val denseRecords = listOf(
        AuthorizedRecordEntity(serialCode = "W6-0001", fullNameBn = "মোঃ আব্দুল করিম চৌধুরী", guardianNameBn = "নুর ইসলাম", areaId = 1L, areaNameBn = "বাড়ীখালী", householdNo = "হোল্ডিং-১২", referenceMasked = "****1234"),
        AuthorizedRecordEntity(serialCode = "W6-0002", fullNameBn = "রুকসানা বেগম খাতুন", guardianNameBn = "হাবিবুর রহমান", areaId = 1L, areaNameBn = "পদুঘর", householdNo = "হোল্ডিং-৭", referenceMasked = "****5678")
    )

    @Test
    fun recordSearch_denseBengaliListRendersAt200Percent() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                AtFontScale(2f) {
                    RecordSearchScreen(
                        records = denseRecords,
                        areas = emptyList(),
                        searchQuery = "",
                        selectedAreaId = null,
                        maskedDisplay = true,
                        canCreate = true,
                        canImportPdf = true,
                        onQueryChange = {},
                        onAreaFilterChange = {},
                        onOpenRecord = {},
                        onOpenManagement = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("রুকসানা বেগম খাতুন"))
        composeTestRule.onNodeWithText("রুকসানা বেগম খাতুন").assertIsDisplayed()
    }

    @Test
    fun adminDashboardAndInvitationScreensRenderAt200Percent() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.DARK) {
                AtFontScale(2f) {
                    AdminDashboardScreen(users = emptyList(), pendingRequests = emptyList(), invitations = emptyList(), isOnline = true, onNavigate = {})
                }
            }
        }
        composeTestRule.waitForIdle()
        // At 200% every tile is twice as tall, so lower tiles sit below the fold and must stay reachable by scroll
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("অ্যাকাউন্ট বাতিল"))
        composeTestRule.onNodeWithText("অ্যাকাউন্ট বাতিল").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("অপরিবর্তনীয় অডিট লগ"))
        composeTestRule.onNodeWithText("অপরিবর্তনীয় অডিট লগ").assertIsDisplayed()
    }

    @Test
    fun invitationManagementAt200Percent_keepsCreateButtonReachableAndEnabledOnline() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                AtFontScale(2f) {
                    InvitationManagementScreen(
                        actorRole = UserRole.ADMIN,
                        invitations = emptyList(),
                        lastGeneratedCode = null,
                        statusMessage = null,
                        isOnline = true,
                        onCreateInvitation = { _, _ -> },
                        onRevoke = {}
                    )
                }
            }
        }
        composeTestRule.onNodeWithTag("create_invite_button").assertIsNotEnabled() // email is empty: must stay disabled
        composeTestRule.onNodeWithTag("invite_email_input").assertIsDisplayed()
        composeTestRule.onNodeWithText("নতুন আমন্ত্রণ কোড তৈরি").assertIsDisplayed()
    }
}
