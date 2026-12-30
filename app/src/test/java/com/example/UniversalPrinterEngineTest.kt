package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.WardDatabase
import com.example.core.datastore.ThemeMode
import com.example.domain.model.AccountStatus
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole
import com.example.printer.data.PrinterProfileRepository
import com.example.printer.domain.BengaliRenderingMode
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.FallbackRoute
import com.example.printer.domain.PhysicalTestStatus
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrintJobState
import com.example.printer.domain.PrinterCapabilities
import com.example.printer.domain.PrinterCompatibilityDatabase
import com.example.printer.domain.PrinterIdentifierMasker
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterProtocolResolver
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.domain.VerifiedPrinterProfile
import com.example.printer.driver.PrinterDriverFactory
import com.example.printer.engine.PrintFallbackManager
import com.example.printer.engine.UniversalPrinterManager
import com.example.printer.renderer.UniversalPrintRenderer
import com.example.printer.transport.PrintTransportManager
import com.example.ui.printer.UniversalPrintHubScreen
import com.example.ui.printer.UniversalPrintHubViewModel
import com.example.ui.theme.WardVoterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UniversalPrinterEngineTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun compatibilityEnums_haveExactRequiredCountsAndNoFabricatedPhysicalTests() {
        assertEquals(8, CompatibilityLevel.entries.size)
        assertEquals(14, TroubleshootCode.entries.size)
        assertEquals(5, FallbackRoute.entries.size)

        // Honesty rule: no model may claim physical testing until physically verified
        assertTrue(
            PrinterCompatibilityDatabase.KNOWN_SIGNATURES.all {
                it.physicalTestStatus == PhysicalTestStatus.NOT_PHYSICALLY_TESTED
            }
        )
    }

    @Test
    fun identityAndProtocolResolvers_classifyKnownAndRejectUnknownDevicesSafely() {
        // Known Xprinter 58mm
        val xpId = PrinterIdentityResolver.resolve("XP-58IIH", PrinterTransportType.BLUETOOTH_CLASSIC)
        assertEquals("Xprinter", xpId.manufacturer)
        assertEquals(PrinterProtocol.ESC_POS, PrinterProtocolResolver.resolve(xpId, PrinterTransportType.BLUETOOTH_CLASSIC))

        // Known Zebra USB VID
        val zebraId = PrinterIdentityResolver.resolve("USB Label Printer", PrinterTransportType.USB_OTG, usbVendorId = 0x0A5F)
        assertEquals("Zebra", zebraId.manufacturer)
        assertEquals(PrinterProtocol.ZPL, PrinterProtocolResolver.resolve(zebraId, PrinterTransportType.USB_OTG))

        // Audio Bluetooth headset must NEVER be treated as ESC/POS
        val headsetId = PrinterIdentityResolver.resolve(
            "Sony WH-1000XM5 Headphones",
            PrinterTransportType.BLUETOOTH_CLASSIC,
            serviceUuids = listOf(PrinterCompatibilityDatabase.SPP_UUID)
        )
        assertEquals(PrinterProtocol.UNKNOWN, PrinterProtocolResolver.resolve(headsetId, PrinterTransportType.BLUETOOTH_CLASSIC))

        // BLE device without documented printer GATT service UUID must stay UNKNOWN
        val unknownBle = PrinterIdentityResolver.resolve(
            "Mystery Gadget",
            PrinterTransportType.BLUETOOTH_BLE,
            serviceUuids = listOf("0000180d-0000-1000-8000-00805f9b34fb")
        )
        assertEquals(PrinterProtocol.UNKNOWN, PrinterProtocolResolver.resolve(unknownBle, PrinterTransportType.BLUETOOTH_BLE))

        // BLE device WITH verified POS service UUID is ESC/POS
        val posBle = PrinterIdentityResolver.resolve(
            "POS Printer",
            PrinterTransportType.BLUETOOTH_BLE,
            serviceUuids = listOf("000018f0-0000-1000-8000-00805f9b34fb")
        )
        assertEquals(PrinterProtocol.ESC_POS, PrinterProtocolResolver.resolve(posBle, PrinterTransportType.BLUETOOTH_BLE))

        // Network IPP
        val ipp = PrinterIdentityResolver.resolve("HP LaserJet _ipp._tcp.", PrinterTransportType.WIFI_NETWORK, port = 631)
        assertEquals(PrinterProtocol.IPP_PDF, PrinterProtocolResolver.resolve(ipp, PrinterTransportType.WIFI_NETWORK))
    }

    @Test
    fun identifierMasker_redactsBluetoothMacAndIpAddresses() {
        assertEquals(
            "AA:BB:**:**:EE:FF",
            PrinterIdentifierMasker.mask("AA:BB:CC:DD:EE:FF", PrinterTransportType.BLUETOOTH_CLASSIC)
        )
        assertEquals(
            "LAN-***.42",
            PrinterIdentifierMasker.mask("192.168.1.42", PrinterTransportType.WIFI_NETWORK)
        )
        assertEquals("SYS-PRINT", PrinterIdentifierMasker.mask("system", PrinterTransportType.ANDROID_SYSTEM_PRINT))
    }

    @Test
    fun driverFactory_selectsVerifiedDriverAndNeverSendsRawCommandsToUnknownPrinter() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tm = PrintTransportManager(context)
        val renderer = UniversalPrintRenderer(context)
        val factory = PrinterDriverFactory(context, tm, renderer)

        // All 9 drivers registered (4 ESC/POS + TSPL + ZPL + CPCL + MfgShare + SystemPrint)
        assertEquals(9, factory.registry.all().size)

        val unknown = DiscoveredPrinter(
            id = "unk_1",
            displayName = "Unknown Device",
            deviceIdentifier = "00:11:22:33:44:55",
            maskedIdentifier = "00:11:**:**:44:55",
            transport = PrinterTransportType.BLUETOOTH_CLASSIC,
            identity = PrinterIdentityResolver.resolve("Unknown Device", PrinterTransportType.BLUETOOTH_CLASSIC),
            protocol = PrinterProtocol.UNKNOWN,
            compatibility = CompatibilityLevel.UNKNOWN
        )
        val unknownSelection = factory.selectBestDriver(unknown)
        assertEquals("driver_android_system_print", unknownSelection.driverId)

        val escPos80 = DiscoveredPrinter(
            id = "xp_80",
            displayName = "XP-80",
            deviceIdentifier = "11:22:33:44:55:66",
            maskedIdentifier = "11:22:**:**:55:66",
            transport = PrinterTransportType.BLUETOOTH_CLASSIC,
            identity = PrinterIdentityResolver.resolve("XP-80", PrinterTransportType.BLUETOOTH_CLASSIC),
            protocol = PrinterProtocol.ESC_POS,
            compatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE
        )
        assertEquals("driver_escpos_bluetooth_classic", factory.selectBestDriver(escPos80).driverId)

        val tsc = escPos80.copy(
            id = "tsc_1",
            protocol = PrinterProtocol.TSPL,
            identity = PrinterIdentityResolver.resolve("TSC TE200", PrinterTransportType.USB_OTG, usbVendorId = 0x1203),
            transport = PrinterTransportType.USB_OTG
        )
        assertEquals("driver_tspl", factory.selectBestDriver(tsc).driverId)
    }

    @Test
    fun renderer_bengaliTextDitheringAndEscPosTsplZplCpclEncodersWork() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val renderer = UniversalPrintRenderer(context)

        val bengaliSample = "যুক্তাক্ষর: ক্ষ ত্র জ্ঞ শ্র ন্ত্র স্ত্র\n" +
            "কার ও ফলা: প্রিন্ট, ক্রেতা, স্বাক্ষর, বিদ্যালয়\n" +
            "বাংলা সংখ্যা: ০১২৩৪৫৬৭৮৯\n" +
            "Mixed: Ward 6 Voter Ref-102 — অনেক লম্বা লাইন যা স্বয়ংক্রিয়ভাবে পরবর্তী লাইনে র‍্যাপ হওয়া উচিত।"

        // 58mm = 384px, 80mm = 576px
        val caps58 = PrinterCapabilities(paperWidthMm = 58, printableWidthPx = 384)
        val caps80 = PrinterCapabilities(paperWidthMm = 80, printableWidthPx = 576)
        assertEquals(384, renderer.targetWidthPx(caps58, null))
        assertEquals(576, renderer.targetWidthPx(caps80, null))

        val payload58 = renderer.renderForThermal(
            PrintDocumentInput("bn_1", "৬ নং ওয়ার্ড স্লিপ", PrintDocumentType.MIXED_BN_EN, bengaliSample),
            caps58
        ).getOrThrow()
        assertTrue(payload58.pageCount >= 1)
        assertEquals(384, payload58.rasterPages.first().widthPx)
        assertEquals(48, payload58.rasterPages.first().widthBytes) // 384 / 8

        val escBytes = renderer.encodeEscPosRaster(payload58.rasterPages, autoCut = true)
        assertEquals(0x1B.toByte(), escBytes[0]) // ESC
        assertEquals(0x40.toByte(), escBytes[1]) // @
        assertEquals(0x1D.toByte(), escBytes[2]) // GS
        assertEquals(0x76.toByte(), escBytes[3]) // v
        assertEquals(0x30.toByte(), escBytes[4]) // 0

        val tsplStr = renderer.encodeTsplBitmap(payload58.rasterPages, 58).toString(Charsets.US_ASCII)
        assertTrue(tsplStr.contains("SIZE 58 mm"))
        assertTrue(tsplStr.contains("BITMAP 0,0,48"))
        assertTrue(tsplStr.contains("PRINT 1,1"))

        val zplStr = renderer.encodeZplGraphic(payload58.rasterPages).toString(Charsets.US_ASCII)
        assertTrue(zplStr.startsWith("^XA"))
        assertTrue(zplStr.contains("^GFA"))
        assertTrue(zplStr.contains("^XZ"))

        val cpclStr = renderer.encodeCpclGraphic(payload58.rasterPages).toString(Charsets.US_ASCII)
        assertTrue(cpclStr.startsWith("! 0 200 200"))
        assertTrue(cpclStr.contains("EG 48"))
        assertTrue(cpclStr.contains("PRINT"))
    }

    @Test
    fun fallbackManager_preservesExactFiveStepOrder() {
        val order = PrintFallbackManager.orderedRoutes
        assertEquals(FallbackRoute.ANDROID_SYSTEM_PRINT, order[0])
        assertEquals(FallbackRoute.MANUFACTURER_SHARE_APP, order[1])
        assertEquals(FallbackRoute.VERIFIED_DIRECT_DRIVER, order[2])
        assertEquals(FallbackRoute.MANUAL_PROFILE_SELECTION, order[3])
        assertEquals(FallbackRoute.SAVE_AS_PDF, order[4])
    }

    @Test
    fun roomProfileRepository_persistsUniqueProfilesDefaultFlagAndHistory() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = PrinterProfileRepository(db)
            val id1 = repo.saveProfile(
                VerifiedPrinterProfile(
                    displayName = "Xprinter XP-58",
                    brand = "Xprinter",
                    model = "XP-58",
                    deviceIdentifier = "AA:BB:CC:DD:EE:01",
                    maskedIdentifier = "AA:BB:**:**:EE:01",
                    transport = PrinterTransportType.BLUETOOTH_CLASSIC,
                    protocol = PrinterProtocol.ESC_POS,
                    driverId = "driver_escpos_bluetooth_classic",
                    driverVersion = "1.0.0",
                    paperWidthMm = 58,
                    printableWidthPx = 384,
                    dpi = 203,
                    supportedCommands = listOf("ESC @", "GS v 0"),
                    supportsImageRaster = true,
                    bengaliRenderingMode = BengaliRenderingMode.BITMAP_RASTER,
                    verificationStatus = CompatibilityLevel.FULLY_VERIFIED
                ),
                setAsDefault = true
            )
            assertTrue(id1 > 0)

            val saved = repo.getProfilesOnce()
            assertEquals(1, saved.size)
            assertTrue(saved.first().isDefault)
            assertEquals("AA:BB:**:**:EE:01", saved.first().maskedIdentifier)

            repo.recordHistory(
                PrintJob(
                    jobId = "pj_test1",
                    documentTitle = "নমুনা প্রশাসনিক রিপোর্ট",
                    documentType = PrintDocumentType.ADMIN_REPORT,
                    printerId = "p1",
                    printerName = "XP-58",
                    transport = PrinterTransportType.BLUETOOTH_CLASSIC,
                    protocol = PrinterProtocol.ESC_POS,
                    driverId = "driver_escpos_bluetooth_classic",
                    routeUsed = FallbackRoute.VERIFIED_DIRECT_DRIVER,
                    state = PrintJobState.COMPLETED,
                    pageCount = 1,
                    progressPercent = 100
                ),
                actorUid = "u_admin"
            )
            val history = repo.history.first()
            assertEquals(1, history.size)
            assertEquals("COMPLETED", history.first().status)
            assertNotNull(repo.findByIdentifier("AA:BB:CC:DD:EE:01"))
        } finally {
            db.close()
        }
    }

    @Test
    fun printHubUi_rendersSimpleDashboardSwitchesTabsAndHidesAdvancedByDefault() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val manager = UniversalPrinterManager(context, db)
        val vm = UniversalPrintHubViewModel(manager)
        val actor = UserProfileDto(
            uid = "u_super",
            role = UserRole.SUPER_ADMIN.name,
            status = AccountStatus.ACTIVE.name
        )

        // Preselect a system print option to inspect Advanced Settings toggle
        val sysPrinter = DiscoveredPrinter(
            id = "android_system_print_service",
            displayName = "Android সিস্টেম প্রিন্ট সার্ভিস",
            deviceIdentifier = "system_print_manager",
            maskedIdentifier = "SYS-PRINT",
            transport = PrinterTransportType.ANDROID_SYSTEM_PRINT,
            identity = PrinterIdentityResolver.resolve("Android Print", PrinterTransportType.ANDROID_SYSTEM_PRINT),
            protocol = PrinterProtocol.SYSTEM_PRINT_SERVICE,
            compatibility = CompatibilityLevel.SYSTEM_PRINT_SUPPORTED
        )
        vm.selectPrinter(sysPrinter)

        composeTestRule.setContent {
            WardVoterTheme(themeMode = ThemeMode.LIGHT) {
                UniversalPrintHubScreen(actorProfile = actor, viewModel = vm)
            }
        }

        composeTestRule.onNodeWithTag("search_printers_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("printer_advanced_toggle").assertExists()
        assertFalse(vm.uiState.value.showAdvancedSettings)

        composeTestRule.onNodeWithTag("print_tab_queue").performClick()
        composeTestRule.onNodeWithTag("submit_print_job_button").assertExists()

        composeTestRule.onNodeWithTag("print_tab_history").performClick()
        composeTestRule.onNodeWithText("প্রিন্ট ইতিহাস (০)").assertIsDisplayed()

        db.close()
    }

    @Test
    fun roomMigration1To2_passesFullRoomSchemaValidation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v1_to_v2_test.db"
        context.deleteDatabase(dbName)

        // Create authentic v1 SQLite schema on disk (all 10 original tables, NO printer tables, user_version = 1)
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
        // Also simulate stray sourcePage index if an earlier broken build ever created it
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_authorized_records_sourcePage ON authorized_records(sourcePage)")
        rawDb.execSQL("INSERT INTO area_configurations (areaCode, nameBn, wardNo, descriptionBn, recordCountCached, updatedAt) VALUES ('W6-T', 'টেস্ট এলাকা', '৬ নং ওয়ার্ড', '', 1, 0)")
        rawDb.execSQL("INSERT INTO authorized_records (serialCode, fullNameBn, guardianNameBn, areaId, areaNameBn, householdNo, referenceMasked, administrativeNote, sourceDocumentName, sourcePage, confidence, isSynthetic, createdByUid, createdAt, updatedAt) VALUES ('S-01', 'নমুনা', 'পিতা', 1, 'টেস্ট এলাকা', 'H-1', '***', '', 'doc', 1, 1.0, 1, 'u', 0, 0)")
        rawDb.version = 1
        rawDb.close()

        // Open through Room v3 + MIGRATION_1_2 + MIGRATION_2_3: Room runs full generated onValidateSchema check!
        val migratedDb = Room.databaseBuilder(context, WardDatabase::class.java, dbName)
            .addMigrations(WardDatabase.MIGRATION_1_2, WardDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(1, migratedDb.recordDao().getAllOnce().size)
            assertEquals("পিতা", migratedDb.recordDao().getAllOnce().first().fatherNameBn)
            assertEquals(0, migratedDb.printerProfileDao().getProfilesOnce().size)
            assertEquals(0, migratedDb.documentTemplateDao().getAllOnce().size)
            assertEquals(0, migratedDb.candidateProfileDao().getAllOnce().size)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
