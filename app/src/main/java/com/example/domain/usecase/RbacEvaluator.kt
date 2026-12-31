package com.example.domain.usecase

import com.example.domain.model.AccountStatus
import com.example.domain.model.Permission
import com.example.domain.model.ROLE_PERMISSIONS
import com.example.domain.model.RegistrationRequestDto
import com.example.domain.model.RequestStatus
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole

/**
 * Central default-deny RBAC evaluator for route-level and action-level guards.
 */
object RbacEvaluator {
    const val OWNER_BOOTSTRAP_EMAIL = "jubayerhossaingalaxy@gmail.com"

    fun hasPermission(
        role: UserRole?,
        status: AccountStatus?,
        permission: Permission,
        isOnline: Boolean = true,
        requiresFreshOnlineAuth: Boolean = false
    ): Boolean {
        if (role == null || status != AccountStatus.ACTIVE) return false
        if (requiresFreshOnlineAuth && !isOnline) return false
        return ROLE_PERMISSIONS[role]?.contains(permission) == true
    }

    fun hasPermission(
        profile: UserProfileDto?,
        permission: Permission,
        isOnline: Boolean = true,
        requiresFreshOnlineAuth: Boolean = false
    ): Boolean {
        if (profile == null) return false
        return hasPermission(
            role = profile.parsedRole,
            status = profile.parsedStatus,
            permission = permission,
            isOnline = isOnline,
            requiresFreshOnlineAuth = requiresFreshOnlineAuth
        )
    }

    fun isOwnerEmail(email: String?): Boolean {
        return email?.trim()?.lowercase() == OWNER_BOOTSTRAP_EMAIL
    }

    fun canAssignRole(actorRole: UserRole?, targetCurrentRole: UserRole?, newRole: UserRole): Boolean {
        if (actorRole == null) return false
        return when (actorRole) {
            UserRole.SUPER_ADMIN -> true
            UserRole.ADMIN -> {
                targetCurrentRole != UserRole.SUPER_ADMIN && newRole != UserRole.SUPER_ADMIN
            }
            else -> false
        }
    }

    fun canModifyUser(
        actor: UserProfileDto?,
        target: UserProfileDto,
        newRole: UserRole = target.parsedRole,
        newStatus: AccountStatus = target.parsedStatus,
        isOnline: Boolean = true
    ): Boolean {
        if (actor == null || !isOnline || actor.parsedStatus != AccountStatus.ACTIVE) return false
        if (actor.uid == target.uid) return false
        if (isOwnerEmail(target.email) && !isOwnerEmail(actor.email)) return false
        val requiredPerm = when {
            newStatus == AccountStatus.REVOKED && newStatus != target.parsedStatus -> Permission.REVOKE_USERS
            newStatus == AccountStatus.SUSPENDED && newStatus != target.parsedStatus -> Permission.SUSPEND_USERS
            newStatus == AccountStatus.ACTIVE && newStatus != target.parsedStatus -> Permission.SUSPEND_USERS
            newRole != target.parsedRole -> Permission.ASSIGN_ROLES
            else -> Permission.MANAGE_USERS
        }
        if (!hasPermission(actor, requiredPerm, isOnline = isOnline, requiresFreshOnlineAuth = true)) return false
        return canAssignRole(actor.parsedRole, target.parsedRole, newRole)
    }

    fun canReviewRequest(
        actor: UserProfileDto?,
        targetUid: String,
        requestedRole: UserRole,
        isOnline: Boolean = true
    ): Boolean {
        if (actor == null || !isOnline || actor.parsedStatus != AccountStatus.ACTIVE) return false
        if (actor.uid == targetUid) return false
        if (!hasPermission(actor, Permission.APPROVE_REQUESTS, isOnline = isOnline, requiresFreshOnlineAuth = true)) return false
        return canAssignRole(actor.parsedRole, null, requestedRole)
    }

    /**
     * LC-07 re-invitation guard: `registrationRequests` are keyed by `uid`, so a REJECTED request
     * must be purged before the same Google account can redeem a brand-new invitation code.
     * Mirrors `firestore.rules` (`isActiveSuperAdmin()` delete): only an online, active
     * SUPER_ADMIN holding REVOKE_USERS may delete someone else's REJECTED request.
     * PENDING or APPROVED requests are never deletable from the client.
     */
    fun canDeleteRegistrationRequest(
        actor: UserProfileDto?,
        request: RegistrationRequestDto,
        isOnline: Boolean = true
    ): Boolean {
        if (actor == null || !isOnline || actor.parsedStatus != AccountStatus.ACTIVE) return false
        if (actor.uid == request.uid) return false
        if (request.parsedStatus != RequestStatus.REJECTED) return false
        return hasPermission(actor, Permission.REVOKE_USERS, isOnline = isOnline, requiresFreshOnlineAuth = true)
    }

    fun isOnlineAdminAction(permission: Permission): Boolean {
        return permission in setOf(
            Permission.MANAGE_USERS,
            Permission.MANAGE_INVITATIONS,
            Permission.APPROVE_REQUESTS,
            Permission.ASSIGN_ROLES,
            Permission.SUSPEND_USERS,
            Permission.REVOKE_USERS,
            Permission.VIEW_AUDIT_LOGS
        )
    }

    fun getPermissionsForRole(role: UserRole): Set<Permission> {
        return ROLE_PERMISSIONS[role].orEmpty()
    }
}
