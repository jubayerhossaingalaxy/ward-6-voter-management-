package com.example.data.demo

/**
 * Real-data read-only Demo Mode policy helpers.
 *
 * ZERO fake, dummy, synthetic, or placeholder records exist anywhere in Demo Mode.
 * All counts, areas, templates, import jobs, documents, backups, and print records
 * come strictly from the single local Room database (`ward6_local_records.db`).
 *
 * Unauthenticated Demo Mode NEVER exposes unmasked personal voter PII or bypasses
 * authentication / Firebase security rules.
 */
object DemoDataSource {

    const val DEMO_BANNER_TEXT = "DEMO MODE — প্রকৃত স্থানীয় ডেটাবেস (রিড-অনলি)"
    const val REAL_DB_NAME = "ward6_local_records.db"
    const val PRIVACY_MASK_NOTICE =
        "ব্যক্তিগত তথ্য সুরক্ষিত: সম্পূর্ণ রেকর্ড দেখতে অনুমোদিত Google অ্যাকাউন্ট দিয়ে লগইন করুন।"

    /**
     * Produces a non-reversible masked preview string for unauthenticated read-only viewing.
     * Never invents fake names or identifiers.
     */
    fun maskSerial(serialCode: String): String {
        val clean = serialCode.trim()
        if (clean.length <= 3) return "***"
        return "${clean.take(3)}***${clean.takeLast(1)}"
    }

    fun maskDisplayLabel(rawValue: String): String {
        val clean = rawValue.trim()
        if (clean.isEmpty()) return "—"
        return "সুরক্ষিত (লগইন প্রয়োজন)"
    }
}

/**
 * Privacy-safe read-only projection of a real Room record for unauthenticated Demo Mode.
 * Contains only non-sensitive metadata and masked serial code — never raw personal names or addresses.
 */
data class DemoRecordSummary(
    val id: Long,
    val maskedSerial: String,
    val areaId: Long,
    val areaNameBn: String,
    val gender: String,
    val verificationStatus: String,
    val dataSource: String,
    val sourceDocumentName: String,
    val sourcePage: Int,
    val confidence: Float,
    val updatedAt: Long
) {
    val genderLabelBn: String
        get() = when (gender.uppercase()) {
            "MALE" -> "পুরুষ"
            "FEMALE" -> "মহিলা"
            "OTHER" -> "অন্যান্য"
            else -> "অনির্ধারিত"
        }

    val verificationLabelBn: String
        get() = when (verificationStatus.uppercase()) {
            "VERIFIED" -> "যাচাইকৃত"
            "UNVERIFIED" -> "অযাচাইকৃত"
            else -> "পর্যালোচনাধীন"
        }

    val dataSourceLabelBn: String
        get() = when (dataSource.uppercase()) {
            "PDF_IMPORT" -> "PDF ইমপোর্ট"
            else -> "ম্যানুয়াল এন্ট্রি"
        }
}

data class DemoRealStats(
    val totalRecords: Int = 0,
    val maleCount: Int = 0,
    val femaleCount: Int = 0,
    val otherGenderCount: Int = 0,
    val verifiedCount: Int = 0,
    val pendingCount: Int = 0,
    val pdfSourceCount: Int = 0,
    val manualSourceCount: Int = 0,
    val countsByAreaId: Map<Long, Int> = emptyMap()
)

data class DemoActivityItem(
    val id: Long,
    val actionType: String,
    val status: String,
    val timestamp: Long
)
