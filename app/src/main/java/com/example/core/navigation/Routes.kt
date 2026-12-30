package com.example.core.navigation

import com.example.domain.model.Permission

/**
 * Full route inventory mapping all 40 enterprise screens + Gemini Intelligence Studio.
 * Route-level RBAC permission guards prevent unauthorized access by deep link or route ID.
 */
enum class AppRoute(
    val route: String,
    val titleBn: String,
    val requiredPermission: Permission? = null,
    val requiresOnline: Boolean = false
) {
    // Authentication (01-11)
    SPLASH("splash", "স্প্ল্যাশ স্ক্রিন"),
    ONBOARDING("onboarding", "পরিচিতি"),
    LOGIN("login", "লগইন"),
    EMAIL_VERIFY("email_verify", "ইমেইল যাচাই"),
    FORGOT_PASSWORD("forgot_password", "অ্যাকাউন্ট সহায়তা"),
    INVITATION_CODE("invitation_code", "আমন্ত্রণ কোড"),
    REGISTRATION("registration", "নিবন্ধন আবেদন"),
    PENDING_APPROVAL("pending_approval", "অনুমোদনের অপেক্ষায়"),
    REJECTED_ACCOUNT("rejected_account", "প্রত্যাখ্যাত অ্যাকাউন্ট"),
    SUSPENDED_ACCOUNT("suspended_account", "স্থগিত অ্যাকাউন্ট"),
    SESSION_EXPIRED("session_expired", "সেশন মেয়াদোত্তীর্ণ"),

    // Main App (12-30)
    HOME_DASHBOARD("home_dashboard", "ড্যাশবোর্ড", Permission.VIEW_DASHBOARD),
    AREA_SELECTION("area_selection", "এলাকা নির্বাচন", Permission.VIEW_RECORDS),
    RECORD_SEARCH("record_search", "অনুসন্ধান", Permission.SEARCH_RECORDS),
    RECORD_DETAILS("record_details/{recordId}", "রেকর্ড বিবরণ", Permission.VIEW_RECORDS),
    RECORD_MANAGEMENT("record_management", "রেকর্ড ব্যবস্থাপনা", Permission.CREATE_RECORD),
    PDF_IMPORT("pdf_import", "PDF ইমপোর্ট", Permission.IMPORT_PDF),
    PDF_PROCESSING("pdf_processing", "PDF প্রসেসিং", Permission.IMPORT_PDF),
    PDF_PREVIEW("pdf_preview", "PDF প্রিভিউ", Permission.IMPORT_PDF),
    IMPORT_REVIEW("import_review", "ইমপোর্ট রিভিউ", Permission.REVIEW_IMPORTS),
    IMPORT_HISTORY("import_history", "ইমপোর্ট ইতিহাস", Permission.IMPORT_PDF),
    PDF_VIEWER("pdf_viewer", "PDF ভিউয়ার", Permission.VIEW_RECORDS),
    DOCUMENT_GENERATOR("document_generator", "ডকুমেন্ট জেনারেটর", Permission.GENERATE_DOCUMENTS),
    DESIGN_STUDIO("design_studio", "কাস্টম ডিজাইন স্টুডিও", Permission.GENERATE_DOCUMENTS),
    CANDIDATE_PROFILES("candidate_profiles", "প্রার্থী তথ্য প্রোফাইল", Permission.GENERATE_DOCUMENTS),
    UNIVERSAL_PRINT_HUB("universal_print_hub", "ইউনিভার্সাল প্রিন্ট হাব", Permission.GENERATE_DOCUMENTS),
    STATISTICS("statistics", "পরিসংখ্যান", Permission.VIEW_STATISTICS),
    BACKUP("backup", "এনক্রিপ্টেড ব্যাকআপ", Permission.MANAGE_BACKUP),
    RESTORE("restore", "রিস্টোর", Permission.MANAGE_BACKUP),
    AI_ASSISTANT("ai_assistant", "AI বুদ্ধিমত্তা ও ব্যানার", Permission.USE_AI_TOOLS, requiresOnline = true),
    SETTINGS("settings", "সেটিংস"),
    ABOUT("about", "অ্যাপ সম্পর্কে"),
    PRIVACY("privacy", "গোপনীয়তা ও নিরাপত্তা"),

    // Administration (31-40)
    ADMIN_DASHBOARD("admin_dashboard", "অ্যাডমিন ড্যাশবোর্ড", Permission.VIEW_ADMIN_DASHBOARD),
    USER_MANAGEMENT("user_management", "ব্যবহারকারী ব্যবস্থাপনা", Permission.MANAGE_USERS, requiresOnline = true),
    INVITATION_MANAGEMENT("invitation_management", "আমন্ত্রণ ব্যবস্থাপনা", Permission.MANAGE_INVITATIONS, requiresOnline = true),
    PENDING_REQUESTS("pending_requests", "অপেক্ষমাণ আবেদন", Permission.APPROVE_REQUESTS, requiresOnline = true),
    USER_PROFILE_ADMIN("user_profile_admin/{uid}", "ব্যবহারকারী প্রোফাইল", Permission.MANAGE_USERS, requiresOnline = true),
    ROLE_MANAGEMENT("role_management", "রোল ব্যবস্থাপনা", Permission.ASSIGN_ROLES, requiresOnline = true),
    PERMISSION_MANAGEMENT("permission_management", "অনুমতি ম্যাট্রিক্স", Permission.MANAGE_PERMISSIONS),
    AUDIT_LOG("audit_log", "অডিট লগ", Permission.VIEW_AUDIT_LOGS, requiresOnline = true),
    ACCOUNT_SUSPENSION("account_suspension", "অ্যাকাউন্ট স্থগিত", Permission.SUSPEND_USERS, requiresOnline = true),
    ACCOUNT_REVOCATION("account_revocation", "অ্যাকাউন্ট বাতিল", Permission.REVOKE_USERS, requiresOnline = true);

    companion object {
        fun recordDetailsRoute(recordId: Long) = "record_details/$recordId"
        fun userProfileAdminRoute(uid: String) = "user_profile_admin/$uid"
    }
}
