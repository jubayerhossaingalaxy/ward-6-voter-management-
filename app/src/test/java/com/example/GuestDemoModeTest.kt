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
import com.example.ui.auth.OnboardingScreen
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
    fun demoRepository_searchAndAreaFilterWorkOffline() = runBlocking {
        val repo = DemoRepository()

        assertEquals(4, repo.areas.value.size)
        assertEquals(10, repo.records.value.size)

        repo.setSearchQuery("DEMO-REF-0001")
        val byRef = repo.filteredRecords.first()
        assertEquals(1, byRef.size)
        assertEquals("DEMO-REF-0001", byRef.first().referenceCode)

        repo.setSearchQuery("কাল্পনিক পিতা জামাল")
        val byFather = repo.filteredRecords.first()
        assertEquals(1, byFather.size)
        assertEquals("DEMO-REF-0002", byFather.first().referenceCode)

        repo.setSearchQuery("কাল্পনিক মাতা ফরিদা")
        val byMother = repo.filteredRecords.first()
        assertEquals(1, byMother.size)
        assertEquals("DEMO-REF-0005", byMother.first().referenceCode)

        repo.setSearchQuery("")
        repo.setSelectedAreaId(2L)
        val byArea = repo.filteredRecords.first()
        assertTrue(byArea.isNotEmpty())
        assertTrue(byArea.all { it.areaId == 2L })
    }

    @Test
    fun demoRepository_addAreaSimulatePdfAndGenerateReport() {
        val repo = DemoRepository()
        val initialAreas = repo.areas.value.size
        val initialJobs = repo.importJobs.value.size

        assertTrue(repo.addDemoArea("DEMO-C", "মধ্য নমুনা পাড়া", "কাল্পনিক টেস্ট ব্লক"))
        assertFalse(repo.addDemoArea("DEMO-C", "ডুপ্লিকেট", ""))
        assertEquals(initialAreas + 1, repo.areas.value.size)

        val job = repo.simulatePdfImport(repo.pdfFixtures.last())
        assertEquals(initialJobs + 1, repo.importJobs.value.size)
        assertTrue(job.statusBn.contains("সিমুলেটেড"))

        val report = repo.generateSampleReport("নমুনা রিপোর্ট", "টেস্ট সাবটাইটেল", 5)
        assertEquals(1, repo.reports.value.size)
        assertEquals(2, report.pageCount)
        assertTrue(report.summaryBn.contains("সিমুলেটেড"))
    }

    @Test
    fun demoRepository_resetRestoresInitialState() {
        val repo = DemoRepository()
        repo.addDemoArea("DEMO-X", "অতিরিক্ত নমুনা", "")
        repo.setDemoThemeMode(ThemeMode.DARK)
        repo.switchSimulatedRole(UserRole.SUPER_ADMIN)
        repo.setSearchQuery("আরিফ")
        repo.setSelectedAreaId(1L)
        repo.generateSampleReport("অস্থায়ী", "ডেমো", 4)
        repo.simulatePdfImport(repo.pdfFixtures.first())

        repo.resetDemoSession()

        assertEquals(4, repo.areas.value.size)
        assertEquals(10, repo.records.value.size)
        assertEquals(1, repo.importJobs.value.size)
        assertTrue(repo.reports.value.isEmpty())
        assertEquals(ThemeMode.SYSTEM, repo.demoThemeMode.value)
        assertEquals(UserRole.VIEWER, repo.simulatedRole.value)
        assertEquals("", repo.searchQuery.value)
        assertEquals(null, repo.selectedAreaId.value)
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
    fun demoIsolation_productionThemePreferencesAndRoomUntouched() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prodRepo = LocalWardRepository(db)
        val prodPrefs = ThemePreferences(context)

        try {
            assertEquals(ThemeMode.SYSTEM, prodPrefs.themeMode.first())
            assertTrue(prodRepo.allRecords.first().isEmpty())

            val demoVm = DemoViewModel()
            demoVm.setDemoTheme(ThemeMode.DARK)
            demoVm.addDemoArea("DEMO-ISO", "আইসোলেশন এলাকা", "")
            demoVm.switchRole(UserRole.SUPER_ADMIN)
            demoVm.generateSampleReport("আইসোলেশন রিপোর্ট", "নমুনা", 5)

            assertEquals(ThemeMode.DARK, demoVm.demoThemeMode.value)
            assertEquals(ThemeMode.SYSTEM, prodPrefs.themeMode.first())
            assertTrue(prodRepo.allRecords.first().isEmpty())
            assertTrue(prodRepo.areas.first().isEmpty())
            assertTrue(prodRepo.documents.first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun loginScreen_showsExploreDemoButtonAndTriggersCallback() {
        var demoClicked = false
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                LoginScreen(
                    onAuthSuccess = {},
                    onShowHelp = {},
                    onShowPrivacy = {},
                    onExploreDemo = { demoClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("explore_demo_button"))
        composeTestRule.onNodeWithTag("explore_demo_button").assertIsDisplayed().performClick()
        assertTrue(demoClicked)
    }

    @Test
    fun onboardingScreen_showsExploreDemoButtonAndTriggersCallback() {
        var demoClicked = false
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                OnboardingScreen(
                    onContinue = {},
                    onExploreDemo = { demoClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("onboarding_explore_demo_button"))
        composeTestRule.onNodeWithTag("onboarding_explore_demo_button").assertIsDisplayed().performClick()
        assertTrue(demoClicked)
    }

    @Test
    fun demoWorkspace_showsPersistentBannerSwitchesRoleSearchesAndExits() {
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

        // Persistent Demo banner visible immediately
        composeTestRule.onNodeWithTag("demo_mode_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText(DemoDataSource.DEMO_BANNER_TEXT).assertIsDisplayed()

        // Switch simulated role to SUPER_ADMIN -> Admin tab appears
        composeTestRule.onNodeWithTag("demo_role_chip_SUPER_ADMIN").performClick()
        composeTestRule.waitForIdle()
        assertEquals(UserRole.SUPER_ADMIN, demoVm.simulatedRole.value)
        composeTestRule.onNodeWithTag("demo_nav_ADMIN").assertIsDisplayed()

        // Navigate to Search tab and filter fictional record
        composeTestRule.onNodeWithTag("demo_nav_SEARCH").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_search_input").performTextInput("DEMO-REF-0001")
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            demoVm.filteredRecords.value.size == 1
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("demo_record_card_DEMO-REF-0001").assertIsDisplayed()

        // Exit Demo resets session cleanly
        composeTestRule.onNodeWithTag("exit_demo_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(exited)
        assertEquals(UserRole.VIEWER, demoVm.simulatedRole.value)
        assertEquals("", demoVm.searchQuery.value)
        assertEquals(DemoTab.HOME, demoVm.selectedTab.value)
    }
}
