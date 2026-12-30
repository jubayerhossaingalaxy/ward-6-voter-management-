package com.example.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "local_profiles")
data class LocalProfileEntity(
    @PrimaryKey val uid: String,
    val displayName: String,
    val email: String,
    val role: String,
    val status: String,
    val permissionVersion: Long,
    val lastVerifiedAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "area_configurations",
    indices = [Index(value = ["areaCode"], unique = true)]
)
data class AreaConfigurationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val areaCode: String,
    val nameBn: String,
    val wardNo: String = "৬ নং ওয়ার্ড",
    val descriptionBn: String = "",
    val recordCountCached: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
    val parentAreaCode: String? = null,
    val isMainArea: Boolean = false
)

@Entity(
    tableName = "authorized_records",
    foreignKeys = [
        ForeignKey(
            entity = AreaConfigurationEntity::class,
            parentColumns = ["id"],
            childColumns = ["areaId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["serialCode"], unique = true),
        Index(value = ["areaId"]),
        Index(value = ["fullNameBn"]),
        Index(value = ["householdNo"]),
        Index(value = ["fatherNameBn"]),
        Index(value = ["motherNameBn"]),
        Index(value = ["gender"]),
        Index(value = ["addressBn"])
    ]
)
data class AuthorizedRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serialCode: String,
    val fullNameBn: String,
    val guardianNameBn: String,
    val areaId: Long,
    val areaNameBn: String,
    val householdNo: String,
    val referenceMasked: String,
    val administrativeNote: String = "",
    val sourceDocumentName: String = "অনুমোদিত উৎস নথি",
    val sourcePage: Int = 1,
    val confidence: Float = 1.0f,
    val isSynthetic: Boolean = false,
    val createdByUid: String = "local",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val fatherNameBn: String = "",
    val motherNameBn: String = "",
    val addressBn: String = "",
    val wardNumber: String = "৬ নং ওয়ার্ড",
    val gender: String = "UNKNOWN", // MALE, FEMALE, OTHER, UNKNOWN
    val pollingCentreName: String = "",
    val verificationStatus: String = "PENDING_REVIEW", // VERIFIED, PENDING_REVIEW, UNVERIFIED
    val dataSource: String = "MANUAL_ENTRY", // PDF_IMPORT, MANUAL_ENTRY
    val importDate: Long = 0L
)

@Entity(
    tableName = "document_metadata",
    indices = [Index(value = ["fileName"], unique = false), Index(value = ["createdAt"])]
)
data class DocumentMetadataEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val titleBn: String,
    val fileName: String,
    val localPath: String,
    val docType: String, // GENERATED_A4, IMPORTED_PDF
    val pageCount: Int,
    val recordCount: Int,
    val fileSizeBytes: Long,
    val sha256Checksum: String,
    val createdByUid: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "import_jobs",
    indices = [Index(value = ["status"]), Index(value = ["startedAt"])]
)
data class ImportJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceFileName: String,
    val sourceUriString: String,
    val totalPages: Int,
    val processedPages: Int,
    val detectedLayout: String,
    val detectedColumns: Int,
    val extractedRecordsCount: Int,
    val issuesCount: Int,
    val status: String, // QUEUED, PROCESSING, REVIEW_REQUIRED, COMPLETED, FAILED, CANCELLED
    val progressPercent: Int,
    val avgConfidence: Float,
    val errorMessage: String? = null,
    val startedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Entity(
    tableName = "import_page_results",
    foreignKeys = [
        ForeignKey(
            entity = ImportJobEntity::class,
            parentColumns = ["id"],
            childColumns = ["jobId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["jobId", "pageNumber"], unique = true)]
)
data class ImportPageResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jobId: Long,
    val pageNumber: Int,
    val widthPx: Int,
    val heightPx: Int,
    val rotationDegrees: Int,
    val detectedLayout: String,
    val detectedColumns: Int,
    val sourceMode: String,
    val confidence: Float,
    val extractedCount: Int,
    val columnsMergedDetected: Boolean,
    val previewJson: String
)

@Entity(
    tableName = "import_issues",
    foreignKeys = [
        ForeignKey(
            entity = ImportJobEntity::class,
            parentColumns = ["id"],
            childColumns = ["jobId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["jobId"])]
)
data class ImportIssueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jobId: Long,
    val pageNumber: Int,
    val severity: String, // INFO, WARNING, ERROR
    val messageBn: String,
    val resolved: Boolean = false
)

@Entity(
    tableName = "local_activity_logs",
    indices = [Index(value = ["timestamp"])]
)
data class LocalActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actorUid: String,
    val actionType: String,
    val descriptionBn: String,
    val status: String, // SUCCESS, WARNING, ERROR
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "backup_metadata",
    indices = [Index(value = ["createdAt"])]
)
data class BackupMetadataEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val localPath: String,
    val formatVersion: Int,
    val recordCount: Int,
    val sizeBytes: Long,
    val sha256Checksum: String,
    val encryptionAlgo: String = "AES-256-GCM",
    val isSafetyBackup: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_preferences")
data class AppPreferenceEntity(
    @PrimaryKey val prefKey: String,
    val prefValue: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "printer_profiles",
    indices = [
        Index(value = ["deviceIdentifier"], unique = true),
        Index(value = ["transport"])
    ]
)
data class PrinterProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val brand: String,
    val model: String,
    val deviceIdentifier: String,
    val maskedIdentifier: String,
    val transport: String,
    val protocol: String,
    val driverId: String,
    val driverVersion: String,
    val paperWidthMm: Int,
    val printableWidthPx: Int,
    val dpi: Int,
    val supportedCommandsJson: String,
    val supportsImageRaster: Boolean,
    val bengaliRenderingMode: String,
    val verificationStatus: String,
    val isDefault: Boolean = false,
    val lastSuccessfulTestAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "print_history",
    indices = [Index(value = ["createdAt"]), Index(value = ["status"])]
)
data class PrintHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jobId: String,
    val documentLabel: String,
    val documentType: String,
    val pageCount: Int,
    val printerDisplayName: String,
    val transport: String,
    val protocol: String,
    val driverId: String,
    val routeUsed: String,
    val status: String,
    val diagnosticCode: String? = null,
    val messageBn: String = "",
    val actorUid: String = "local",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["timestamp"])]
)
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val queryText: String,
    val searchField: String, // ALL, NAME, FATHER, MOTHER, ADDRESS, AREA, REFERENCE
    val areaNameFilter: String = "",
    val genderFilter: String = "ALL", // ALL, MALE, FEMALE
    val resultCount: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "document_templates",
    indices = [Index(value = ["updatedAt"]), Index(value = ["templateType"])]
)
data class DocumentTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val titleBn: String,
    val templateType: String, // NEUTRAL_SLIP, ADMIN_NOTICE, CANDIDATE_PROFILE, CUSTOM
    val pageSize: String = "A4", // A4, A5, A6, CUSTOM
    val customWidthMm: Int = 210,
    val customHeightMm: Int = 297,
    val orientation: String = "PORTRAIT", // PORTRAIT, LANDSCAPE
    val marginDp: Int = 24,
    val backgroundHex: String = "FFFFFF",
    val borderEnabled: Boolean = true,
    val headerTextBn: String = "",
    val footerTextBn: String = "",
    val logoLocalPath: String = "",
    val elementsJson: String = "[]",
    val createdByUid: String = "local",
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Strictly separate public Candidate Information Profile.
 * Never combined with personal voter records or search filters.
 */
@Entity(
    tableName = "candidate_profiles",
    indices = [Index(value = ["updatedAt"])]
)
data class CandidateProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val candidateNameBn: String,
    val photoLocalPath: String = "",
    val partyNameBn: String = "",
    val partyLogoLocalPath: String = "",
    val electionSymbolBn: String = "",
    val electionNameBn: String = "",
    val constituencyBn: String = "",
    val positionBn: String = "",
    val biographyBn: String = "",
    val verifiedPublicInfoBn: String = "",
    val sourceReference: String = "",
    val createdByUid: String = "local",
    val updatedAt: Long = System.currentTimeMillis()
)


