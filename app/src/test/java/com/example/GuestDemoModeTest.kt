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
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.WardDatabase
import com.example.core.datastore.ThemeMode
import com.example.core.datastore.ThemePreferences
import com.example.data.demo.DemoDataSource
import com.example.data.demo.DemoRepository
import com.example.data.repository.LocalWardRepository
import com.example.domain.model.AccountStatus
import com.example.domain.model.AppSession
import com.example.domain.model.SessionGuard
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole
import com.example.ui.auth.LoginScreen
import com.example.ui.demo.DemoTab
import com.example.ui.demo.DemoViewModel
import com.example.ui.demo.DemoWorkspace
import com.example.ui.theme.WardVoterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GuestDemoModeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun sessionGuard_blocksDemoAndUnauthenticatedFromProduction() {
        val demo = AppSession.Demo(UserRole.SUPER_ADMIN)
        val unauth = AppSession.Unauthenticated
        val pendingAuth = AppSession.Authenticated(
            UserProfileDto(uid = "p1", role = UserRole.VIEWER.name, status = AccountStatus.PENDING.name)
        )
        val activeAuth = AppSession.Authenticated(
            UserProfileDto(uid = "a1", role = UserRole.VIEWER.name, status = AccountStatus.ACTIVE.name)
        )

        assertFalse(SessionGuard.canAccessProductionData(demo))
        assertFalse(SessionGuard.canMutateFirebase(demo))
        assertFalse(SessionGuard.canExportRealData(demo))

        assertFalse(SessionGuard.canAccessProductionData(unauth))
        assertFalse(SessionGuard.canAccessProductionData(pendingAuth))

        assertTrue(SessionGuard.canAccessProductionData(activeAuth))
        assertTrue(SessionGuard.canMutateFirebase(activeAuth))
        assertTrue(SessionGuard.canExportRealData(activeAuth))

        var demoBlocked = false
        try {
            SessionGuard.requireProductionAccess(demo, "export_real_records")
        } catch (_: SecurityException) {
            demoBlocked = true
        }
        assertTrue(demoBlocked)
    }

    @Test
    fun demoRepository_withoutDbReturnsZeroFakeRecords() = runBlocking {
        val repo = DemoRepository()
        assertFalse(repo.isConnectedToRealDb)
        assertTrue(repo.areas.first().isEmpty())
        assertTrue(repo.maskedRecords.first().isEmpty())
        assertEquals(0, repo.recordCount.first())
        assertTrue(repo.importJobs.first().isEmpty())
        assertTrue(repo.documents.first().isEmpty())
        assertTrue(repo.backups.first().isEmpty())
        assertTrue(repo.documentTemplates.first().isEmpty())
        assertTrue(repo.candidateProfiles.first().isEmpty())
        assertTrue(repo.printerProfiles.first().isEmpty())
        assertTrue(repo.printHistory.first().isEmpty())
    }

    @Test
    fun demoRepository_readsSameRealRoomDbReadOnlyAndMasksPii() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prodRepo = LocalWardRepository(db)

        try {
            prodRepo.ensureProductionAreasInitialized()
            val podughar = prodRepo.areas.first().first { it.areaCode == "W6-PODUGHAR" }
            prodRepo.upsertRecord(
                AuthorizedRecordEntity(
                    serialCode = "W6-9001",
                    fullNameBn = "গোপনীয় বাস্তব নাম",
                    guardianNameBn = "গোপনীয় পিতা",
                    fatherNameBn = "গোপনীয় পিতা",
                    motherNameBn = "গোপনীয় মাতা",
                    addressBn = "গোপনীয় ঠিকানা",
                    gender = "MALE",
                    areaId = podughar.id,
                    areaNameBn = podughar.nameBn,
                    householdNo = "H-99",
                    referenceMasked = "****9001",
                    isSynthetic = false,
                    verificationStatus = "VERIFIED",
                    dataSource = "PDF_IMPORT"
                ),
                actorUid = "owner"
            ).getOrThrow()

            val demoRepo = DemoRepository(prodRepo, db)
            assertTrue(demoRepo.isConnectedToRealDb)
            assertEquals(4, demoRepo.areas.first().size)
            assertEquals(1, demoRepo.recordCount.first())

            val masked = demoRepo.maskedRecords.first()
            assertEquals(1, masked.size)
            assertEquals("W6-***1", masked.first().maskedSerial)
            assertEquals(podughar.nameBn, masked.first().areaNameBn)
            assertEquals("MALE", masked.first().gender)
            assertEquals("VERIFIED", masked.first().verificationStatus)

            val stats = demoRepo.realStats.first()
            assertEquals(1, stats.totalRecords)
            assertEquals(1, stats.maleCount)
            assertEquals(1, stats.verifiedCount)
            assertEquals(1, stats.pdfSourceCount)

            // Resetting Demo UI must NEVER delete or modify real Room DB records.
            demoRepo.setSearchQuery("W6-")
            demoRepo.setSelectedAreaId(podughar.id)
            demoRepo.setSelectedGender("MALE")
            demoRepo.setDemoThemeMode(ThemeMode.DARK)
            demoRepo.switchSimulatedRole(UserRole.SUPER_ADMIN)
            demoRepo.resetDemoSession()

            assertEquals("", demoRepo.searchQuery.value)
            assertEquals(null, demoRepo.selectedAreaId.value)
            assertEquals("ALL", demoRepo.selectedGender.value)
            assertEquals(ThemeMode.SYSTEM, demoRepo.demoThemeMode.value)
            assertEquals(UserRole.VIEWER, demoRepo.simulatedRole.value)
            assertEquals(1, prodRepo.allRecords.first().size)
            assertEquals("W6-9001", prodRepo.allRecords.first().first().serialCode)
        } finally {
            db.close()
        }
    }

    @Test
    fun demoViewModel_roleSwitchingGatesAdminPreview() {
        val vm = DemoViewModel()
        assertEquals(UserRole.VIEWER, vm.simulatedRole.value)
        assertFalse(vm.canPreviewAdmin())

        vm.selectTab(DemoTab.ADMIN)
        assertEquals(DemoTab.HOME, vm.selectedTab.value)

        vm.switchRole(UserRole.DATA_ENTRY)
        assertFalse(vm.canPreviewAdmin())

        vm.switchRole(UserRole.MANAGER)
        assertFalse(vm.canPreviewAdmin())

        vm.switchRole(UserRole.ADMIN)
        assertTrue(vm.canPreviewAdmin())
        vm.selectTab(DemoTab.ADMIN)
        assertEquals(DemoTab.ADMIN, vm.selectedTab.value)

        vm.switchRole(UserRole.SUPER_ADMIN)
        assertTrue(vm.canPreviewAdmin())
        assertEquals(DemoTab.ADMIN, vm.selectedTab.value)

        vm.switchRole(UserRole.VIEWER)
        assertEquals(DemoTab.HOME, vm.selectedTab.value)
    }

    @Test
    fun demoIsolation_productionThemePreferencesUntouched() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prodPrefs = ThemePreferences(context)
        assertEquals(ThemeMode.SYSTEM, prodPrefs.themeMode.first())

        val demoVm = DemoViewModel()
        demoVm.setDemoTheme(ThemeMode.DARK)
        demoVm.switchRole(UserRole.SUPER_ADMIN)

        assertEquals(ThemeMode.DARK, demoVm.demoThemeMode.value)
        assertEquals(ThemeMode.SYSTEM, prodPrefs.themeMode.first())
    }

    @Test
    fun loginScreen_showsExploreDemoButtonAndTriggersCallback() {
        var demoClicked = false
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.DARK) {
                LoginScreen(
                    onAuthSuccess = {},
                    onShowHelp = {},
                    onShowPrivacy = {},
                    onExploreDemo = { demoClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("৬ নং ওয়ার্ড ভোটার অনুসন্ধান").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("explore_demo_button"))
        composeTestRule.onNodeWithTag("explore_demo_button").assertIsDisplayed().performClick()
        assertTrue(demoClicked)
    }

    @Test
    fun demoWorkspace_showsRealDataBannerEmptyStateRoleSwitchAndExits() {
        val demoVm = DemoViewModel()
        var exited = false
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                DemoWorkspace(
                    demoViewModel = demoVm,
                    onExitDemoToLogin = {
                        demoVm.resetDemoSession()
                        exited = true
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("demo_mode_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText(DemoDataSource.DEMO_BANNER_TEXT).assertIsDisplayed()

        // Switch preview role to SUPER_ADMIN -> Admin tab appears
        composeTestRule.onNodeWithTag("demo_role_chip_SUPER_ADMIN").performClick()
        composeTestRule.waitForIdle()
        assertEquals(UserRole.SUPER_ADMIN, demoVm.simulatedRole.value)
        composeTestRule.onNodeWithTag("demo_nav_ADMIN").assertIsDisplayed()

        // Navigate to Search tab -> empty real DB shows honest empty state (zero fake records)
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_search_input").performTextInput("W6")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("কোনো বাস্তব রেকর্ড এখনো যুক্ত করা হয়নি").assertExists()

        // Exit Demo resets UI state cleanly
        composeTestRule.onNodeWithTag("exit_demo_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(exited)
        assertEquals(UserRole.VIEWER, demoVm.simulatedRole.value)
        assertEquals("", demoVm.searchQuery.value)
        assertEquals(DemoTab.HOME, demoVm.selectedTab.value)
    }
}
