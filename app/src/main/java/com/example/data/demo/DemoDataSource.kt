package com.example.data.demo

import com.example.domain.model.AccountStatus
import com.example.domain.model.InvitationStatus
import com.example.domain.model.RequestStatus
import com.example.domain.model.UserRole

data class DemoArea(
    val id: Long,
    val areaCode: String,
    val nameBn: String,
    val descriptionBn: String
)

data class DemoRecord(
    val id: Long,
    val referenceCode: String,
    val fullNameBn: String,
    val fatherNameBn: String,
    val motherNameBn: String,
    val areaId: Long,
    val areaNameBn: String,
    val householdNo: String,
    val addressBn: String,
    val sourceDocumentName: String,
    val confidence: Float,
    val noteBn: String = "কাল্পনিক নমুনা তথ্য — আসল কোনো ব্যক্তির রেকর্ড নয়"
)

data class DemoPdfFixture(
    val id: String,
    val titleBn: String,
    val fileName: String,
    val layoutLabelBn: String,
    val columnCount: Int,
    val pageCount: Int,
    val sizeKb: Int,
    val previewColumns: List<List<String>>,
    val noteBn: String
)

data class DemoImportJob(
    val id: Long,
    val fileName: String,
    val layoutLabelBn: String,
    val pageCount: Int,
    val columnCount: Int,
    val simulatedRecordCount: Int,
    val statusBn: String = "সিমুলেটেড সম্পন্ন (আসল ফাইল নয়)"
)

data class DemoGeneratedReport(
    val id: Long,
    val titleBn: String,
    val subtitleBn: String,
    val recordCount: Int,
    val pageCount: Int,
    val summaryBn: String
)

data class DemoAdminUser(
    val uid: String,
    val displayName: String,
    val email: String,
    val role: UserRole,
    val status: AccountStatus
)

data class DemoAdminInvitation(
    val codeHashPreview: String,
    val invitedEmail: String,
    val assignedRole: UserRole,
    val status: InvitationStatus
)

data class DemoAdminRequest(
    val id: String,
    val displayName: String,
    val email: String,
    val requestedRole: UserRole,
    val status: RequestStatus
)

data class DemoAuditEntry(
    val id: String,
    val action: String,
    val actorLabel: String,
    val summaryBn: String
)

/**
 * Purely in-memory fictional dataset for Guest Demo Mode.
 * Zero real NIDs, zero real personal records, zero Room/Firebase dependencies.
 */
object DemoDataSource {

    const val DEMO_BANNER_TEXT = "DEMO MODE — কাল্পনিক নমুনা তথ্য"

    fun initialAreas(): List<DemoArea> = listOf(
        DemoArea(1L, "DEMO-N", "উত্তর নমুনা পাড়া", "কাল্পনিক উত্তর ব্লক — ডেমো প্রদর্শন"),
        DemoArea(2L, "DEMO-S", "দক্ষিণ নমুনা পাড়া", "কাল্পনিক দক্ষিণ ব্লক — ডেমো প্রদর্শন"),
        DemoArea(3L, "DEMO-E", "পূর্ব নমুনা মহল্লা", "কাল্পনিক পূর্ব ব্লক — ডেমো প্রদর্শন"),
        DemoArea(4L, "DEMO-W", "পশ্চিম নমুনা রোড", "কাল্পনিক পশ্চিম ব্লক — ডেমো প্রদর্শন")
    )

