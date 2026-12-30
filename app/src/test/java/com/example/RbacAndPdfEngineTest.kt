package com.example

import com.example.core.common.HashUtils
import com.example.data.pdf.PdfLayoutEngine
import com.example.domain.model.AccountStatus
import com.example.domain.model.ColumnRegion
import com.example.domain.model.Permission
import com.example.domain.model.PdfLayoutType
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole
import com.example.domain.usecase.RbacEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RbacAndPdfEngineTest {

    @Test
    fun rbac_superAdmin_hasAllPermissionsWhenActive() {
        val superAdmin = UserProfileDto(
            uid = "u_super",
            email = RbacEvaluator.OWNER_BOOTSTRAP_EMAIL,
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )
        Permission.entries.forEach { perm ->
            assertTrue(
                "SUPER_ADMIN must have $perm",
                RbacEvaluator.hasPermission(superAdmin, perm, isOnline = true)
            )
        }
    }

    @Test
    fun rbac_nonActiveStatuses_areAlwaysDenied() {
        val deniedStatuses = listOf(
            AccountStatus.PENDING,
            AccountStatus.REJECTED,
            AccountStatus.SUSPENDED,
            AccountStatus.REVOKED
        )
        deniedStatuses.forEach { status ->
            assertFalse(
                "Status $status must be denied",
                RbacEvaluator.hasPermission(UserRole.SUPER_ADMIN, status, Permission.VIEW_DASHBOARD)
            )
        }
    }

    @Test
    fun rbac_viewerCannotAccessAdminOrWriteActions() {
        val viewer = UserProfileDto(
            uid = "u_viewer",
            role = UserRole.VIEWER.name,
            status = AccountStatus.ACTIVE.name
        )
        assertTrue(RbacEvaluator.hasPermission(viewer, Permission.VIEW_DASHBOARD))
        assertTrue(RbacEvaluator.hasPermission(viewer, Permission.SEARCH_RECORDS))
        assertFalse(RbacEvaluator.hasPermission(viewer, Permission.CREATE_RECORD))
        assertFalse(RbacEvaluator.hasPermission(viewer, Permission.DELETE_RECORD))
        assertFalse(RbacEvaluator.hasPermission(viewer, Permission.IMPORT_PDF))
        assertFalse(RbacEvaluator.hasPermission(viewer, Permission.MANAGE_USERS))
        assertFalse(RbacEvaluator.hasPermission(viewer, Permission.VIEW_AUDIT_LOGS))
    }

    @Test
    fun rbac_adminCannotEscalateToSuperAdmin() {
        assertFalse(RbacEvaluator.canAssignRole(UserRole.ADMIN, UserRole.VIEWER, UserRole.SUPER_ADMIN))
        assertFalse(RbacEvaluator.canAssignRole(UserRole.ADMIN, UserRole.SUPER_ADMIN, UserRole.ADMIN))
        assertTrue(RbacEvaluator.canAssignRole(UserRole.ADMIN, UserRole.VIEWER, UserRole.MANAGER))
        assertTrue(RbacEvaluator.canAssignRole(UserRole.SUPER_ADMIN, UserRole.VIEWER, UserRole.SUPER_ADMIN))
        assertFalse(RbacEvaluator.canAssignRole(UserRole.MANAGER, UserRole.VIEWER, UserRole.ADMIN))
    }

    @Test
    fun rbac_freshOnlineAuthRequiredDeniesWhenOffline() {
        assertFalse(
            RbacEvaluator.hasPermission(
                role = UserRole.ADMIN,
                status = AccountStatus.ACTIVE,
                permission = Permission.MANAGE_USERS,
                isOnline = false,
                requiresFreshOnlineAuth = true
            )
        )
        assertTrue(
            RbacEvaluator.hasPermission(
                role = UserRole.ADMIN,
                status = AccountStatus.ACTIVE,
                permission = Permission.SEARCH_RECORDS,
                isOnline = false,
                requiresFreshOnlineAuth = false
            )
        )
    }

    @Test
    fun hashUtils_invitationCodeAndHashingWorkCorrectly() {
        val code1 = HashUtils.generateInvitationCode()
        val code2 = HashUtils.generateInvitationCode()
        assertEquals(11, code1.length) // XXXXX-XXXXX
        assertEquals('-', code1[5])
        assertNotEquals(code1, code2)

        val hashA = HashUtils.sha256Hex("  ab12c-de34f ")
        val hashB = HashUtils.sha256Hex(HashUtils.normalizeInvitationCode("ab12c de34f"))
        assertEquals(64, hashA.length)
        assertNotEquals(hashA, hashB) // hyphen preserved

        assertEquals(64, HashUtils.sha256Hex("AB12C-DE34F").length)
        assertEquals("***-****-6789", HashUtils.maskIdentifier("123456789"))
        assertEquals("****", HashUtils.maskIdentifier("123"))
        assertEquals("৬ নং ওয়ার্ড: ১২৩", HashUtils.toBengaliDigits("6 নং ওয়ার্ড: 123"))
    }

    @Test
    fun pdfLayoutEngine_separatesOneTwoAndThreeColumns() {
        listOf(
            1 to PdfLayoutType.ONE_COLUMN,
            2 to PdfLayoutType.TWO_COLUMN,
            3 to PdfLayoutType.THREE_COLUMN
        ).forEach { (cols, expectedType) ->
            val blocks = PdfLayoutEngine.buildSyntheticBlocks(columns = cols, pageNumber = 1)
            val regions = PdfLayoutEngine.detectColumns(blocks)
            assertEquals("Expected $cols columns", cols, regions.size)
            assertEquals(expectedType, PdfLayoutEngine.classifyLayout(regions))
            assertFalse(
                "Clean $cols-column fixture must not flag merged crossing",
                PdfLayoutEngine.detectMergedColumnCrossings(blocks, regions)
            )
            val drafts = PdfLayoutEngine.extractRecordDrafts(regions)
            assertEquals(cols * 2, drafts.size)
        }
    }

    @Test
    fun pdfLayoutEngine_emptyPageAndMergeDetection() {
        val emptyRegions = PdfLayoutEngine.detectColumns(emptyList())
        assertTrue(emptyRegions.isEmpty())
        assertEquals(PdfLayoutType.EMPTY, PdfLayoutEngine.classifyLayout(emptyRegions))

        val crossingBlocks = PdfLayoutEngine.buildSyntheticBlocks(
            columns = 2,
            pageNumber = 1,
            simulateMerge = true
        )
        val expectedTwoCols = listOf(
            ColumnRegion(0, 0f, 0.5f, emptyList()),
            ColumnRegion(1, 0.5f, 1.0f, emptyList())
        )
        assertTrue(
            "Crossing block across column gutter must be flagged as merged",
            PdfLayoutEngine.detectMergedColumnCrossings(crossingBlocks, expectedTwoCols)
        )
    }

    @Test
    fun pdfLayoutEngine_normalizesZeroWidthSpacesAndWhitespace() {
        val raw = "নাম:\u200B  মোঃ   রহিম\r\nপিতা:  নমুনা   অভিভাবক  "
        val normalized = PdfLayoutEngine.normalizeBengaliText(raw)
        assertEquals("নাম: মোঃ রহিম\nপিতা: নমুনা অভিভাবক", normalized)
    }
}
