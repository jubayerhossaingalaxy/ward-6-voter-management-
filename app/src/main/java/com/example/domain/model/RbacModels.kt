package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val displayNameBn: String, val rank: Int) {
    SUPER_ADMIN("সুপার অ্যাডমিন", 5),
    ADMIN("অ্যাডমিন", 4),
    MANAGER("ম্যানেজার", 3),
    DATA_ENTRY("ডেটা এন্ট্রি", 2),
    VIEWER("ভিউয়ার", 1);

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: VIEWER
    }
}

enum class AccountStatus(val displayNameBn: String) {
    ACTIVE("সক্রিয়"),
    PENDING("অনুমোদনের অপেক্ষায়"),
    REJECTED("প্রত্যাখ্যাত"),
    SUSPENDED("স্থগিত"),
    REVOKED("বাতিল");

    companion object {
        fun fromRaw(raw: String?): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class InvitationStatus(val displayNameBn: String) {
    OPEN("উন্মুক্ত"),
    REDEEMED("ব্যবহৃত"),
    REVOKED("বাতিল"),
    EXPIRED("মেয়াদোত্তীর্ণ");

    companion object {
        fun fromRaw(raw: String?): InvitationStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class RequestStatus(val displayNameBn: String) {
    PENDING("অপেক্ষমাণ"),
    APPROVED("অনুমোদিত"),
    REJECTED("প্রত্যাখ্যাত");

    companion object {
        fun fromRaw(raw: String?): RequestStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class Permission(val labelBn: String) {
    VIEW_DASHBOARD("ড্যাশবোর্ড দেখা"),
    VIEW_RECORDS("অনুমোদিত রেকর্ড দেখা"),
    SEARCH_RECORDS("রেকর্ড অনুসন্ধান"),
    MANAGE_AREAS("এলাকা ব্যবস্থাপনা"),
    CREATE_RECORD("নতুন রেকর্ড যোগ"),
    EDIT_RECORD("রেকর্ড সম্পাদনা"),
    DELETE_RECORD("রেকর্ড মুছে ফেলা"),
    IMPORT_PDF("PDF ইমপোর্ট ও প্রসেসিং"),
    REVIEW_IMPORTS("ইমপোর্ট রিভিউ ও অনুমোদন"),
    GENERATE_DOCUMENTS("ডকুমেন্ট তৈরি ও প্রিন্ট"),
    VIEW_STATISTICS("পরিসংখ্যান দেখা"),
    MANAGE_BACKUP("এনক্রিপ্টেড ব্যাকআপ ও রিস্টোর"),
    USE_AI_TOOLS("AI বিশ্লেষণ ও ব্যানার স্টুডিও"),
    VIEW_ADMIN_DASHBOARD("অ্যাডমিন ড্যাশবোর্ড দেখা"),
    MANAGE_USERS("ব্যবহারকারী ব্যবস্থাপনা"),
    MANAGE_INVITATIONS("আমন্ত্রণ কোড ব্যবস্থাপনা"),
    APPROVE_REQUESTS("নিবন্ধন আবেদন অনুমোদন"),
    ASSIGN_ROLES("রোল পরিবর্তন ও নির্ধারণ"),
    MANAGE_PERMISSIONS("অনুমতি ম্যাট্রিক্স দেখা"),
    VIEW_AUDIT_LOGS("অডিট লগ দেখা"),
    SUSPEND_USERS("অ্যাকাউন্ট স্থগিত করা"),
    REVOKE_USERS("অ্যাকাউন্ট বাতিল করা"),
    MANAGE_SETTINGS("অ্যাপ সেটিংস পরিবর্তন");
}

val ROLE_PERMISSIONS: Map<UserRole, Set<Permission>> = mapOf(
    UserRole.SUPER_ADMIN to Permission.entries.toSet(),
    UserRole.ADMIN to setOf(
        Permission.VIEW_DASHBOARD,
        Permission.VIEW_RECORDS,
        Permission.SEARCH_RECORDS,
        Permission.MANAGE_AREAS,
        Permission.CREATE_RECORD,
        Permission.EDIT_RECORD,
        Permission.IMPORT_PDF,
        Permission.REVIEW_IMPORTS,
        Permission.GENERATE_DOCUMENTS,
        Permission.VIEW_STATISTICS,
        Permission.MANAGE_BACKUP,
        Permission.USE_AI_TOOLS,
        Permission.VIEW_ADMIN_DASHBOARD,
        Permission.MANAGE_USERS,
        Permission.MANAGE_INVITATIONS,
        Permission.APPROVE_REQUESTS,
        Permission.ASSIGN_ROLES,
        Permission.MANAGE_PERMISSIONS,
        Permission.VIEW_AUDIT_LOGS,
        Permission.SUSPEND_USERS,
        Permission.MANAGE_SETTINGS
    ),
    UserRole.MANAGER to setOf(
        Permission.VIEW_DASHBOARD,
        Permission.VIEW_RECORDS,
        Permission.SEARCH_RECORDS,
        Permission.MANAGE_AREAS,
        Permission.CREATE_RECORD,
        Permission.EDIT_RECORD,
        Permission.IMPORT_PDF,
        Permission.REVIEW_IMPORTS,
        Permission.GENERATE_DOCUMENTS,
        Permission.VIEW_STATISTICS,
        Permission.USE_AI_TOOLS,
        Permission.MANAGE_SETTINGS
    ),
    UserRole.DATA_ENTRY to setOf(
        Permission.VIEW_DASHBOARD,
        Permission.VIEW_RECORDS,
        Permission.SEARCH_RECORDS,
        Permission.CREATE_RECORD,
        Permission.IMPORT_PDF,
        Permission.GENERATE_DOCUMENTS,
        Permission.USE_AI_TOOLS
    ),
    UserRole.VIEWER to setOf(
        Permission.VIEW_DASHBOARD,
        Permission.VIEW_RECORDS,
        Permission.SEARCH_RECORDS,
        Permission.VIEW_STATISTICS
    )
)

@Keep
@IgnoreExtraProperties
data class UserProfileDto(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = UserRole.VIEWER.name,
    val status: String = AccountStatus.PENDING.name,
    val invitedBy: String? = null,
    val approvedBy: String? = null,
    val permissionVersion: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val approvedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(role)
    val parsedStatus: AccountStatus get() = AccountStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class InvitationDto(
    val codeHash: String = "",
    val invitedEmail: String = "",
    val assignedRole: String = UserRole.VIEWER.name,
    val createdBy: String = "",
    val status: String = InvitationStatus.OPEN.name,
    val redeemedBy: String? = null,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(assignedRole)
    val parsedStatus: InvitationStatus get() = InvitationStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class RegistrationRequestDto(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val invitationHash: String = "",
    val requestedRole: String = UserRole.VIEWER.name,
    val status: String = RequestStatus.PENDING.name,
    val reviewedBy: String? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(requestedRole)
    val parsedStatus: RequestStatus get() = RequestStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class AuditLogDto(
    val actorUid: String = "",
    val targetUid: String = "",
    val action: String = "",
    val result: String = "SUCCESS",
    val summary: String = "",
    @ServerTimestamp val timestamp: Timestamp? = null
)