    fun initialRecords(): List<DemoRecord> = listOf(
        DemoRecord(1L, "DEMO-REF-0001", "নমুনা সদস্য আরিফ (কাল্পনিক)", "কাল্পনিক পিতা রফিক", "কাল্পনিক মাতা সালমা", 1L, "উত্তর নমুনা পাড়া", "হোল্ডিং-D101", "রোড ১, কাল্পনিক ব্লক ক", "demo_sample_list_1.pdf", 0.98f),
        DemoRecord(2L, "DEMO-REF-0002", "নমুনা সদস্য ফারহানা (কাল্পনিক)", "কাল্পনিক পিতা জামাল", "কাল্পনিক মাতা নাসরিন", 1L, "উত্তর নমুনা পাড়া", "হোল্ডিং-D102", "রোড ২, কাল্পনিক ব্লক ক", "demo_sample_list_1.pdf", 0.96f),
        DemoRecord(3L, "DEMO-REF-0003", "নমুনা সদস্য তানভীর (কাল্পনিক)", "কাল্পনিক পিতা কামাল", "কাল্পনিক মাতা রাবেয়া", 2L, "দক্ষিণ নমুনা পাড়া", "হোল্ডিং-D201", "রোড ৩, কাল্পনিক ব্লক খ", "demo_sample_list_2.pdf", 0.95f),
        DemoRecord(4L, "DEMO-REF-0004", "নমুনা সদস্য মিতু (কাল্পনিক)", "কাল্পনিক পিতা হানিফ", "কাল্পনিক মাতা রোকেয়া", 2L, "দক্ষিণ নমুনা পাড়া", "হোল্ডিং-D204", "রোড ৪, কাল্পনিক ব্লক খ", "demo_sample_list_2.pdf", 0.94f),
        DemoRecord(5L, "DEMO-REF-0005", "নমুনা সদস্য সজীব (কাল্পনিক)", "কাল্পনিক পিতা আজিজ", "কাল্পনিক মাতা ফরিদা", 3L, "পূর্ব নমুনা মহল্লা", "হোল্ডিং-D301", "লেন ১, কাল্পনিক ব্লক গ", "demo_sample_list_3.pdf", 0.92f),
        DemoRecord(6L, "DEMO-REF-0006", "নমুনা সদস্য শিরিন (কাল্পনিক)", "কাল্পনিক পিতা মজিদ", "কাল্পনিক মাতা আয়েশা", 3L, "পূর্ব নমুনা মহল্লা", "হোল্ডিং-D305", "লেন ২, কাল্পনিক ব্লক গ", "demo_sample_list_3.pdf", 0.89f),
        DemoRecord(7L, "DEMO-REF-0007", "নমুনা সদস্য নাঈম (কাল্পনিক)", "কাল্পনিক পিতা সোহেল", "কাল্পনিক মাতা পারভীন", 4L, "পশ্চিম নমুনা রোড", "হোল্ডিং-D401", "সড়ক ৫, কাল্পনিক ব্লক ঘ", "demo_sample_list_1.pdf", 0.97f),
        DemoRecord(8L, "DEMO-REF-0008", "নমুনা সদস্য তাসনিম (কাল্পনিক)", "কাল্পনিক পিতা বশির", "কাল্পনিক মাতা লায়লা", 4L, "পশ্চিম নমুনা রোড", "হোল্ডিং-D408", "সড়ক ৬, কাল্পনিক ব্লক ঘ", "demo_sample_list_2.pdf", 0.91f),
        DemoRecord(9L, "DEMO-REF-0009", "নমুনা সদস্য ইমরান (কাল্পনিক)", "কাল্পনিক পিতা ফজলু", "কাল্পনিক মাতা শিরিন", 1L, "উত্তর নমুনা পাড়া", "হোল্ডিং-D109", "রোড ৭, কাল্পনিক ব্লক ক", "demo_sample_list_3.pdf", 0.93f),
        DemoRecord(10L, "DEMO-REF-0010", "নমুনা সদস্য রুমানা (কাল্পনিক)", "কাল্পনিক পিতা সেলিম", "কাল্পনিক মাতা কুলসুম", 2L, "দক্ষিণ নমুনা পাড়া", "হোল্ডিং-D209", "রোড ৮, কাল্পনিক ব্লক খ", "demo_sample_list_2.pdf", 0.88f)
    )

