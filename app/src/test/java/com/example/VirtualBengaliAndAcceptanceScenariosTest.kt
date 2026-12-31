package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.WardDatabase
import com.example.data.pdf.planListPages
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrintJobState
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.engine.UniversalPrinterManager
import com.example.printer.virtual.FailureInjectionConfig
import com.example.printer.virtual.FailureInjectionMode
import com.example.printer.virtual.LocalVirtualTcpPrinterServer
import com.example.printer.virtual.VirtualBluetoothTransport
import com.example.printer.virtual.VirtualPrinterOutputRenderer
import com.example.printer.virtual.VirtualPrinterRegistry
import com.example.printer.virtual.VirtualUsbTransport
import com.example.printer.virtual.toDiscoveredPrinter
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Executes End-to-End Acceptance Scenarios A-J through the REAL production UniversalPrinterManager,
 * UniversalPrintRenderer, Drivers, Validators, and PrintJobCoordinator.
 * Also saves real captured virtual printer artifacts under docs/qa/evidence/printer/virtual/virtual-printer-output/.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VirtualBengaliAndAcceptanceScenariosTest {

    private lateinit var context: Context
    private lateinit var database: WardDatabase
    private lateinit var registry: VirtualPrinterRegistry
    private lateinit var btClassic: VirtualBluetoothTransport
    private lateinit var ble: VirtualBluetoothTransport
    private lateinit var usb: VirtualUsbTransport
    private lateinit var tcpServer: LocalVirtualTcpPrinterServer
    private lateinit var manager: UniversalPrinterManager

    private val evidenceDir: File
        get() {
            val dir = File("../docs/qa/evidence/printer/virtual/virtual-printer-output")
            return if (File("../docs/qa").exists()) dir else File("docs/qa/evidence/printer/virtual/virtual-printer-output")
        }

    private val bengaliBody = "নির্মাতা: মোঃ শাকিল\nযুক্তাক্ষর: ক্ষ ত্র জ্ঞ শ্র ন্ত্র স্ত্র ক্ত ম্ব\nকার ও ফলা: প্রিন্ট, ক্রেতা, স্বাক্ষর, বিদ্যালয়\nবাংলা সংখ্যা: ০১২৩৪৫৬৭৮৯\nMixed: Ward 6 Office — No. 102"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries().build()
        registry = VirtualPrinterRegistry()
        btClassic = VirtualBluetoothTransport(PrinterTransportType.BLUETOOTH_CLASSIC, registry)
        ble = VirtualBluetoothTransport(PrinterTransportType.BLUETOOTH_BLE, registry)
        usb = VirtualUsbTransport(registry)
        tcpServer = LocalVirtualTcpPrinterServer(registry)
        manager = UniversalPrinterManager(
            context = context,
            database = database,
            allowLoopbackForTesting = true,
            customTransports = mapOf(
                PrinterTransportType.BLUETOOTH_CLASSIC to btClassic,
                PrinterTransportType.BLUETOOTH_BLE to ble,
                PrinterTransportType.USB_OTG to usb
            ),
            retryDelayMs = 20L
        )
    }

    @After
    fun tearDown() {
        runBlocking { tcpServer.stop() }
        database.close()
    }

    @Test
    fun `scenario A - 58mm Bengali receipt via real ESC-POS encoder and virtual BT`() = runBlocking {
        val printer = registry.findDevice("vp_bt_escpos_58")!!.toDiscoveredPrinter()
        assertTrue(manager.connectPrinter(printer).isSuccess)
        val job = manager.submitJob(
            PrintDocumentInput("sc_a", "রসিদ ৫৮মিমি — ৬ নং ওয়ার্ড", PrintDocumentType.MIXED_BN_EN, bengaliBody, preferredPaperWidthMm = 58),
            printer
        )
        assertEquals(PrintJobState.COMPLETED, job.state)
        val cap = registry.captures.value.first()
        assertTrue(cap.parsedStream.isValid)
        assertEquals(384, cap.parsedStream.widthPx)
        assertTrue(cap.parsedStream.decodedRasters.isNotEmpty())
        assertNotNull(cap.previewBitmap)
        VirtualPrinterOutputRenderer.saveCaptureArtifacts(cap, evidenceDir, "scenario_a_58mm_bn_receipt")
        Unit
    }

    @Test
    fun `scenario B - 80mm Bengali receipt via real ESC-POS encoder with auto cut`() = runBlocking {
        val printer = registry.findDevice("vp_bt_escpos_80")!!.toDiscoveredPrinter()
        assertTrue(manager.connectPrinter(printer).isSuccess)
        val job = manager.submitJob(
            PrintDocumentInput("sc_b", "রসিদ ৮০মিমি — ৬ নং ওয়ার্ড", PrintDocumentType.ADMIN_REPORT, bengaliBody, preferredPaperWidthMm = 80),
            printer
        )
        assertEquals(PrintJobState.COMPLETED, job.state)
        val cap = registry.captures.value.first()
        assertTrue(cap.parsedStream.isValid)
        assertEquals(576, cap.parsedStream.widthPx)
        assertTrue(cap.parsedStream.commands.any { it.opcode == "GS V" })
        VirtualPrinterOutputRenderer.saveCaptureArtifacts(cap, evidenceDir, "scenario_b_80mm_bn_receipt")
        Unit
    }

    @Test
    fun `scenario C D E - TSPL ZPL and CPCL label printing via real label drivers`() = runBlocking {
        // C: TSPL
        val tsplPrinter = registry.findDevice("vp_tspl_label_100")!!.toDiscoveredPrinter()
        assertTrue(manager.connectPrinter(tsplPrinter).isSuccess)
        val jobC = manager.submitJob(
            PrintDocumentInput("sc_c", "TSPL লেবেল", PrintDocumentType.MIXED_BN_EN, bengaliBody, preferredPaperWidthMm = 100),
            tsplPrinter
        )
        assertEquals(PrintJobState.COMPLETED, jobC.state)
        val capC = registry.captures.value.first()
        assertTrue(capC.parsedStream.isValid)
        assertEquals(PrinterProtocol.TSPL, capC.protocol)
        assertTrue(capC.parsedStream.decodedRasters.isNotEmpty())
        VirtualPrinterOutputRenderer.saveCaptureArtifacts(capC, evidenceDir, "scenario_c_tspl_label")

        // D: ZPL via real local TCP server
        val zplPort = tcpServer.start(0).getOrThrow()
        tcpServer.simulatedProtocol = PrinterProtocol.ZPL
        val zplPrinter = registry.findDevice("vp_zpl_label_100")!!.toDiscoveredPrinter("127.0.0.1", zplPort)
        assertTrue(manager.connectPrinter(zplPrinter).isSuccess)
        val jobD = manager.submitJob(
            PrintDocumentInput("sc_d", "ZPL লেবেল", PrintDocumentType.MIXED_BN_EN, bengaliBody, preferredPaperWidthMm = 100),
            zplPrinter
        )
        assertEquals(PrintJobState.COMPLETED, jobD.state)
        manager.disconnect()
        delay(250)
        val capD = registry.captures.value.first()
        assertTrue(capD.parsedStream.isValid)
        assertEquals(PrinterProtocol.ZPL, capD.protocol)
        assertTrue(capD.parsedStream.decodedRasters.isNotEmpty())
        VirtualPrinterOutputRenderer.saveCaptureArtifacts(capD, evidenceDir, "scenario_d_zpl_label")

        // E: CPCL
        val cpclPrinter = registry.findDevice("vp_cpcl_label_58")!!.toDiscoveredPrinter()
        assertTrue(manager.connectPrinter(cpclPrinter).isSuccess)
        val jobE = manager.submitJob(
            PrintDocumentInput("sc_e", "CPCL লেবেল", PrintDocumentType.MIXED_BN_EN, bengaliBody, preferredPaperWidthMm = 58),
            cpclPrinter
        )
        assertEquals(PrintJobState.COMPLETED, jobE.state)
        val capE = registry.captures.value.first()
        assertTrue(capE.parsedStream.isValid)
        assertEquals(PrinterProtocol.CPCL, capE.protocol)
        assertTrue(capE.parsedStream.decodedRasters.isNotEmpty())
        VirtualPrinterOutputRenderer.saveCaptureArtifacts(capE, evidenceDir, "scenario_e_cpcl_label")
        Unit
    }

    @Test
    fun `scenario F - real local TCP ESC-POS printing with SHA-256 verification`() = runBlocking {
        tcpServer.simulatedProtocol = PrinterProtocol.ESC_POS
        val port = tcpServer.start(0).getOrThrow()
        val printer = registry.findDevice("vp_tcp_escpos_80")!!.toDiscoveredPrinter("127.0.0.1", port)
        assertTrue(manager.connectPrinter(printer).isSuccess)
        val job = manager.submitJob(
            PrintDocumentInput("sc_f", "TCP প্রিন্ট স্লিপ", PrintDocumentType.MIXED_BN_EN, bengaliBody, preferredPaperWidthMm = 80),
            printer
        )
        assertEquals(PrintJobState.COMPLETED, job.state)
        manager.disconnect()
        delay(250)
        val cap = registry.captures.value.first()
        assertEquals(PrinterTransportType.WIFI_NETWORK, cap.transport)
        assertTrue(cap.parsedStream.isValid)
        assertEquals(64, cap.sha256Hex.length)
        VirtualPrinterOutputRenderer.saveCaptureArtifacts(cap, evidenceDir, "scenario_f_local_tcp_escpos")
        Unit
    }

    @Test
    fun `scenario G and H - connection failure retry recovery and interrupted partial write no auto-retry`() = runBlocking {
        // G: Transient busy -> auto-recovers on retry
        val printer = registry.findDevice("vp_bt_escpos_80")!!.toDiscoveredPrinter()
        assertTrue(manager.connectPrinter(printer).isSuccess)
        registry.setFailureConfig(printer.id, FailureInjectionConfig(FailureInjectionMode.BUSY, failAttemptCount = 1))
        val jobG = manager.submitJob(
            PrintDocumentInput("sc_g", "রিট্রাই পরীক্ষা", PrintDocumentType.BENGALI_TEXT, "অস্থায়ী ব্যস্ততা পুনরুদ্ধার পরীক্ষা।", preferredPaperWidthMm = 80),
            printer
        )
        // First write returned DEVICE_BUSY (connect failed inside recover -> wait: recover clears failAttemptCount=1 -> succeeds!)
        assertEquals(PrintJobState.COMPLETED, jobG.state)

        // H: Partial write MUST fail cleanly with PARTIAL_PRINT and MUST NOT auto-retry
        val beforeCaptures = registry.captures.value.size
        registry.setFailureConfig(printer.id, FailureInjectionConfig(FailureInjectionMode.PARTIAL_WRITE, partialWriteBytes = 40))
        val jobH = manager.submitJob(
            PrintDocumentInput("sc_h", "আংশিক প্রিন্ট পরীক্ষা", PrintDocumentType.BENGALI_TEXT, bengaliBody, preferredPaperWidthMm = 80),
            printer
        )
        assertEquals(PrintJobState.FAILED, jobH.state)
        assertEquals(TroubleshootCode.PARTIAL_PRINT, jobH.diagnostic?.code)
        // Exactly ONE capture (no duplicate auto-retry!)
        assertEquals(beforeCaptures + 1, registry.captures.value.size)
        assertTrue(registry.captures.value.first().truncated)
    }

    @Test
    fun `scenario I - virtual PDF print workflow with existing valid PDF fixture`() = runBlocking {
        val sampleBytes = javaClass.classLoader!!.getResourceAsStream("printer/fixtures/virtual-printer-sample.pdf")!!.use { it.readBytes() }
        val tmpPdf = File(context.cacheDir, "scenario_i_sample.pdf").apply { writeBytes(sampleBytes) }
        val job = manager.submitJob(
            input = PrintDocumentInput("sc_i", "A4 বাংলা নথি", PrintDocumentType.PDF, localFilePath = tmpPdf.absolutePath, preferredPaperWidthMm = 210),
            printer = null,
            savePdfOnly = true
        )
        assertEquals(PrintJobState.FALLBACK_OPENED, job.state)
        assertTrue(job.pageCount >= 1)
        assertTrue(job.messageBn.contains("PDF"))
    }

    @Test
    fun `scenario J - 1000-record dataset pagination and thermal render performance metrics`() = runBlocking {
        val records = (1..1000).map { i ->
            AuthorizedRecordEntity(
                id = i.toLong(),
                serialCode = "W6-${i.toString().padStart(4, '0')}",
                fullNameBn = "নাগরিক নমুনা $i",
                guardianNameBn = "পিতা নমুনা $i",
                areaId = 1L,
                areaNameBn = "উত্তর পাড়া",
                householdNo = "${(i % 200) + 1}",
                referenceMasked = "****${i.toString().takeLast(4)}",
                motherNameBn = "মাতা নমুনা $i",
                addressBn = "উত্তর পাড়া, ৬ নং ওয়ার্ড",
                isSynthetic = true,
                createdAt = 1000L,
                updatedAt = 1000L
            )
        }

        val t0 = System.nanoTime()
        val a4Portrait = planListPages(records, recordsPerPage = 10, pageSizeCode = "A4", orientationCode = "PORTRAIT")
        val a4Landscape = planListPages(records, recordsPerPage = 10, pageSizeCode = "A4", orientationCode = "LANDSCAPE")
        val a5Portrait = planListPages(records, recordsPerPage = 8, pageSizeCode = "A5", orientationCode = "PORTRAIT")
        val emptyPlan = planListPages(emptyList(), recordsPerPage = 10, pageSizeCode = "A4", orientationCode = "PORTRAIT")
        val planMs = (System.nanoTime() - t0) / 1_000_000.0

        assertEquals(1000, a4Portrait.pages.sumOf { it.size })
        assertEquals(1000, a4Landscape.pages.sumOf { it.size })
        assertEquals(1000, a5Portrait.pages.sumOf { it.size })
        assertEquals(1, emptyPlan.pages.size)
        assertTrue(emptyPlan.pages[0].isEmpty())

        // Measure real Bengali bitmap + ESC/POS raster encoding time
        val printer = registry.findDevice("vp_bt_escpos_80")!!.toDiscoveredPrinter()
        val t1 = System.nanoTime()
        val rendered = manager.renderer.renderForThermal(
            PrintDocumentInput("sc_j_thermal", "১০০০ রেকর্ড সারসংক্ষেপ", PrintDocumentType.ADMIN_REPORT, (1..30).joinToString("\n") { "ক্রমিক $it — নাগরিক নমুনা $it" }, preferredPaperWidthMm = 80),
            printer.capabilities
        ).getOrThrow()
        val encoded = manager.renderer.encodeEscPosRaster(rendered.rasterPages, autoCut = true)
        val thermalMs = (System.nanoTime() - t1) / 1_000_000.0

        assertTrue(encoded.isNotEmpty())
        assertTrue(rendered.pageCount >= 1)
        assertFalse(encoded.size > 16 * 1024 * 1024)
        println("PERF_SCENARIO_J plan1000Ms=$planMs a4PortraitPages=${a4Portrait.pages.size} a4LandscapePages=${a4Landscape.pages.size} a5Pages=${a5Portrait.pages.size} thermal30LinesMs=$thermalMs thermalBytes=${encoded.size} thermalSlices=${rendered.pageCount}")
    }
}
