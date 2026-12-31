package com.example

import com.example.printer.renderer.MonochromeRaster
import com.example.printer.renderer.UniversalPrintRenderer
import com.example.printer.virtual.CpclCommandParser
import com.example.printer.virtual.EscPosCommandParser
import com.example.printer.virtual.TsplCommandParser
import com.example.printer.virtual.VirtualPrinterOutputRenderer
import com.example.printer.virtual.ZplCommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.test.core.app.ApplicationProvider

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VirtualProtocolParsersAndGoldenTest {

    private fun loadFixture(name: String): ByteArray {
        val stream = javaClass.classLoader!!.getResourceAsStream("printer/fixtures/$name")
        assertNotNull("Missing golden fixture: $name", stream)
        return stream!!.use { it.readBytes() }
    }

    @Test
    fun `escpos golden basic receipt parses init alignment bold underline barcode drawer and cut`() {
        val raw = loadFixture("escpos-basic-receipt.bin")
        val parsed = EscPosCommandParser.parse(raw)
        assertTrue("Expected valid ESC/POS stream: ${parsed.warnings}", parsed.isValid)
        assertEquals(0, parsed.unsupportedCount)
        assertTrue(parsed.commands.any { it.opcode == "ESC @" })
        assertTrue(parsed.commands.any { it.opcode == "ESC a" && it.params["align"] == "CENTER" })
        assertTrue(parsed.commands.any { it.opcode == "ESC E" && it.params["enabled"] == "true" })
        assertTrue(parsed.commands.any { it.opcode == "ESC -" && it.params["mode"] == "1" })
        assertTrue(parsed.commands.any { it.opcode == "GS !" && it.params["size"] == "2x2" })
        assertTrue(parsed.commands.any { it.opcode == "ESC p" })
        assertTrue(parsed.commands.any { it.opcode == "GS V" && it.params["type"] == "FEED_AND_PARTIAL" })
        assertEquals(listOf("TYPE_4:012345"), parsed.barcodes)
        assertTrue(parsed.textLines.any { it.contains("WARD 6 OFFICE") })
        assertTrue(parsed.textLines.any { it.contains("Receipt #0123") })
    }

    @Test
    fun `escpos golden 58mm and 80mm rasters decode exact pixel dimensions and patterns`() {
        val raw58 = loadFixture("escpos-58mm-raster.bin")
        val parsed58 = EscPosCommandParser.parse(raw58)
        assertTrue(parsed58.isValid)
        assertEquals(384, parsed58.widthPx)
        assertEquals(4, parsed58.heightPx)
        assertEquals(1, parsed58.decodedRasters.size)
        assertEquals(0xAA.toByte(), parsed58.decodedRasters[0].packedBits[0])
        assertEquals(0x55.toByte(), parsed58.decodedRasters[0].packedBits[48])
        assertNotNull(parsed58.decodedRasters[0].bitmap)

        val raw80 = loadFixture("escpos-80mm-raster.bin")
        val parsed80 = EscPosCommandParser.parse(raw80)
        assertTrue(parsed80.isValid)
        assertEquals(576, parsed80.widthPx)
        assertEquals(4, parsed80.heightPx)
        assertTrue(parsed80.commands.any { it.opcode == "GS V" && it.params["type"] == "FEED_AND_PARTIAL" })
    }

    @Test
    fun `escpos parser flags truncated raster unsupported commands and invalid dimensions`() {
        // Unsupported ESC 0x7A
        val unsupported = byteArrayOf(0x1B, 0x40, 0x1B, 0x7A)
        val uParsed = EscPosCommandParser.parse(unsupported)
        assertTrue(uParsed.unsupportedCount >= 1)
        assertTrue(uParsed.warnings.any { it.contains("Unsupported") })

        // Truncated GS v 0 payload (says 4x2 = 8 bytes, provides only 2)
        val truncated = byteArrayOf(0x1B, 0x40, 0x1D, 0x76, 0x30, 0x00, 0x04, 0x00, 0x02, 0x00, 0xFF.toByte(), 0xAA.toByte())
        val tParsed = EscPosCommandParser.parse(truncated)
        assertFalse(tParsed.isValid)
        assertTrue(tParsed.warnings.any { it.contains("Truncated") })

        // Empty payload
        assertFalse(EscPosCommandParser.parse(ByteArray(0)).isValid)
    }

    @Test
    fun `tspl golden label and binary bitmap fixtures parse accurately with bit inversion check`() {
        val textLabel = loadFixture("tspl-basic-label.txt")
        val parsedText = TsplCommandParser.parse(textLabel)
        assertTrue(parsedText.isValid)
        assertEquals(50, parsedText.labelWidthMm)
        assertEquals(30, parsedText.labelHeightMm)
        assertEquals(2, parsedText.gapMm)
        assertEquals(1, parsedText.copies)
        assertEquals(listOf("WARD 6 OFFICE"), parsedText.textLines)
        assertEquals(listOf("0123456789"), parsedText.barcodes)
        assertEquals(listOf("WARD6-TEST-01"), parsedText.qrCodes)

        val binLabel = loadFixture("tspl-binary-bitmap.bin")
        val parsedBin = TsplCommandParser.parse(binLabel)
        assertTrue("TSPL binary failed: ${parsedBin.warnings}", parsedBin.isValid)
        assertEquals(16, parsedBin.widthPx)
        assertEquals(2, parsedBin.heightPx)
        // Stored bits 0x0F inverted -> 0xF0 (black=1 normalized)
        assertEquals(0xF0.toByte(), parsedBin.decodedRasters[0].packedBits[0])
        assertEquals(0x0F.toByte(), parsedBin.decodedRasters[0].packedBits[1])

        // Missing PRINT terminator -> invalid
        val noPrint = "SIZE 50 mm,30 mm\r\nCLS\r\n".toByteArray(Charsets.US_ASCII)
        assertFalse(TsplCommandParser.parse(noPrint).isValid)
    }

    @Test
    fun `zpl golden label fixture parses dimensions text barcode qr graphic and copies`() {
        val raw = loadFixture("zpl-basic-label.txt")
        val parsed = ZplCommandParser.parse(raw)
        assertTrue("ZPL failed: ${parsed.warnings}", parsed.isValid)
        assertEquals(400, parsed.widthPx)
        assertEquals(242, parsed.heightPx) // 240 from ^LL + 2 rows from ^GFA
        assertEquals(2, parsed.copies)
        assertTrue(parsed.textLines.contains("WARD 6 OFFICE"))
        assertTrue(parsed.barcodes.contains("0123456789"))
        assertTrue(parsed.qrCodes.contains("WARD6-ZPL-01"))
        assertEquals(1, parsed.decodedRasters.size)
        assertEquals(0xF0.toByte(), parsed.decodedRasters[0].packedBits[0])

        // Missing ^XZ and invalid hex -> invalid
        assertFalse(ZplCommandParser.parse("^XA^FO0,0^GFA,4,4,2,ZZZZ".toByteArray(Charsets.US_ASCII)).isValid)
    }

    @Test
    fun `cpcl golden label fixture parses header text barcode graphics and print terminator`() {
        val raw = loadFixture("cpcl-basic-label.txt")
        val parsed = CpclCommandParser.parse(raw)
        assertTrue("CPCL failed: ${parsed.warnings}", parsed.isValid)
        assertEquals(16, parsed.widthPx)
        assertEquals(120, parsed.heightPx)
        assertEquals(1, parsed.copies)
        assertTrue(parsed.textLines.contains("WARD 6 OFFICE"))
        assertTrue(parsed.barcodes.contains("0123456789"))
        assertEquals(1, parsed.decodedRasters.size)
        assertEquals(0xFF.toByte(), parsed.decodedRasters[0].packedBits[0])
        assertEquals(0x55.toByte(), parsed.decodedRasters[0].packedBits[3])

        // Missing PRINT -> invalid
        assertFalse(CpclCommandParser.parse("! 0 200 200 120 1\r\nFORM\r\n".toByteArray(Charsets.US_ASCII)).isValid)
    }

    @Test
    fun `production encoders round-trip 100 percent bit-identical through all four virtual parsers`() {
        val renderer = UniversalPrintRenderer(ApplicationProvider.getApplicationContext())
        val widthBytes = 4 // 32 px
        val heightPx = 6
        val sourceBits = ByteArray(widthBytes * heightPx) { i -> ((i * 37 + 0x5A) and 0xFF).toByte() }
        val raster = MonochromeRaster(widthBytes * 8, heightPx, widthBytes, sourceBits)

        // ESC/POS round-trip
        val escBytes = renderer.encodeEscPosRaster(listOf(raster), autoCut = true)
        val escParsed = EscPosCommandParser.parse(escBytes)
        assertTrue(escParsed.isValid)
        assertEquals(100f, VirtualPrinterOutputRenderer.comparePackedBits(sourceBits, escParsed.decodedRasters[0].packedBits), 0.001f)

        // TSPL round-trip
        val tsplBytes = renderer.encodeTsplBitmap(listOf(raster), paperWidthMm = 58)
        val tsplParsed = TsplCommandParser.parse(tsplBytes)
        assertTrue(tsplParsed.isValid)
        assertEquals(100f, VirtualPrinterOutputRenderer.comparePackedBits(sourceBits, tsplParsed.decodedRasters[0].packedBits), 0.001f)

        // ZPL round-trip
        val zplBytes = renderer.encodeZplGraphic(listOf(raster))
        val zplParsed = ZplCommandParser.parse(zplBytes)
        assertTrue(zplParsed.isValid)
        assertEquals(100f, VirtualPrinterOutputRenderer.comparePackedBits(sourceBits, zplParsed.decodedRasters[0].packedBits), 0.001f)

        // CPCL round-trip
        val cpclBytes = renderer.encodeCpclGraphic(listOf(raster))
        val cpclParsed = CpclCommandParser.parse(cpclBytes)
        assertTrue(cpclParsed.isValid)
        assertEquals(100f, VirtualPrinterOutputRenderer.comparePackedBits(sourceBits, cpclParsed.decodedRasters[0].packedBits), 0.001f)
    }

    @Test
    fun `unsupported unknown commands are flagged explicitly in all label parsers`() {
        val tsplUnknown = "SIZE 50 mm,30 mm\r\nFOOBAR 123\r\nPRINT 1,1\r\n".toByteArray(Charsets.US_ASCII)
        assertTrue(TsplCommandParser.parse(tsplUnknown).unsupportedCount >= 1)

        val zplUnknown = "^XA^ZZZ999^XZ".toByteArray(Charsets.US_ASCII)
        assertTrue(ZplCommandParser.parse(zplUnknown).unsupportedCount >= 1)

        val cpclUnknown = "! 0 200 200 60 1\r\nBADCMD 1\r\nPRINT\r\n".toByteArray(Charsets.US_ASCII)
        assertTrue(CpclCommandParser.parse(cpclUnknown).unsupportedCount >= 1)
    }
}
