package com.example

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.WardDatabase
import com.example.printer.data.PrinterProfileRepository
import com.example.printer.domain.BengaliRenderingMode
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.FallbackRoute
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrintJobState
import com.example.printer.domain.PrinterCapabilities
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.VerifiedPrinterProfile
import com.example.printer.renderer.MonochromeRaster
import com.example.printer.renderer.PrinterProtocolValidator
import com.example.printer.renderer.UniversalPrintRenderer
import com.example.printer.transport.BluetoothBleTransport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrinterProtocolAndBengaliTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val renderer: UniversalPrintRenderer get() = UniversalPrintRenderer(context)

    private fun sampleRaster(w: Int = 16, h: Int = 8): MonochromeRaster {
        val bmp = createBitmap(w, h).apply {
            eraseColor(Color.WHITE)
            setPixel(0, 0, Color.BLACK)
            setPixel(w - 1, h - 1, Color.BLACK)
        }
        val r = renderer.bitmapToMonochromeRaster(bmp, useDithering = false)
        bmp.recycle()
        return r
    }

    @Test
    fun protocolValidator_acceptsValidAndRejectsMalformedOrMismatchedPayloads() {
        val r = sampleRaster()
        val escPos = renderer.encodeEscPosRaster(listOf(r), autoCut = true)
        val tspl = renderer.encodeTsplBitmap(listOf(r), 58)
        val zpl = renderer.encodeZplGraphic(listOf(r))
        val cpcl = renderer.encodeCpclGraphic(listOf(r))

        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.ESC_POS, escPos).isSuccess)
        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.TSPL, tspl).isSuccess)
        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.ZPL, zpl).isSuccess)
        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.CPCL, cpcl).isSuccess)

        // Mismatched / corrupted / empty / unknown
        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.ESC_POS, byteArrayOf()).isFailure)
        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.ESC_POS, zpl).isFailure)
        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.TSPL, escPos).isFailure)
        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.ZPL, cpcl).isFailure)
        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.CPCL, tspl).isFailure)
        assertTrue(PrinterProtocolValidator.validate(PrinterProtocol.UNKNOWN, escPos).isFailure)
    }

    @Test
    fun encoders_validateRasterBoundsAndClampTsplWidth() {
        assertTrue(runCatching { renderer.encodeEscPosRaster(emptyList()) }.isFailure)
        assertTrue(runCatching { renderer.encodeTsplBitmap(emptyList(), 58) }.isFailure)
        assertTrue(runCatching { renderer.encodeZplGraphic(emptyList()) }.isFailure)
        assertTrue(runCatching { renderer.encodeCpclGraphic(emptyList()) }.isFailure)

        val badRaster = MonochromeRaster(widthPx = 16, heightPx = 4, widthBytes = 2, packedBits = ByteArray(3))
        assertTrue(runCatching { renderer.encodeEscPosRaster(listOf(badRaster)) }.isFailure)
        assertTrue(runCatching { renderer.encodeTsplBitmap(listOf(badRaster), 58) }.isFailure)
        assertTrue(runCatching { renderer.encodeZplGraphic(listOf(badRaster)) }.isFailure)
        assertTrue(runCatching { renderer.encodeCpclGraphic(listOf(badRaster)) }.isFailure)

        val good = sampleRaster()
        val clampedLow = renderer.encodeTsplBitmap(listOf(good), -50).toString(Charsets.US_ASCII)
        val clampedHigh = renderer.encodeTsplBitmap(listOf(good), 999).toString(Charsets.US_ASCII)
        assertTrue(clampedLow.startsWith("SIZE 32 mm,"))
        assertTrue(clampedHigh.startsWith("SIZE 210 mm,"))
    }

    @Test
    fun normalizeBengali_stripsControlInjectionWhilePreservingZwjZwnjAndConjuncts() {
        val raw = "হ্যালো\u001B@\u0000\u001DV\r\nর\u200D্যাপ ও আ\u200Cক\tক্ষ ত্র জ্ঞ শ্র ন্ত্র স্ত্র ০১২৩৪৫৬৭৮৯\u007F"
        val clean = renderer.normalizeBengaliForPrint(raw)

        // Control chars stripped (ESC, NUL, GS, DEL, raw \r)
        assertFalse(clean.contains('\u001B'))
        assertFalse(clean.contains('\u0000'))
        assertFalse(clean.contains('\u001D'))
        assertFalse(clean.contains('\u007F'))
        assertFalse(clean.contains('\r'))

        // Shaping chars & conjuncts preserved
        assertTrue(clean.contains('\u200D'))
        assertTrue(clean.contains('\u200C'))
        assertTrue(clean.contains("র\u200D্যাপ"))
        assertTrue(clean.contains("ক্ষ ত্র জ্ঞ শ্র ন্ত্র স্ত্র"))
        assertTrue(clean.contains("০১২৩৪৫৬৭৮৯"))
    }

    @Test
    fun lineBoundaryPagination_neverSlicesLinesAndCoversAllLinesExactlyOnce() {
        val text = (1..60).joinToString("\n") { "লাইন $it: যুক্তাক্ষর ক্ষ ত্র জ্ঞ শ্র বাংলা ও English Mixed" }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, 400).build()

        val pages = renderer.computeLineBoundaryPages(layout, usableHeightPx = 120f)
        assertTrue("Expected multi-page split", pages.size > 1)
        assertEquals(0, pages.first().first)
        assertEquals(layout.lineCount - 1, pages.last().second)

        // Verify strictly contiguous non-overlapping ranges
        for (i in 1 until pages.size) {
            assertEquals(pages[i - 1].second + 1, pages[i].first)
        }
    }

    @Test
    fun targetWidthPx_handles58mm80mmAndA4Accurately() {
        assertEquals(384, renderer.targetWidthPx(PrinterCapabilities(paperWidthMm = 58), null))
        assertEquals(576, renderer.targetWidthPx(PrinterCapabilities(paperWidthMm = 80), null))
        assertEquals(595, renderer.targetWidthPx(PrinterCapabilities(paperWidthMm = 210), null))
        assertEquals(576, renderer.targetWidthPx(PrinterCapabilities(paperWidthMm = 58), 80))
    }

    @Test
    fun bleTransport_clampsMtuPayloadSafely() {
        val ble = BluetoothBleTransport(context)
        assertEquals(20, ble.computeSafePayloadSize(23))
        assertEquals(20, ble.computeSafePayloadSize(10))
        assertEquals(47, ble.computeSafePayloadSize(50))
        assertEquals(244, ble.computeSafePayloadSize(247))
        assertEquals(244, ble.computeSafePayloadSize(512))
    }

    @Test
    fun fileProvider_resolvesUniversalPrintPdfDirectoryAndPassThroughWorks() {
        runBlocking {
            val outDir = java.io.File(context.cacheDir, "universal_print_pdf").apply { mkdirs() }
            val pdfFile = java.io.File(outDir, "fp_verify_${System.currentTimeMillis()}.pdf").apply {
                writeText("%PDF-1.4\n%%EOF\n")
            }
            try {
                // Confirms PRN-01 fix: FileProvider resolves universal_print_pdf/ without crashing!
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                assertNotNull(uri)
                assertTrue(uri.toString().contains("universal_print_pdf"))

                // Pass-through for existing local PDF file avoids recreating PdfDocument
                val passThrough = renderer.renderToA4Pdf(
                    PrintDocumentInput(
                        id = "pdf_fp_test",
                        title = "৬ নং ওয়ার্ড টেস্ট রিপোর্ট",
                        type = PrintDocumentType.PDF,
                        localFilePath = pdfFile.absolutePath
                    )
                ).getOrThrow()
                assertEquals(pdfFile.absolutePath, passThrough.pdfFile?.absolutePath)
            } finally {
                pdfFile.delete()
            }
        }
    }

    @Test
    fun profileRepository_redactsRawMacAndIpFromHistoryAndSupportsRename() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = PrinterProfileRepository(db)
            val id = repo.saveProfile(
                VerifiedPrinterProfile(
                    displayName = "Original Name",
                    brand = "Xprinter",
                    model = "XP-80",
                    deviceIdentifier = "192.168.1.50:9100",
                    maskedIdentifier = "LAN-***.50",
                    transport = PrinterTransportType.WIFI_NETWORK,
                    protocol = PrinterProtocol.ESC_POS,
                    driverId = "driver_escpos_wifi_network",
                    driverVersion = "1.0.0",
                    paperWidthMm = 80,
                    printableWidthPx = 576,
                    dpi = 203,
                    supportedCommands = listOf("ESC @", "GS v 0"),
                    supportsImageRaster = true,
                    bengaliRenderingMode = BengaliRenderingMode.BITMAP_RASTER,
                    verificationStatus = CompatibilityLevel.PROTOCOL_COMPATIBLE
                )
            )
            repo.renameProfile(id, "অফিস প্রিন্টার ৮০")
            assertEquals("অফিস প্রিন্টার ৮০", repo.getProfilesOnce().first().displayName)

            repo.recordHistory(
                PrintJob(
                    jobId = "pj_redact_1",
                    documentTitle = "রিপোর্ট AA:BB:CC:DD:EE:FF",
                    documentType = PrintDocumentType.ADMIN_REPORT,
                    printerId = "p1",
                    printerName = "XP 192.168.1.50",
                    transport = PrinterTransportType.WIFI_NETWORK,
                    protocol = PrinterProtocol.ESC_POS,
                    driverId = "driver_escpos_wifi_network",
                    routeUsed = FallbackRoute.VERIFIED_DIRECT_DRIVER,
                    state = PrintJobState.FAILED,
                    messageBn = "সংযোগ ব্যর্থ: 192.168.1.50 / AA:BB:CC:DD:EE:FF"
                ),
                actorUid = "u_admin"
            )
            val h = repo.history.first().first()
            assertFalse(h.documentLabel.contains("AA:BB:CC:DD:EE:FF"))
            assertFalse(h.printerDisplayName.contains("192.168.1.50"))
            assertFalse(h.messageBn.contains("192.168.1.50"))
            assertFalse(h.messageBn.contains("AA:BB:CC:DD:EE:FF"))
        } finally {
            db.close()
        }
    }
}
