package com.example

import com.example.domain.model.AccountStatus
import com.example.domain.model.Permission
import com.example.domain.model.UserRole
import com.example.domain.usecase.OfflineProfilePolicy
import com.example.domain.usecase.RbacEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Exhaustive cross-check of the 5-role RBAC matrix, account statuses, offline session policy,
 * and static alignment with firestore.rules.
 */
class AuthAndRoleMatrixTest {

    @Test
    fun nonActiveStatuses_denyEveryPermissionForAllFiveRoles() {
        val inactive = listOf(AccountStatus.PENDING, AccountStatus.SUSPENDED, AccountStatus.REVOKED, AccountStatus.REJECTED)
        for (role in UserRole.entries) {
            for (status in inactive) {
                for (perm in Permission.entries) {
                    assertFalse(
                        "Role=$role Status=$status must be denied $perm",
                        RbacEvaluator.hasPermission(role, status, perm, isOnline = true)
                    )
                }
            }
        }
    }

    @Test
    fun onlineAdminPermissions_areDeniedWhenOfflineAcrossAllRoles() {
        for (role in UserRole.entries) {
            for (perm in Permission.entries) {
                if (RbacEvaluator.isOnlineAdminAction(perm)) {
                    assertFalse(
                        "Online admin permission $perm must fail offline for $role",
                        RbacEvaluator.hasPermission(role, AccountStatus.ACTIVE, perm, isOnline = false, requiresFreshOnlineAuth = true)
                    )
                }
            }
        }
    }

    @Test
    fun roleHierarchy_matchesExpectedStrictCapabilities() {
        // VIEWER cannot mutate records, import PDFs, backup/restore, or manage users
        assertFalse(RbacEvaluator.hasPermission(UserRole.VIEWER, AccountStatus.ACTIVE, Permission.CREATE_RECORD))
        assertFalse(RbacEvaluator.hasPermission(UserRole.VIEWER, AccountStatus.ACTIVE, Permission.IMPORT_PDF))
        assertFalse(RbacEvaluator.hasPermission(UserRole.VIEWER, AccountStatus.ACTIVE, Permission.MANAGE_USERS))

        // DATA_ENTRY cannot delete records, manage backup/restore, or manage users
        assertTrue(RbacEvaluator.hasPermission(UserRole.DATA_ENTRY, AccountStatus.ACTIVE, Permission.CREATE_RECORD))
        assertFalse(RbacEvaluator.hasPermission(UserRole.DATA_ENTRY, AccountStatus.ACTIVE, Permission.DELETE_RECORD))
        assertFalse(RbacEvaluator.hasPermission(UserRole.DATA_ENTRY, AccountStatus.ACTIVE, Permission.MANAGE_BACKUP))
        assertFalse(RbacEvaluator.hasPermission(UserRole.DATA_ENTRY, AccountStatus.ACTIVE, Permission.MANAGE_USERS))

        // MANAGER cannot assign roles or revoke users
        assertFalse(RbacEvaluator.canAssignRole(UserRole.MANAGER, UserRole.VIEWER, UserRole.DATA_ENTRY))

        // ADMIN can assign non-SUPER_ADMIN roles only
        assertTrue(RbacEvaluator.canAssignRole(UserRole.ADMIN, UserRole.VIEWER, UserRole.MANAGER))
        assertFalse(RbacEvaluator.canAssignRole(UserRole.ADMIN, UserRole.VIEWER, UserRole.SUPER_ADMIN))
        assertFalse(RbacEvaluator.canAssignRole(UserRole.ADMIN, UserRole.SUPER_ADMIN, UserRole.VIEWER))

        // SUPER_ADMIN can assign all roles
        for (target in UserRole.entries) {
            assertTrue(RbacEvaluator.canAssignRole(UserRole.SUPER_ADMIN, UserRole.VIEWER, target))
        }
    }

    @Test
    fun firestoreRules_alignWithKotlinRolesAndOwnerBootstrapEmail() {
        val candidates = listOf(File("../firestore.rules"), File("firestore.rules"))
        val rulesFile = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate firestore.rules from ${File(".").absolutePath}")
        val rulesText = rulesFile.readText(Charsets.UTF_8)

        for (role in UserRole.entries) {
            assertTrue(
                "firestore.rules must explicitly reference role ${role.name}",
                rulesText.contains(role.name)
            )
        }
        assertTrue(
            "firestore.rules must match RbacEvaluator.OWNER_BOOTSTRAP_EMAIL",
            rulesText.contains(RbacEvaluator.OWNER_BOOTSTRAP_EMAIL)
        )
        assertTrue(
            "firestore.rules must retain default-deny catch-all",
            rulesText.contains("allow read, write: if false;")
        )
    }

    @Test
    fun offlineProfilePolicy_enforcesGraceWindowAndRejectsFutureTimestamps() {
        val now = 1_800_000_000_000L
        val maxAge = OfflineProfilePolicy.OFFLINE_GRACE_WINDOW_MS

        assertEquals(maxAge, 7L * 24L * 60L * 60L * 1000L)
        assertTrue(OfflineProfilePolicy.canUseCachedProfileOffline(lastVerifiedAt = now - maxAge, now = now))
        assertFalse(OfflineProfilePolicy.canUseCachedProfileOffline(lastVerifiedAt = now - maxAge - 1L, now = now))
        assertFalse(OfflineProfilePolicy.canUseCachedProfileOffline(lastVerifiedAt = now + 10_000L, now = now))
        assertFalse(OfflineProfilePolicy.canUseCachedProfileOffline(lastVerifiedAt = 0L, now = now))
        assertFalse(OfflineProfilePolicy.canUseCachedProfileOffline(lastVerifiedAt = null, now = now))
    }
}
