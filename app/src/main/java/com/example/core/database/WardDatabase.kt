package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LocalProfileEntity::class,
        AreaConfigurationEntity::class,
        AuthorizedRecordEntity::class,
        DocumentMetadataEntity::class,
        ImportJobEntity::class,
        ImportPageResultEntity::class,
        ImportIssueEntity::class,
        LocalActivityLogEntity::class,
        BackupMetadataEntity::class,
        AppPreferenceEntity::class,
        PrinterProfileEntity::class,
        PrintHistoryEntity::class,
        SearchHistoryEntity::class,
        DocumentTemplateEntity::class,
        CandidateProfileEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class WardDatabase : RoomDatabase() {
    abstract fun localProfileDao(): LocalProfileDao
    abstract fun areaDao(): AreaDao
    abstract fun recordDao(): AuthorizedRecordDao
    abstract fun documentDao(): DocumentDao
    abstract fun importDao(): ImportDao
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun backupDao(): BackupDao
    abstract fun preferenceDao(): AppPreferenceDao
    abstract fun printerProfileDao(): PrinterProfileDao
    abstract fun printHistoryDao(): PrintHistoryDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun documentTemplateDao(): DocumentTemplateDao
    abstract fun candidateProfileDao(): CandidateProfileDao

    companion object {
        const val DATABASE_NAME = "ward6_local_records.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS index_authorized_records_sourcePage")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `printer_profiles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `brand` TEXT NOT NULL,
                        `model` TEXT NOT NULL,
                        `deviceIdentifier` TEXT NOT NULL,
                        `maskedIdentifier` TEXT NOT NULL,
                        `transport` TEXT NOT NULL,
                        `protocol` TEXT NOT NULL,
                        `driverId` TEXT NOT NULL,
                        `driverVersion` TEXT NOT NULL,
                        `paperWidthMm` INTEGER NOT NULL,
                        `printableWidthPx` INTEGER NOT NULL,
                        `dpi` INTEGER NOT NULL,
                        `supportedCommandsJson` TEXT NOT NULL,
                        `supportsImageRaster` INTEGER NOT NULL,
                        `bengaliRenderingMode` TEXT NOT NULL,
                        `verificationStatus` TEXT NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `lastSuccessfulTestAt` INTEGER,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_printer_profiles_deviceIdentifier` ON `printer_profiles` (`deviceIdentifier`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_printer_profiles_transport` ON `printer_profiles` (`transport`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `print_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `jobId` TEXT NOT NULL,
                        `documentLabel` TEXT NOT NULL,
                        `documentType` TEXT NOT NULL,
                        `pageCount` INTEGER NOT NULL,
                        `printerDisplayName` TEXT NOT NULL,
                        `transport` TEXT NOT NULL,
                        `protocol` TEXT NOT NULL,
                        `driverId` TEXT NOT NULL,
                        `routeUsed` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `diagnosticCode` TEXT,
                        `messageBn` TEXT NOT NULL,
                        `actorUid` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_print_history_createdAt` ON `print_history` (`createdAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_print_history_status` ON `print_history` (`status`)"
                )
            }
        }

        /**
         * Recreates area_configurations and authorized_records without SQLite DEFAULT clauses
         * so Room's strict TableInfo schema validator sees defaultValue='undefined' matching Entities.kt.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1) Copy authorized_records into new table first (before touching parent area_configurations)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `authorized_records_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `serialCode` TEXT NOT NULL,
                        `fullNameBn` TEXT NOT NULL,
                        `guardianNameBn` TEXT NOT NULL,
                        `areaId` INTEGER NOT NULL,
                        `areaNameBn` TEXT NOT NULL,
                        `householdNo` TEXT NOT NULL,
                        `referenceMasked` TEXT NOT NULL,
                        `administrativeNote` TEXT NOT NULL,
                        `sourceDocumentName` TEXT NOT NULL,
                        `sourcePage` INTEGER NOT NULL,
                        `confidence` REAL NOT NULL,
                        `isSynthetic` INTEGER NOT NULL,
                        `createdByUid` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `fatherNameBn` TEXT NOT NULL,
                        `motherNameBn` TEXT NOT NULL,
                        `addressBn` TEXT NOT NULL,
                        `wardNumber` TEXT NOT NULL,
                        `gender` TEXT NOT NULL,
                        `pollingCentreName` TEXT NOT NULL,
                        `verificationStatus` TEXT NOT NULL,
                        `dataSource` TEXT NOT NULL,
                        `importDate` INTEGER NOT NULL,
                        FOREIGN KEY(`areaId`) REFERENCES `area_configurations`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `authorized_records_new` (
                        `id`, `serialCode`, `fullNameBn`, `guardianNameBn`, `areaId`, `areaNameBn`,
                        `householdNo`, `referenceMasked`, `administrativeNote`, `sourceDocumentName`,
                        `sourcePage`, `confidence`, `isSynthetic`, `createdByUid`, `createdAt`, `updatedAt`,
                        `fatherNameBn`, `motherNameBn`, `addressBn`, `wardNumber`, `gender`,
                        `pollingCentreName`, `verificationStatus`, `dataSource`, `importDate`
                    )
                    SELECT
                        `id`, `serialCode`, `fullNameBn`, `guardianNameBn`, `areaId`, `areaNameBn`,
                        `householdNo`, `referenceMasked`, `administrativeNote`, `sourceDocumentName`,
                        `sourcePage`, `confidence`, `isSynthetic`, `createdByUid`, `createdAt`, `updatedAt`,
                        `guardianNameBn`, '', `householdNo`, '৬ নং ওয়ার্ড', 'UNKNOWN',
                        '', 'PENDING_REVIEW', 'MANUAL_ENTRY', 0
                    FROM `authorized_records`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `authorized_records`")

                // 2) Recreate area_configurations with parentAreaCode and isMainArea
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `area_configurations_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `areaCode` TEXT NOT NULL,
                        `nameBn` TEXT NOT NULL,
                        `wardNo` TEXT NOT NULL,
                        `descriptionBn` TEXT NOT NULL,
                        `recordCountCached` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `parentAreaCode` TEXT,
                        `isMainArea` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `area_configurations_new` (
                        `id`, `areaCode`, `nameBn`, `wardNo`, `descriptionBn`,
                        `recordCountCached`, `updatedAt`, `parentAreaCode`, `isMainArea`
                    )
                    SELECT
                        `id`, `areaCode`, `nameBn`, `wardNo`, `descriptionBn`,
                        `recordCountCached`, `updatedAt`,
                        CASE WHEN `areaCode` = 'W6' THEN NULL ELSE 'W6' END,
                        CASE WHEN `areaCode` = 'W6' THEN 1 ELSE 0 END
                    FROM `area_configurations`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `area_configurations`")
                db.execSQL("ALTER TABLE `area_configurations_new` RENAME TO `area_configurations`")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_area_configurations_areaCode` ON `area_configurations` (`areaCode`)"
                )

                // 3) Rename authorized_records_new -> authorized_records & recreate exact indices
                db.execSQL("ALTER TABLE `authorized_records_new` RENAME TO `authorized_records`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_authorized_records_serialCode` ON `authorized_records` (`serialCode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_areaId` ON `authorized_records` (`areaId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_fullNameBn` ON `authorized_records` (`fullNameBn`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_householdNo` ON `authorized_records` (`householdNo`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_fatherNameBn` ON `authorized_records` (`fatherNameBn`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_motherNameBn` ON `authorized_records` (`motherNameBn`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_gender` ON `authorized_records` (`gender`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_addressBn` ON `authorized_records` (`addressBn`)")

                // 4) New tables: search_history, document_templates, candidate_profiles
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `search_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `queryText` TEXT NOT NULL,
                        `searchField` TEXT NOT NULL,
                        `areaNameFilter` TEXT NOT NULL,
                        `genderFilter` TEXT NOT NULL,
                        `resultCount` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_timestamp` ON `search_history` (`timestamp`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `document_templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `titleBn` TEXT NOT NULL,
                        `templateType` TEXT NOT NULL,
                        `pageSize` TEXT NOT NULL,
                        `customWidthMm` INTEGER NOT NULL,
                        `customHeightMm` INTEGER NOT NULL,
                        `orientation` TEXT NOT NULL,
                        `marginDp` INTEGER NOT NULL,
                        `backgroundHex` TEXT NOT NULL,
                        `borderEnabled` INTEGER NOT NULL,
                        `headerTextBn` TEXT NOT NULL,
                        `footerTextBn` TEXT NOT NULL,
                        `logoLocalPath` TEXT NOT NULL,
                        `elementsJson` TEXT NOT NULL,
                        `createdByUid` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_templates_updatedAt` ON `document_templates` (`updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_templates_templateType` ON `document_templates` (`templateType`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `candidate_profiles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `candidateNameBn` TEXT NOT NULL,
                        `photoLocalPath` TEXT NOT NULL,
                        `partyNameBn` TEXT NOT NULL,
                        `partyLogoLocalPath` TEXT NOT NULL,
                        `electionSymbolBn` TEXT NOT NULL,
                        `electionNameBn` TEXT NOT NULL,
                        `constituencyBn` TEXT NOT NULL,
                        `positionBn` TEXT NOT NULL,
                        `biographyBn` TEXT NOT NULL,
                        `verifiedPublicInfoBn` TEXT NOT NULL,
                        `sourceReference` TEXT NOT NULL,
                        `createdByUid` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_candidate_profiles_updatedAt` ON `candidate_profiles` (`updatedAt`)")
            }
        }

        @Volatile
        private var instance: WardDatabase? = null

        fun getInstance(context: Context): WardDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WardDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
