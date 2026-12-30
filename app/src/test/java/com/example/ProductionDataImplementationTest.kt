package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.CandidateProfileEntity
import com.example.core.database.DocumentTemplateEntity
import com.example.core.database.WardDatabase
import com.example.core.datastore.ThemeMode
import com.example.data.repository.LocalWardRepository
import com.example.ui.records.RecordSearchScreen
import com.example.ui.studio.CandidateProfileScreen
import com.example.ui.studio.DesignStudioScreen
import com.example.ui.studio.TemplateElement
import com.example.ui.studio.TemplateElementType
import com.example.ui.studio.TemplateElementsCodec
import com.example.ui.studio.resolvePageDimensionsPt
import com.example.ui.theme.WardVoterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductionDataImplementationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: WardDatabase
    private lateinit var repo: LocalWardRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = LocalWardRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun productionAreas_matchWard6HierarchyWithZeroFakeRecords() = runBlocking {
        repo.ensureProductionAreasInitialized()
        val areas = repo.areas.first()
        val main = areas.single { it.isMainArea }
        val subs = areas.filterNot { it.isMainArea }

        assertEquals("৬ নং ওয়ার্ড", main.nameBn)
        assertEquals("W6", main.areaCode)
        assertEquals(setOf("পদুঘর", "উলাক", "বাড়ীখালী"), subs.map { it.nameBn }.toSet())
        assertTrue(subs.all { it.parentAreaCode == "W6" })
        assertEquals(0, repo.allRecords.first().size)
    }

    @Test
    fun advancedSearch_filtersByFieldAreaGenderSortPaginationAndHistory() = runBlocking {
        repo.ensureProductionAreasInitialized()
        val areaMap = repo.getAreasOnce().associate { it.areaCode to it.id }

        repo.upsertRecord(
            AuthorizedRecordEntity(
                serialCode = "W6-0001",
                fullNameBn = "করিম রহমান",
                guardianNameBn = "আব্দুল রহমান",
                fatherNameBn = "আব্দুল রহমান",
                motherNameBn = "রহিমা বেগম",
                addressBn = "পদুঘর পূর্ব পাড়া",
                gender = "MALE",
                areaId = areaMap.getValue("W6-PODUGHAR"),
                areaNameBn = "পদুঘর",
                householdNo = "P-12",
                referenceMasked = "****1111"
            ),
            actorUid = "u1"
        )
        repo.upsertRecord(
            AuthorizedRecordEntity(
                serialCode = "W6-0002",
                fullNameBn = "ফাতেমা খাতুন",
                guardianNameBn = "জসিম উদ্দিন",
                fatherNameBn = "জসিম উদ্দিন",
                motherNameBn = "সালমা খাতুন",
                addressBn = "উলাক বাজার রোড",
                gender = "FEMALE",
                areaId = areaMap.getValue("W6-ULAK"),
                areaNameBn = "উলাক",
                householdNo = "U-04",
                referenceMasked = "****2222"
            ),
            actorUid = "u1"
        )
        repo.upsertRecord(
            AuthorizedRecordEntity(
                serialCode = "W6-0003",
                fullNameBn = "আমেনা আক্তার",
                guardianNameBn = "হাবিবুর রহমান",
                fatherNameBn = "হাবিবুর রহমান",
                motherNameBn = "আয়েশা বেগম",
                addressBn = "বাড়ীখালী উত্তর",
                gender = "FEMALE",
                areaId = areaMap.getValue("W6-BARIKHALI"),
                areaNameBn = "বাড়ীখালী",
                householdNo = "B-09",
                referenceMasked = "****3333"
            ),
            actorUid = "u1"
        )

        // By father name
        assertEquals(1, repo.searchRecordsAdvanced("জসিম", "FATHER", null, "ALL", "SERIAL_ASC", 20).first().size)
        // By mother name
        assertEquals("W6-0003", repo.searchRecordsAdvanced("আয়েশা", "MOTHER", null, "ALL", "SERIAL_ASC", 20).first().single().serialCode)
        // By address
        assertEquals("W6-0001", repo.searchRecordsAdvanced("পদুঘর", "ADDRESS", null, "ALL", "SERIAL_ASC", 20).first().single().serialCode)
        // By gender + area
        assertEquals(2, repo.countRecordsAdvanced("", "ALL", null, "FEMALE").first())
        assertEquals(1, repo.countRecordsAdvanced("", "ALL", areaMap["W6-ULAK"], "FEMALE").first())
        assertEquals(0, repo.countRecordsAdvanced("", "ALL", areaMap["W6-ULAK"], "MALE").first())
        // Pagination limit
        assertEquals(2, repo.searchRecordsAdvanced("", "ALL", null, "ALL", "SERIAL_ASC", 2, 0).first().size)
        assertEquals(3, repo.countRecordsAdvanced("", "ALL", null, "ALL").first())
        // Duplicate check
        assertEquals(1, repo.countBySerialCode("W6-0001"))
        assertEquals(0, repo.countBySerialCode("W6-9999"))
        // Search history
        repo.saveSearchHistory("ফাতেমা", "NAME", "উলাক", "FEMALE", 1)
        assertEquals(1, repo.searchHistory.first().size)
        repo.clearSearchHistory()
        assertEquals(0, repo.searchHistory.first().size)
    }

    @Test
    fun roomMigration2To3_passesFullRoomSchemaValidation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v2_to_v3_test.db"
        context.deleteDatabase(dbName)

        // Authentic v2 SQLite schema on disk (12 tables including printer tables, user_version = 2)
        val rawDb = context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null)
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `local_profiles` (`uid` TEXT NOT NULL, `displayName` TEXT NOT NULL, `email` TEXT NOT NULL, `role` TEXT NOT NULL, `status` TEXT NOT NULL, `permissionVersion` INTEGER NOT NULL, `lastVerifiedAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`uid`))")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `area_configurations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `areaCode` TEXT NOT NULL, `nameBn` TEXT NOT NULL, `wardNo` TEXT NOT NULL, `descriptionBn` TEXT NOT NULL, `recordCountCached` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_area_configurations_areaCode` ON `area_configurations` (`areaCode`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `authorized_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `serialCode` TEXT NOT NULL, `fullNameBn` TEXT NOT NULL, `guardianNameBn` TEXT NOT NULL, `areaId` INTEGER NOT NULL, `areaNameBn` TEXT NOT NULL, `householdNo` TEXT NOT NULL, `referenceMasked` TEXT NOT NULL, `administrativeNote` TEXT NOT NULL, `sourceDocumentName` TEXT NOT NULL, `sourcePage` INTEGER NOT NULL, `confidence` REAL NOT NULL, `isSynthetic` INTEGER NOT NULL, `createdByUid` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`areaId`) REFERENCES `area_configurations`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )")
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_authorized_records_serialCode` ON `authorized_records` (`serialCode`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_areaId` ON `authorized_records` (`areaId`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_fullNameBn` ON `authorized_records` (`fullNameBn`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_records_householdNo` ON `authorized_records` (`householdNo`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `document_metadata` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `titleBn` TEXT NOT NULL, `fileName` TEXT NOT NULL, `localPath` TEXT NOT NULL, `docType` TEXT NOT NULL, `pageCount` INTEGER NOT NULL, `recordCount` INTEGER NOT NULL, `fileSizeBytes` INTEGER NOT NULL, `sha256Checksum` TEXT NOT NULL, `createdByUid` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_document_metadata_fileName` ON `document_metadata` (`fileName`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_document_metadata_createdAt` ON `document_metadata` (`createdAt`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `import_jobs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceFileName` TEXT NOT NULL, `sourceUriString` TEXT NOT NULL, `totalPages` INTEGER NOT NULL, `processedPages` INTEGER NOT NULL, `detectedLayout` TEXT NOT NULL, `detectedColumns` INTEGER NOT NULL, `extractedRecordsCount` INTEGER NOT NULL, `issuesCount` INTEGER NOT NULL, `status` TEXT NOT NULL, `progressPercent` INTEGER NOT NULL, `avgConfidence` REAL NOT NULL, `errorMessage` TEXT, `startedAt` INTEGER NOT NULL, `completedAt` INTEGER)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_import_jobs_status` ON `import_jobs` (`status`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_import_jobs_startedAt` ON `import_jobs` (`startedAt`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `import_page_results` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `jobId` INTEGER NOT NULL, `pageNumber` INTEGER NOT NULL, `widthPx` INTEGER NOT NULL, `heightPx` INTEGER NOT NULL, `rotationDegrees` INTEGER NOT NULL, `detectedLayout` TEXT NOT NULL, `detectedColumns` INTEGER NOT NULL, `sourceMode` TEXT NOT NULL, `confidence` REAL NOT NULL, `extractedCount` INTEGER NOT NULL, `columnsMergedDetected` INTEGER NOT NULL, `previewJson` TEXT NOT NULL, FOREIGN KEY(`jobId`) REFERENCES `import_jobs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_import_page_results_jobId_pageNumber` ON `import_page_results` (`jobId`, `pageNumber`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `import_issues` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `jobId` INTEGER NOT NULL, `pageNumber` INTEGER NOT NULL, `severity` TEXT NOT NULL, `messageBn` TEXT NOT NULL, `resolved` INTEGER NOT NULL, FOREIGN KEY(`jobId`) REFERENCES `import_jobs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_import_issues_jobId` ON `import_issues` (`jobId`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `local_activity_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `actorUid` TEXT NOT NULL, `actionType` TEXT NOT NULL, `descriptionBn` TEXT NOT NULL, `status` TEXT NOT NULL, `timestamp` INTEGER NOT NULL)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_local_activity_logs_timestamp` ON `local_activity_logs` (`timestamp`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `backup_metadata` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fileName` TEXT NOT NULL, `localPath` TEXT NOT NULL, `formatVersion` INTEGER NOT NULL, `recordCount` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, `sha256Checksum` TEXT NOT NULL, `encryptionAlgo` TEXT NOT NULL, `isSafetyBackup` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_backup_metadata_createdAt` ON `backup_metadata` (`createdAt`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `app_preferences` (`prefKey` TEXT NOT NULL, `prefValue` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`prefKey`))")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `printer_profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `displayName` TEXT NOT NULL, `brand` TEXT NOT NULL, `model` TEXT NOT NULL, `deviceIdentifier` TEXT NOT NULL, `maskedIdentifier` TEXT NOT NULL, `transport` TEXT NOT NULL, `protocol` TEXT NOT NULL, `driverId` TEXT NOT NULL, `driverVersion` TEXT NOT NULL, `paperWidthMm` INTEGER NOT NULL, `printableWidthPx` INTEGER NOT NULL, `dpi` INTEGER NOT NULL, `supportedCommandsJson` TEXT NOT NULL, `supportsImageRaster` INTEGER NOT NULL, `bengaliRenderingMode` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `isDefault` INTEGER NOT NULL, `lastSuccessfulTestAt` INTEGER, `updatedAt` INTEGER NOT NULL)")
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_printer_profiles_deviceIdentifier` ON `printer_profiles` (`deviceIdentifier`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_printer_profiles_transport` ON `printer_profiles` (`transport`)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS `print_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `jobId` TEXT NOT NULL, `documentLabel` TEXT NOT NULL, `documentType` TEXT NOT NULL, `pageCount` INTEGER NOT NULL, `printerDisplayName` TEXT NOT NULL, `transport` TEXT NOT NULL, `protocol` TEXT NOT NULL, `driverId` TEXT NOT NULL, `routeUsed` TEXT NOT NULL, `status` TEXT NOT NULL, `diagnosticCode` TEXT, `messageBn` TEXT NOT NULL, `actorUid` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_print_history_createdAt` ON `print_history` (`createdAt`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_print_history_status` ON `print_history` (`status`)")
        rawDb.execSQL("INSERT INTO area_configurations (areaCode, nameBn, wardNo, descriptionBn, recordCountCached, updatedAt) VALUES ('W6', '৬ নং ওয়ার্ড', '৬ নং ওয়ার্ড', '', 1, 0)")
        rawDb.execSQL("INSERT INTO authorized_records (serialCode, fullNameBn, guardianNameBn, areaId, areaNameBn, householdNo, referenceMasked, administrativeNote, sourceDocumentName, sourcePage, confidence, isSynthetic, createdByUid, createdAt, updatedAt) VALUES ('V2-01', 'পুরনো রেকর্ড', 'অভিভাবক', 1, '৬ নং ওয়ার্ড', 'H-2', '****', '', 'old.pdf', 1, 1.0, 0, 'u', 0, 0)")
        rawDb.version = 2
        rawDb.close()

        val migrated = Room.databaseBuilder(context, WardDatabase::class.java, dbName)
            .addMigrations(WardDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val areas = migrated.areaDao().getAreasOnce()
            assertEquals(true, areas.single().isMainArea)
            val recs = migrated.recordDao().getAllOnce()
            assertEquals(1, recs.size)
            assertEquals("অভিভাবক", recs.single().fatherNameBn)
            assertEquals("UNKNOWN", recs.single().gender)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun designStudioTemplatesAndCandidateProfiles_crudAndSeparation() = runBlocking {
        val elems = listOf(TemplateElement(type = TemplateElementType.HEADING, content = "নিরপেক্ষ নোটিশ", bold = true))
        val encoded = TemplateElementsCodec.encode(elems)
        assertEquals("নিরপেক্ষ নোটিশ", TemplateElementsCodec.decode(encoded).single().content)

        val tplId = repo.saveDocumentTemplate(
            DocumentTemplateEntity(titleBn = "মূল টেমপ্লেট", templateType = "ADMIN_NOTICE", pageSize = "A5", orientation = "LANDSCAPE", elementsJson = encoded),
            actorUid = "admin"
        ).getOrThrow()
        assertTrue(tplId > 0L)
        val saved = repo.documentTemplates.first().single()
        repo.duplicateDocumentTemplate(saved, "admin").getOrThrow()
        assertEquals(2, repo.documentTemplates.first().size)
        repo.deleteDocumentTemplate(saved, "admin").getOrThrow()
        assertEquals(1, repo.documentTemplates.first().size)

        // Separate Candidate Profile does NOT pollute authorized_records
        repo.saveCandidateProfile(
            CandidateProfileEntity(candidateNameBn = "জনাব ক", partyNameBn = "স্বতন্ত্র", sourceReference = "ব্যবহারকারী প্রদত্ত"),
            actorUid = "admin"
        ).getOrThrow()
        assertEquals(1, repo.candidateProfiles.first().size)
        assertEquals(0, repo.allRecords.first().size)
    }

    @Test
    fun pageDimensions_supportA4A5A6CustomPortraitAndLandscape() {
        val a4p = resolvePageDimensionsPt("A4", "PORTRAIT")
        assertEquals(595, a4p.widthPt)
        assertEquals(842, a4p.heightPt)

        val a4l = resolvePageDimensionsPt("A4", "LANDSCAPE")
        assertEquals(842, a4l.widthPt)
        assertEquals(595, a4l.heightPt)

        val a5 = resolvePageDimensionsPt("A5", "PORTRAIT")
        assertEquals(420, a5.widthPt)
        assertEquals(595, a5.heightPt)

        val a6 = resolvePageDimensionsPt("A6", "PORTRAIT")
        assertEquals(298, a6.widthPt)
        assertEquals(420, a6.heightPt)

        val custom = resolvePageDimensionsPt("CUSTOM", "PORTRAIT", customWidthMm = 100, customHeightMm = 150)
        assertTrue(custom.heightPt > custom.widthPt)
    }

    @Test
    fun uiScreens_emptyProductionSearch_designStudio_andCandidateProfileRender() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                RecordSearchScreen(
                    records = emptyList(),
                    areas = emptyList(),
                    searchQuery = "",
                    selectedAreaId = null,
                    maskedDisplay = true,
                    canCreate = true,
                    canImportPdf = true,
                    onQueryChange = {},
                    onAreaFilterChange = {},
                    onOpenRecord = {},
                    onOpenManagement = {}
                )
            }
        }
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("প্রোডাকশন ডেটাবেস বর্তমানে খালি"))
        composeTestRule.onNodeWithText("প্রোডাকশন ডেটাবেস বর্তমানে খালি").assertIsDisplayed()
    }

    @Test
    fun designStudioUi_opensEditorOnClick() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                DesignStudioScreen(
                    templates = emptyList(),
                    onSaveTemplate = {},
                    onDuplicateTemplate = {},
                    onDeleteTemplate = {},
                    onExportPdf = {}
                )
            }
        }
        composeTestRule.onNodeWithTag("new_template_button").performClick()
        composeTestRule.onNodeWithTag("studio_title_input").assertIsDisplayed()
    }

    @Test
    fun candidateProfileUi_showsEmptyStateAndOpensForm() {
        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                CandidateProfileScreen(
                    profiles = emptyList(),
                    onSaveProfile = {},
                    onDeleteProfile = {}
                )
            }
        }
        composeTestRule.onNodeWithText("কোনো প্রার্থী প্রোফাইল নেই").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_candidate_form_button").performClick()
        composeTestRule.onNodeWithTag("candidate_name_input").assertIsDisplayed()
    }
}
