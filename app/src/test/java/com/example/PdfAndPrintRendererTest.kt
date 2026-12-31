package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.AuthorizedRecordEntity
import com.example.data.pdf.planListPages
import com.example.printer.renderer.UniversalPrintRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfAndPrintRendererTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun sampleRecord(i: Int) = AuthorizedRecordEntity(
        serialCode = "W6-${i.toString().padStart(4, '0')}",
        fullNameBn = "নমুনা সদস্য $i",
        guardianNameBn = "অভিভাবক $i",
        fatherNameBn = "অভিভাবক $i",
        motherNameBn = "মাতা $i",
        areaId = 1L,
        areaNameBn = "পদুঘর",
        householdNo = "হোল্ডিং-$i",
        addressBn = "পদুঘর, ৬ নং ওয়ার্ড",
        referenceMasked = "****${(i % 10000).toString().padStart(4, '0')}"
    )

    @Test
    fun planListPages_handlesEmptyCustomAndLarge1000RecordDatasetFast() {
        val emptyPlan = planListPages(emptyList(), recordsPerPage = 8, pageSizeCode = "A4", orientationCode = "PORTRAIT")
        assertEquals(1, emptyPlan.pages.size)
        assertTrue(emptyPlan.pages.first().isEmpty())

        val startMs = System.currentTimeMillis()
        val thousand = (1..1000).map(::sampleRecord)
        val plan = planListPages(thousand, recordsPerPage = 10, pageSizeCode = "A4", orientationCode = "PORTRAIT")
        val elapsedMs = System.currentTimeMillis() - startMs

        assertEquals(1000, plan.pages.sumOf { it.size })
        assertTrue("1000-record layout planning should complete well under 1s (was ${elapsedMs}ms)", elapsedMs < 1000L)

        val customLandscape = planListPages(
            records = thousand.take(20),
            recordsPerPage = 6,
            pageSizeCode = "CUSTOM",
            orientationCode = "LANDSCAPE",
            customWidthMm = 180,
            customHeightMm = 260
        )
        assertTrue("Landscape width must exceed height", customLandscape.pageWidthPt > customLandscape.pageHeightPt)
    }

    @Test
    fun monochromeRaster_packsMsbFirstAndEncodesProtocolHeadersCorrectly() {
        val renderer = UniversalPrintRenderer(context)
        val bmp = createBitmap(16, 4).apply {
            eraseColor(Color.WHITE)
            // Leftmost pixel black -> bit 0x80 set in byte 0
            setPixel(0, 0, Color.BLACK)
            // 9th pixel black -> bit 0x80 set in byte 1
            setPixel(8, 0, Color.BLACK)
        }
        val raster = renderer.bitmapToMonochromeRaster(bmp, useDithering = false)
        assertEquals(16, raster.widthPx)
        assertEquals(4, raster.heightPx)
        assertEquals(2, raster.widthBytes)
        assertEquals(0x80.toByte(), raster.packedBits[0])
        assertEquals(0x80.toByte(), raster.packedBits[1])

        val escPos = renderer.encodeEscPosRaster(listOf(raster), autoCut = true)
        // ESC @ init
        assertEquals(0x1B.toByte(), escPos[0])
        assertEquals(0x40.toByte(), escPos[1])
        // GS v 0 raster command
        assertEquals(0x1D.toByte(), escPos[2])
        assertEquals(0x76.toByte(), escPos[3])
        assertEquals(0x30.toByte(), escPos[4])
        // Ends with partial cut GS V 66 0
        assertEquals(0x1D.toByte(), escPos[escPos.size - 4])
        assertEquals(0x56.toByte(), escPos[escPos.size - 3])

        val tspl = renderer.encodeTsplBitmap(listOf(raster), paperWidthMm = 58).toString(Charsets.US_ASCII)
        assertTrue(tspl.startsWith("SIZE 58 mm,"))
        assertTrue(tspl.contains("BITMAP 0,0,2,4,0,"))
        assertTrue(tspl.endsWith("PRINT 1,1\r\n"))

        val zpl = renderer.encodeZplGraphic(listOf(raster)).toString(Charsets.US_ASCII)
        assertTrue(zpl.startsWith("^XA^FO0,0^GFA,8,8,2,"))
        assertTrue(zpl.endsWith("^XZ\r\n"))

        val cpcl = renderer.encodeCpclGraphic(listOf(raster)).toString(Charsets.US_ASCII)
        assertTrue(cpcl.startsWith("! 0 200 200 "))
        assertTrue(cpcl.contains("EG 2 4 0 0 "))
        assertTrue(cpcl.endsWith("FORM\r\nPRINT\r\n"))

        bmp.recycle()
    }
}
