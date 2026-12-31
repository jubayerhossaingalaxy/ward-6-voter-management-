package com.example

import android.content.Context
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
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.WardDatabase
import com.example.core.datastore.ThemeMode
import com.example.data.demo.DemoRepository
import com.example.data.repository.LocalWardRepository
import com.example.ui.demo.DemoTab
import com.example.ui.demo.DemoViewModel
import com.example.ui.demo.DemoWorkspace
import com.example.ui.theme.WardVoterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1300dp-h900dp")
class MultiWindowResizeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: WardDatabase
    private lateinit var demoVm: DemoViewModel
    private var seededRecordId: Long = 0L

    @Before
    fun setup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prodRepo = LocalWardRepository(db)
        prodRepo.ensureProductionAreasInitialized()
        val podughar = prodRepo.areas.first().first { it.areaCode == "W6-PODUGHAR" }
        seededRecordId = prodRepo.upsertRecord(
            AuthorizedRecordEntity(
                serialCode = "W6-1001",
                fullNameBn = "টেস্ট নাগরিক ১",
                guardianNameBn = "টেস্ট পিতা ১",
                areaId = podughar.id,
                areaNameBn = podughar.nameBn,
                householdNo = "H-1",
                referenceMasked = "****1001",
                sourceDocumentName = "ward6_test.pdf"
            ),
            actorUid = "test"
        ).getOrThrow()
        prodRepo.upsertRecord(
            AuthorizedRecordEntity(
                serialCode = "W6-1002",
                fullNameBn = "টেস্ট নাগরিক ২",
                guardianNameBn = "টেস্ট পিতা ২",
                areaId = podughar.id,
                areaNameBn = podughar.nameBn,
                householdNo = "H-2",
                referenceMasked = "****1002",
                sourceDocumentName = "ward6_test.pdf"
            ),
            actorUid = "test"
        ).getOrThrow()
        demoVm = DemoViewModel(DemoRepository(prodRepo, db))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Composable
    private fun ResizableWindow(width: Dp, height: Dp, content: @Composable () -> Unit) {
        Box(modifier = Modifier.width(width).height(height)) { content() }
    }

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

        width.value = 839.dp
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").assertIsDisplayed()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertDoesNotExist()

        width.value = 840.dp
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertIsDisplayed()
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").assertDoesNotExist()
    }

    @Test
    fun resizeAcrossTheRailThreshold_keepsTabQueryResultsAndFocus() {
        val width = mutableStateOf(700.dp)
        showDemoWindow(width)

        composeTestRule.onNodeWithTag("demo_nav_SEARCH").performClick()
        composeTestRule.onNodeWithTag("demo_search_input").performTextInput("W6-***1")
        composeTestRule.waitUntil(3_000) { demoVm.filteredRecords.value.size == 1 }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_record_card_$seededRecordId").assertIsDisplayed()

        width.value = 1100.dp
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").assertDoesNotExist()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithTag("demo_search_input").assertIsDisplayed().assertIsFocused()
            .assertTextContains("W6-***1")
        composeTestRule.onNodeWithTag("demo_record_card_$seededRecordId").assertIsDisplayed()
        assertEquals(DemoTab.SEARCH, demoVm.selectedTab.value)

        width.value = 700.dp
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_rail_SEARCH").assertDoesNotExist()
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithTag("demo_search_input").assertIsFocused().assertTextContains("W6-***1")
        composeTestRule.onNodeWithTag("demo_record_card_$seededRecordId").assertIsDisplayed()
        assertEquals(DemoTab.SEARCH, demoVm.selectedTab.value)
    }

    @Test
    fun freeformResizing_switchesChromeOnEveryStepWithoutLosingTheSearch() {
        val width = mutableStateOf(900.dp)
        showDemoWindow(width)

        composeTestRule.onNodeWithTag("demo_rail_SEARCH").performClick()
        composeTestRule.onNodeWithTag("demo_search_input").performTextInput("ward6_test")
        composeTestRule.waitUntil(3_000) { demoVm.filteredRecords.value.size == 2 }
        val matching = demoVm.filteredRecords.value.size

        for (stepDp in listOf(500, 1200, 650, 840, 390, 1000)) {
            width.value = stepDp.dp
            composeTestRule.waitForIdle()
            val rail = stepDp >= 840
            composeTestRule.onNodeWithTag(if (rail) "demo_rail_SEARCH" else "demo_nav_SEARCH")
                .assertIsDisplayed().assertIsSelected()
            composeTestRule.onNodeWithTag(if (rail) "demo_nav_SEARCH" else "demo_rail_SEARCH").assertDoesNotExist()
            composeTestRule.onNodeWithTag("demo_search_input").assertIsDisplayed().assertTextContains("ward6_test")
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
