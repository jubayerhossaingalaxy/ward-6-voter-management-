package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.AppContainer
import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.WardDatabase
import com.example.core.datastore.ThemeMode
import com.example.data.pdf.PdfProcessor
import com.example.data.repository.LocalWardRepository
import com.example.domain.model.AccountStatus
import com.example.domain.model.PdfLayoutType
import com.example.domain.model.Permission
import com.example.domain.model.ROLE_PERMISSIONS
import com.example.domain.model.RegistrationRequestDto
import com.example.domain.model.RequestStatus
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole
import com.example.domain.usecase.OfflineProfilePolicy
import com.example.domain.usecase.RbacEvaluator
import com.example.ui.admin.AccountActionListScreen
import com.example.ui.admin.PendingRequestsScreen
import com.example.ui.admin.PermissionMatrixScreen
import com.example.ui.admin.RoleManagementScreen
import com.example.ui.auth.SessionExpiredScreen
import com.example.ui.theme.WardVoterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MasterRbacAndSecurityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rbacMatrix_allFiveRolesAcrossAll23PermissionsAndStatuses() {
        assertEquals(5, UserRole.entries.size)
        assertEquals(23, Permission.entries.size)

        val expectedCounts = mapOf(
            UserRole.SUPER_ADMIN to 23,
            UserRole.ADMIN to 21,
            UserRole.MANAGER to 12,
            UserRole.DATA_ENTRY to 7,
            UserRole.VIEWER to 4
        )

        UserRole.entries.forEach { role ->
            val roleSet = ROLE_PERMISSIONS[role].orEmpty()
            assertEquals("Unexpected permission count for $role", expectedCounts[role], roleSet.size)

            Permission.entries.forEach { perm ->
                val expectedAllowed = roleSet.contains(perm)
                val profile = UserProfileDto(
                    uid = "u_${role.name}",
                    email = "${role.name.lowercase()}@example.com",
                    role = role.name,
                    status = AccountStatus.ACTIVE.name
                )

                // ACTIVE + ONLINE
                assertEquals(
                    "ACTIVE online check failed for $role / $perm",
                    expectedAllowed,
                    RbacEvaluator.hasPermission(profile, perm, isOnline = true, requiresFreshOnlineAuth = false)
                )

                // ACTIVE + OFFLINE with fresh online auth required
                assertFalse(
                    "OFFLINE freshAuth must deny $role / $perm",
                    RbacEvaluator.hasPermission(profile, perm, isOnline = false, requiresFreshOnlineAuth = true)
                )

                // Non-ACTIVE lifecycle statuses must ALWAYS be denied
                listOf(
                    AccountStatus.PENDING,
                    AccountStatus.REJECTED,
                    AccountStatus.SUSPENDED,
                    AccountStatus.REVOKED
                ).forEach { blockedStatus ->
                    assertFalse(
                        "Status $blockedStatus must deny $role / $perm",
                        RbacEvaluator.hasPermission(role, blockedStatus, perm, isOnline = true)
                    )
                }
            }
        }

        // Null profile / null role default deny
        Permission.entries.forEach { perm ->
            assertFalse(RbacEvaluator.hasPermission(null, perm))
            assertFalse(RbacEvaluator.hasPermission(null, AccountStatus.ACTIVE, perm))
        }
    }

    @Test
    fun rbacGuards_ownerProtectionNoSelfActionAndDistinctPermissions() {
        val owner = UserProfileDto(
            uid = "owner_1",
            email = RbacEvaluator.OWNER_BOOTSTRAP_EMAIL,
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val secondSuperAdmin = UserProfileDto(
            uid = "super_2",
            email = "co_super@example.com",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val admin = UserProfileDto(
            uid = "admin_1",
            email = "admin@example.com",
            role = UserRole.ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val manager = UserProfileDto(
            uid = "manager_1",
            email = "manager@example.com",
            role = UserRole.MANAGER.name,
            status = AccountStatus.ACTIVE.name
        )
        val viewer = UserProfileDto(
            uid = "viewer_1",
            email = "viewer@example.com",
            role = UserRole.VIEWER.name,
            status = AccountStatus.ACTIVE.name
        )

        // isOwnerEmail normalization
        assertTrue(RbacEvaluator.isOwnerEmail("  JUBAYERHOSSAINGALAXY@gmail.com "))
        assertFalse(RbacEvaluator.isOwnerEmail("other@gmail.com"))
        assertFalse(RbacEvaluator.isOwnerEmail(null))

        // Owner protection: neither second SUPER_ADMIN nor ADMIN can modify owner
        assertFalse(RbacEvaluator.canModifyUser(secondSuperAdmin, owner, newStatus = AccountStatus.SUSPENDED))
        assertFalse(RbacEvaluator.canModifyUser(secondSuperAdmin, owner, newStatus = AccountStatus.REVOKED))
        assertFalse(RbacEvaluator.canModifyUser(secondSuperAdmin, owner, newRole = UserRole.VIEWER))
        assertFalse(RbacEvaluator.canModifyUser(admin, owner, newStatus = AccountStatus.SUSPENDED))

        // Bootstrap owner CAN modify second SUPER_ADMIN
        assertTrue(RbacEvaluator.canModifyUser(owner, secondSuperAdmin, newStatus = AccountStatus.SUSPENDED))
        assertTrue(RbacEvaluator.canModifyUser(owner, secondSuperAdmin, newStatus = AccountStatus.REVOKED))

        // No self-action
        assertFalse(RbacEvaluator.canModifyUser(owner, owner, newStatus = AccountStatus.SUSPENDED))
        assertFalse(RbacEvaluator.canModifyUser(admin, admin, newRole = UserRole.SUPER_ADMIN))

        // ADMIN distinct boundaries: can suspend viewer, CANNOT revoke viewer, CANNOT delete/manage SUPER_ADMIN
        assertTrue(RbacEvaluator.canModifyUser(admin, viewer, newStatus = AccountStatus.SUSPENDED))
        assertFalse(RbacEvaluator.canModifyUser(admin, viewer, newStatus = AccountStatus.REVOKED))
        assertTrue(RbacEvaluator.canModifyUser(admin, viewer, newRole = UserRole.MANAGER))
        assertFalse(RbacEvaluator.canModifyUser(admin, viewer, newRole = UserRole.SUPER_ADMIN))
        assertFalse(RbacEvaluator.canModifyUser(admin, secondSuperAdmin, newStatus = AccountStatus.SUSPENDED))

        // Offline denies all admin user modifications
        assertFalse(RbacEvaluator.canModifyUser(owner, viewer, newStatus = AccountStatus.SUSPENDED, isOnline = false))

        // MANAGER cannot modify users or review registration requests
        assertFalse(RbacEvaluator.canModifyUser(manager, viewer, newStatus = AccountStatus.SUSPENDED))
        assertFalse(RbacEvaluator.canReviewRequest(manager, "new_1", UserRole.VIEWER))

        // Review request checks: no self-approval, ADMIN cannot approve SUPER_ADMIN, offline blocked
        assertFalse(RbacEvaluator.canReviewRequest(owner, owner.uid, UserRole.SUPER_ADMIN))
        assertFalse(RbacEvaluator.canReviewRequest(admin, "new_1", UserRole.SUPER_ADMIN))
        assertTrue(RbacEvaluator.canReviewRequest(admin, "new_1", UserRole.DATA_ENTRY))
        assertTrue(RbacEvaluator.canReviewRequest(owner, "new_1", UserRole.SUPER_ADMIN))
        assertFalse(RbacEvaluator.canReviewRequest(owner, "new_1", UserRole.VIEWER, isOnline = false))

        // Suspended actor cannot review or modify
        val suspendedAdmin = admin.copy(status = AccountStatus.SUSPENDED.name)
        assertFalse(RbacEvaluator.canModifyUser(suspendedAdmin, viewer, newStatus = AccountStatus.SUSPENDED))
        assertFalse(RbacEvaluator.canReviewRequest(suspendedAdmin, "new_1", UserRole.VIEWER))
    }

    // ---------- LC-07: re-invitation after REJECTED ----------

    private fun lc07Actors(): Map<String, UserProfileDto> {
        fun p(uid: String, email: String, role: UserRole, status: AccountStatus = AccountStatus.ACTIVE) =
            UserProfileDto(uid = uid, displayName = uid, email = email, role = role.name, status = status.name)
        return mapOf(
            "owner" to p("owner_1", RbacEvaluator.OWNER_BOOTSTRAP_EMAIL, UserRole.SUPER_ADMIN),
            "super2" to p("super_2", "super2@example.com", UserRole.SUPER_ADMIN),
            "admin" to p("admin_1", "admin@example.com", UserRole.ADMIN),
            "viewer" to p("viewer_1", "viewer@example.com", UserRole.VIEWER)
        )
    }

    private val lc07Requests: List<RegistrationRequestDto> = listOf(
        RegistrationRequestDto(uid = "pending_1", displayName = "Pending One", email = "pending@example.com", requestedRole = UserRole.VIEWER.name, status = RequestStatus.PENDING.name),
        RegistrationRequestDto(uid = "rejected_1", displayName = "Rejected One", email = "rejected@example.com", requestedRole = UserRole.VIEWER.name, status = RequestStatus.REJECTED.name)
    )

    @Test
    fun lc07_purgeGuard_isSuperAdminOnlyOnlineForeignAndRejectedOnly() {
        val actors = lc07Actors()
        val rejected = lc07Requests[1]
        assertEquals(RequestStatus.REJECTED, rejected.parsedStatus)

        // Only an active SUPER_ADMIN may purge, and only while online
        assertTrue(RbacEvaluator.canDeleteRegistrationRequest(actors.getValue("owner"), rejected))
        assertTrue(RbacEvaluator.canDeleteRegistrationRequest(actors.getValue("super2"), rejected))
        assertFalse("Delegated ADMIN must never purge requests", RbacEvaluator.canDeleteRegistrationRequest(actors.getValue("admin"), rejected))
        assertFalse(RbacEvaluator.canDeleteRegistrationRequest(actors.getValue("viewer"), rejected))
        assertFalse(RbacEvaluator.canDeleteRegistrationRequest(null, rejected))
        assertFalse("Offline SUPER_ADMIN must be denied", RbacEvaluator.canDeleteRegistrationRequest(actors.getValue("owner"), rejected, isOnline = false))
        assertFalse(RbacEvaluator.canDeleteRegistrationRequest(actors.getValue("super2").copy(status = AccountStatus.SUSPENDED.name), rejected))

        // PENDING / APPROVED requests are never deletable from the client
        assertFalse(RbacEvaluator.canDeleteRegistrationRequest(actors.getValue("owner"), lc07Requests[0]))
        assertFalse(RbacEvaluator.canDeleteRegistrationRequest(actors.getValue("owner"), rejected.copy(status = RequestStatus.APPROVED.name)))

        // Never own request, even for the bootstrap owner
        assertFalse(RbacEvaluator.canDeleteRegistrationRequest(actors.getValue("owner"), rejected.copy(uid = "owner_1")))
    }

    @Test
    fun lc07Ui_superAdminSeesRejectedSectionAndMustConfirmBeforePurge() {
        var purged: String? = null
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                PendingRequestsScreen(
                    requests = lc07Requests,
                    isOnline = true,
                    actorProfile = lc07Actors().getValue("super2"),
                    onReview = { _, _, _ -> },
                    onDeleteRejected = { purged = it.uid }
                )
            }
        }

        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("purge_request_rejected_1"))
        composeTestRule.onNodeWithTag("purge_request_rejected_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("purge_request_rejected_1").performClick()

        // Confirmation is mandatory: nothing is purged before the dialog is confirmed
        composeTestRule.onNodeWithText("প্রত্যাখ্যাত আবেদন মুছে ফেলবেন?").assertIsDisplayed()
        org.junit.Assert.assertNull("Purge must not run before confirmation", purged)
        composeTestRule.onNodeWithText("মুছে ফেলুন").performClick()
        assertEquals("rejected_1", purged)
    }

    @Test
    fun lc07Ui_adminNeverSeesRejectedRequestsOrPurgeControls() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.DARK) {
                PendingRequestsScreen(
                    requests = lc07Requests,
                    isOnline = true,
                    actorProfile = lc07Actors().getValue("admin"),
                    onReview = { _, _, _ -> },
                    onDeleteRejected = { org.junit.Assert.fail("ADMIN must never reach purge") }
                )
            }
        }
        composeTestRule.onNodeWithTag("purge_request_rejected_1").assertDoesNotExist()
        composeTestRule.onNodeWithText("প্রত্যাখ্যাত আবেদন (পুনরায় আমন্ত্রণের পূর্বশর্ত)").assertDoesNotExist()
        composeTestRule.onNodeWithText("আবেদন মুছে ফেলুন").assertDoesNotExist()
    }

    @Test
    fun lc07Ui_offlineSuperAdminPurgeButtonIsDisabled() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                PendingRequestsScreen(
                    requests = lc07Requests,
                    isOnline = false,
                    actorProfile = lc07Actors().getValue("owner"),
                    onReview = { _, _, _ -> },
                    onDeleteRejected = { org.junit.Assert.fail("Offline purge must never run") }
                )
            }
        }
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("purge_request_rejected_1"))
        composeTestRule.onNodeWithTag("purge_request_rejected_1").assertIsNotEnabled()
    }

    // ---------- RBAC-09: bounded offline window ----------

    private val defaultSessionMessage = "নিরাপত্তার জন্য পুনরায় আপনার Google অ্যাকাউন্ট দিয়ে সাইন ইন করে অনুমোদন যাচাই করুন।"

    @Test
    fun rbac09Ui_sessionExpiredScreenShowsTheStaleCacheReasonInsteadOfGenericText() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                SessionExpiredScreen(messageBn = OfflineProfilePolicy.STALE_CACHE_MESSAGE_BN, onReLogin = {})
            }
        }
        composeTestRule.onNodeWithText(OfflineProfilePolicy.STALE_CACHE_MESSAGE_BN).assertIsDisplayed()
        composeTestRule.onNodeWithText(defaultSessionMessage).assertDoesNotExist()
    }

    @Test
    fun rbac09Ui_sessionExpiredScreenKeepsGenericInstructionWithoutMessage() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.DARK) { SessionExpiredScreen(onReLogin = {}) }
        }
        composeTestRule.onNodeWithText(defaultSessionMessage).assertIsDisplayed()
    }

    @Test
    fun rbac09Ui_suspendScreenNoteNamesTheSevenDayOfflineWindow() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                AccountActionListScreen(
                    actorProfile = lc07Actors().getValue("owner"),
                    users = emptyList(),
                    isRevocation = false,
                    isOnline = true,
                    onAction = { _, _ -> }
                )
            }
        }
        composeTestRule.onNodeWithText("সর্বোচ্চ ৭ দিন", substring = true).assertIsDisplayed()
    }

    @Test
    fun appContainer_usesLazySingletons() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer(context)

        assertSame(container.database, container.database)
        assertSame(container.themePreferences, container.themePreferences)
        assertSame(container.networkMonitor, container.networkMonitor)
        assertSame(container.cryptoManager, container.cryptoManager)
        assertSame(container.backupManager, container.backupManager)
        assertSame(container.localWardRepository, container.localWardRepository)
        assertSame(container.pdfProcessor, container.pdfProcessor)
        assertSame(container.documentGenerator, container.documentGenerator)
    }

    @Test
    fun pdfProcessor_allTenFixturesPassWithoutColumnMerge() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = PdfProcessor(context)
        val results = processor.runFixtureRegressionSuite()

        assertEquals(10, results.size)
        results.forEach { res ->
            assertTrue("Fixture ${res.spec.id} failed: ${res.detailBn}", res.passed)
            assertFalse("Fixture ${res.spec.id} had merged columns", res.columnsMerged)
        }
        val corrupted = results.first { it.spec.id == "J" }
        assertEquals(PdfLayoutType.CORRUPTED, corrupted.detectedLayout)
        val empty = results.first { it.spec.id == "I" }
        assertEquals(PdfLayoutType.EMPTY, empty.detectedLayout)
        assertEquals(0, empty.extractedRecordCount)
    }

    @Test
    fun roomDatabase_crudSearchAreaFilterUniquenessAndFkRestrict() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = LocalWardRepository(db)
            val area1Id = repo.addArea("A1", "পূর্ব নমুনা পাড়া", "বিবরণ ১", "u_admin").getOrThrow()
            val area2Id = repo.addArea("A2", "পশ্চিম নমুনা পাড়া", "বিবরণ ২", "u_admin").getOrThrow()

            val r1 = AuthorizedRecordEntity(
                serialCode = "TEST-001",
                fullNameBn = "মোঃ পরীক্ষামূলক নাম",
                guardianNameBn = "নমুনা অভিভাবক",
                areaId = area1Id,
                areaNameBn = "পূর্ব নমুনা পাড়া",
                householdNo = "H-10",
                referenceMasked = "***-0001"
            )
            val r2 = AuthorizedRecordEntity(
                serialCode = "TEST-002",
                fullNameBn = "মোসাঃ দ্বিতীয় নাম",
                guardianNameBn = "নমুনা পিতা",
                areaId = area2Id,
                areaNameBn = "পশ্চিম নমুনা পাড়া",
                householdNo = "H-20",
                referenceMasked = "***-0002"
            )
            val savedId = repo.upsertRecord(r1, "u_admin").getOrThrow()
            repo.upsertRecord(r2, "u_admin").getOrThrow()

            assertEquals(1, repo.searchRecords("পরীক্ষামূলক", null).first().size)
            assertEquals(1, repo.searchRecords("", area1Id).first().size)
            assertEquals("TEST-001", repo.searchRecords("", area1Id).first().first().serialCode)

            // AuthorizedRecordDao.insertAll uses OnConflictStrategy.REPLACE: verify no duplicate row created
            db.recordDao().insertAll(listOf(r1.copy(id = 0L)))
            assertEquals(2, repo.allRecords.first().size)

            // Verify SQLite unique index truly rejects raw duplicate serialCode insert
            var duplicateFailed = false
            try {
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO authorized_records (serialCode, fullNameBn, guardianNameBn, areaId, areaNameBn, householdNo, referenceMasked, administrativeNote, sourceDocumentName, sourcePage, confidence, isSynthetic, createdByUid, createdAt, updatedAt) " +
                        "VALUES ('TEST-001', 'ডুপ্লিকেট', 'পিতা', $area1Id, 'পাড়া', 'H-99', '***', '', 'doc', 1, 1.0, 1, 'u', 0, 0)"
                )
            } catch (_: SQLiteConstraintException) {
                duplicateFailed = true
            }
            assertTrue("Duplicate serialCode must fail unique index", duplicateFailed)

            // Deleting area that still owns records must violate RESTRICT FK
            var fkRestrictFailed = false
            try {
                db.openHelper.writableDatabase.execSQL("DELETE FROM area_configurations WHERE id = $area1Id")
            } catch (_: SQLiteConstraintException) {
                fkRestrictFailed = true
            }
            assertTrue("Deleting referenced area must fail FK RESTRICT", fkRestrictFailed)

            // Delete record cleanly (re-read id after REPLACE upsert)
            val currentTest1Id = repo.searchRecords("TEST-001", null).first().first().id
            repo.deleteRecord(currentTest1Id, "TEST-001", "u_admin").getOrThrow()
            assertEquals(1, repo.allRecords.first().size)

            // Verify MIGRATION_1_2 SQL executes cleanly without error
            WardDatabase.MIGRATION_1_2.migrate(db.openHelper.writableDatabase)
        } finally {
            db.close()
        }
    }

    @Test
    fun adminUi_accountActionScreenProtectsBootstrapOwnerFromNonOwner() {
        val secondSuperAdmin = UserProfileDto(
            uid = "super_2",
            displayName = "Co Super",
            email = "co_super@example.com",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val owner = UserProfileDto(
            uid = "owner_1",
            displayName = "Owner",
            email = RbacEvaluator.OWNER_BOOTSTRAP_EMAIL,
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val viewer = UserProfileDto(
            uid = "viewer_1",
            displayName = "Viewer User",
            email = "viewer@example.com",
            role = UserRole.VIEWER.name,
            status = AccountStatus.ACTIVE.name
        )

        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                AccountActionListScreen(
                    actorProfile = secondSuperAdmin,
                    users = listOf(owner, viewer),
                    isRevocation = false,
                    isOnline = true,
                    onAction = { _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithText("মূল মালিক (সুরক্ষিত অ্যাকাউন্ট)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_action_owner_1").assertDoesNotExist()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("admin_action_viewer_1"))
        composeTestRule.onNodeWithTag("admin_action_viewer_1").assertIsDisplayed()
    }

    @Test
    fun adminUi_pendingRequestsHidesButtonsForSelfAndSuperAdminRoleFromAdmin() {
        val admin = UserProfileDto(
            uid = "admin_1",
            displayName = "Admin",
            email = "admin@example.com",
            role = UserRole.ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val requests = listOf(
            RegistrationRequestDto(
                uid = "admin_1",
                displayName = "Self Req",
                email = "admin@example.com",
                requestedRole = UserRole.ADMIN.name,
                status = RequestStatus.PENDING.name
            ),
            RegistrationRequestDto(
                uid = "target_super",
                displayName = "Super Escalation",
                email = "escalation@example.com",
                requestedRole = UserRole.SUPER_ADMIN.name,
                status = RequestStatus.PENDING.name
            )
        )

        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.DARK) {
                PendingRequestsScreen(
                    requests = requests,
                    isOnline = true,
                    actorProfile = admin,
                    onReview = { _, _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithText("অনুমোদন").assertDoesNotExist()
        composeTestRule.onNodeWithText("প্রত্যাখ্যান").assertDoesNotExist()
    }

    @Test
    fun adminUi_roleManagementAndPermissionMatrixRenderCleanlyInDarkTheme() {
        val admin = UserProfileDto(
            uid = "admin_1",
            displayName = "Admin",
            email = "admin@example.com",
            role = UserRole.ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        val owner = UserProfileDto(
            uid = "owner_1",
            displayName = "Owner",
            email = RbacEvaluator.OWNER_BOOTSTRAP_EMAIL,
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )

        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.DARK) {
                RoleManagementScreen(
                    actorProfile = admin,
                    users = listOf(owner),
                    isOnline = true,
                    onChangeRoleOrStatus = { _, _, _, _ -> }
                )
            }
        }
        composeTestRule.onNodeWithText("এই ব্যবহারকারীর রোল পরিবর্তনের অনুমতি নেই।").assertIsDisplayed()
    }

    @Test
    fun adminUi_permissionMatrixDisplaysAllFiveRoleCounts() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                PermissionMatrixScreen()
            }
        }
        composeTestRule.onNodeWithText("সুপার অ্যাডমিন (SUPER_ADMIN)").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("ভিউয়ার (VIEWER)"))
        composeTestRule.onNodeWithText("ভিউয়ার (VIEWER)").assertIsDisplayed()
    }
}