    fun pdfFixtures(): List<DemoPdfFixture> = listOf(
        DemoPdfFixture(
            id = "fx_1col",
            titleBn = "কাল্পনিক ১-কলাম তালিকা",
            fileName = "demo_1col_sample.pdf",
            layoutLabelBn = "১-কলাম (সিমুলেটেড)",
            columnCount = 1,
            pageCount = 2,
            sizeKb = 148,
            previewColumns = listOf(
                listOf("DEMO-REF-0001 | নমুনা সদস্য আরিফ", "DEMO-REF-0002 | নমুনা সদস্য ফারহানা")
            ),
            noteBn = "সিমুলেটেড প্রিভিউ — কোনো আসল PDF ফাইল পড়া বা প্রসেস করা হয়নি।"
        ),
        DemoPdfFixture(
            id = "fx_2col",
            titleBn = "কাল্পনিক ২-কলাম তালিকা",
            fileName = "demo_2col_sample.pdf",
            layoutLabelBn = "২-কলাম বিচ্ছিন্ন (সিমুলেটেড)",
            columnCount = 2,
            pageCount = 3,
            sizeKb = 284,
            previewColumns = listOf(
                listOf("DEMO-REF-0001 | আরিফ (বাম কলাম)", "DEMO-REF-0003 | তানভীর (বাম কলাম)"),
                listOf("DEMO-REF-0002 | ফারহানা (ডান কলাম)", "DEMO-REF-0004 | মিতু (ডান কলাম)")
            ),
            noteBn = "সিমুলেটেড প্রিভিউ — কলাম পৃথকীকরণ দেখানোর জন্য কাল্পনিক নমুনা।"
        ),
        DemoPdfFixture(
            id = "fx_3col",
            titleBn = "কাল্পনিক ৩-কলাম তালিকা",
            fileName = "demo_3col_sample.pdf",
            layoutLabelBn = "৩-কলাম বিচ্ছিন্ন (সিমুলেটেড)",
            columnCount = 3,
            pageCount = 4,
            sizeKb = 412,
            previewColumns = listOf(
                listOf("DEMO-REF-0001 | কলাম ১"),
                listOf("DEMO-REF-0003 | কলাম ২"),
                listOf("DEMO-REF-0005 | কলাম ৩")
            ),
            noteBn = "সিমুলেটেড প্রিভিউ — আসল PDF OCR চালানো হয়নি।"
        )
    )

    fun simulatedAdminUsers(): List<DemoAdminUser> = listOf(
        DemoAdminUser("demo_sa", "ডেমো সুপার অ্যাডমিন", "super.demo@example.invalid", UserRole.SUPER_ADMIN, AccountStatus.ACTIVE),
        DemoAdminUser("demo_ad", "ডেমো অ্যাডমিন", "admin.demo@example.invalid", UserRole.ADMIN, AccountStatus.ACTIVE),
        DemoAdminUser("demo_mg", "ডেমো ম্যানেজার", "manager.demo@example.invalid", UserRole.MANAGER, AccountStatus.ACTIVE),
        DemoAdminUser("demo_de", "ডেমো ডেটা এন্ট্রি", "entry.demo@example.invalid", UserRole.DATA_ENTRY, AccountStatus.ACTIVE),
        DemoAdminUser("demo_vw", "ডেমো ভিউয়ার", "viewer.demo@example.invalid", UserRole.VIEWER, AccountStatus.ACTIVE)
    )

    fun simulatedInvitations(): List<DemoAdminInvitation> = listOf(
        DemoAdminInvitation("sha256:9f2c…DEMO", "guest1.demo@example.invalid", UserRole.DATA_ENTRY, InvitationStatus.OPEN),
        DemoAdminInvitation("sha256:4a1b…DEMO", "guest2.demo@example.invalid", UserRole.VIEWER, InvitationStatus.REDEEMED)
    )

    fun simulatedRequests(): List<DemoAdminRequest> = listOf(
        DemoAdminRequest("req_demo_1", "কাল্পনিক আবেদনকারী ক", "applicant1.demo@example.invalid", UserRole.VIEWER, RequestStatus.PENDING),
        DemoAdminRequest("req_demo_2", "কাল্পনিক আবেদনকারী খ", "applicant2.demo@example.invalid", UserRole.DATA_ENTRY, RequestStatus.PENDING)
    )

    fun simulatedAuditLogs(): List<DemoAuditEntry> = listOf(
        DemoAuditEntry("aud_1", "SIMULATED_VIEW", "DEMO_MODE", "কাল্পনিক অডিট লগ প্রিভিউ — আসল Firestore লগ নয়"),
        DemoAuditEntry("aud_2", "DEMO_ROLE_PREVIEW", "DEMO_MODE", "সিমুলেটেড ভূমিকা প্রদর্শন চালু আছে")
    )
}
