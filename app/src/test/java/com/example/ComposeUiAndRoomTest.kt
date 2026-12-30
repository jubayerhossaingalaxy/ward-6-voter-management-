package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.WardDatabase
import com.example.core.datastore.ThemeMode
import com.example.data.repository.LocalWardRepository
import com.example.domain.model.AccountStatus
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.OfflineBanner
import com.example.ui.components.ProcessingStatusCard
import com.example.ui.components.SearchField
import com.example.ui.components.StatusBadge
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.theme.WardVoterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposeUiAndRoomTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: WardDatabase
    private lateinit var repo: LocalWardRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = LocalWardRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun room_initializesRealWardAreasWithZeroFakeRecordsAndSupportsCrud() = runBlocking {
        repo.ensureProductionAreasInitialized()
        val areas = repo.areas.first()
        val records = repo.allRecords.first()
        assertEquals(4, areas.size)
        assertEquals(setOf("W6", "W6-PODUGHAR", "W6-ULAK", "W6-BARIKHALI"), areas.map { it.areaCode }.toSet())
        assertEquals(0, records.size)

        val podughar = areas.first { it.areaCode == "W6-PODUGHAR" }
        val insertedId = repo.upsertRecord(
            com.example.core.database.AuthorizedRecordEntity(
                serialCode = "W6-0001",
                fullNameBn = "টেস্ট নাগরিক",
                guardianNameBn = "টেস্ট পিতা",
                fatherNameBn = "টেস্ট পিতা",
                motherNameBn = "টেস্ট মাতা",
                addressBn = "পদুঘর রোড",
                gender = "MALE",
                areaId = podughar.id,
                areaNameBn = podughar.nameBn,
                householdNo = "H-10",
                referenceMasked = "****1234",
                isSynthetic = false
            ),
            actorUid = "test"
        ).getOrThrow()
        assertTrue(insertedId > 0L)

        val found = repo.searchRecords("W6-0001", null).first()
        assertEquals(1, found.size)
        assertEquals("W6-0001", found.first().serialCode)

        val deleted = repo.deleteRecord(found.first().id, "W6-0001", "test")
        assertTrue(deleted.isSuccess)
        assertEquals(0, repo.allRecords.first().size)
    }

    @Test
    fun dashboard_viewerDoesNotSeeAdminTile() {
        val viewer = UserProfileDto(
            uid = "v1",
            displayName = "নমুনা ভিউয়ার",
            email = "viewer@example.com",
            role = UserRole.VIEWER.name,
            status = AccountStatus.ACTIVE.name
        )
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                DashboardScreen(
                    profile = viewer,
                    recordCount = 12,
                    importCount = 1,
                    pendingRequestsCount = 2,
                    recentLogs = emptyList(),
                    isOnline = true,
                    onNavigate = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("dash_search_tile"))
        composeTestRule.onNodeWithTag("dash_search_tile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dash_admin_tile").assertDoesNotExist()
    }

    @Test
    fun dashboard_superAdminSeesAdminTileInDarkTheme() {
        val superAdmin = UserProfileDto(
            uid = "sa1",
            displayName = "মালিক",
            email = "jubayerhossaingalaxy@gmail.com",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.DARK) {
                DashboardScreen(
                    profile = superAdmin,
                    recordCount = 12,
                    importCount = 0,
                    pendingRequestsCount = 3,
                    recentLogs = emptyList(),
                    isOnline = true,
                    onNavigate = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("৬ নং ওয়ার্ড ভোটার অনুসন্ধান").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("dash_admin_tile"))
        composeTestRule.onNodeWithTag("dash_admin_tile").assertIsDisplayed()
    }

    @Test
    fun components_offlineBannerAndProcessingCancelWork() {
        var cancelled = false
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                OfflineBanner(visible = true)
                ProcessingStatusCard(
                    fileName = "test.pdf",
                    currentPage = 2,
                    totalPages = 5,
                    operationLabel = "চলছে",
                    onCancel = { cancelled = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2 / 5").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_pdf_processing_button").performClick()
        assertTrue(cancelled)
    }

    @Test
    fun components_searchFieldAndStatusBadgeRenderAndUpdate() {
        var typed = ""
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.DARK) {
                StatusBadge(label = "সক্রিয়", tone = BadgeTone.SUCCESS)
                SearchField(
                    query = "",
                    onQueryChange = { typed = it },
                    placeholder = "অনুসন্ধান"
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("সক্রিয়").assertIsDisplayed()
        composeTestRule.onNodeWithTag("search_input").performTextInput("W6-0002")
        assertEquals("W6-0002", typed)
    }
}
