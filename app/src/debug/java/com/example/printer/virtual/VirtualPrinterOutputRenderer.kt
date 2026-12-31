package com.example.printer.virtual

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.max

/**
 * Reconstructs human-readable receipt/label previews, hex dumps, SHA-256 digests,
 * and pixel-level rendering diagnostics strictly from captured raw printer bytes.
 */
object VirtualPrinterOutputRenderer {

    private val HEX = "0123456789ABCDEF".toCharArray()

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val out = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            out[i * 2] = HEX[v ushr 4]
            out[i * 2 + 1] = HEX[v and 0x0F]
        }
        return String(out)
    }

    fun formatHexDump(bytes: ByteArray, maxBytes: Int = 256): String {
        val limit = minOf(bytes.size, maxBytes)
        val sb = StringBuilder()
        var offset = 0
        while (offset < limit) {
            sb.append(String.format("%04X: ", offset))
            val end = minOf(offset + 16, limit)
            for (i in offset until end) {
                val v = bytes[i].toInt() and 0xFF
                sb.append(HEX[v ushr 4]).append(HEX[v and 0x0F]).append(' ')
            }
            val pad = (offset + 16) - end
            repeat(pad) { sb.append("   ") }
            sb.append(" ")
            for (i in offset until end) {
                val c = bytes[i].toInt() and 0xFF
                sb.append(if (c in 0x20..0x7E) c.toChar() else '.')
            }
            sb.append('\n')
            offset += 16
        }
        if (bytes.size > maxBytes) {
            sb.append("... (${bytes.size - maxBytes} more bytes truncated in preview)")
        }
        return sb.toString().trimEnd()
    }

    fun formatAsciiPreview(bytes: ByteArray, maxBytes: Int = 512): String {
        val limit = minOf(bytes.size, maxBytes)
        val sb = StringBuilder(limit)
        for (i in 0 until limit) {
            val c = bytes[i].toInt() and 0xFF
            when {
                c == 0x0A -> sb.append('\n')
                c == 0x0D -> Unit
                c == 0x09 -> sb.append('\t')
                c == 0x1B -> sb.append("<ESC>")
                c == 0x1D -> sb.append("<GS>")
                c == 0x10 -> sb.append("<DLE>")
                c in 0x20..0x7E -> sb.append(c.toChar())
                else -> sb.append('.')
            }
        }
        if (bytes.size > maxBytes) {
            sb.append("\n... (${bytes.size - maxBytes} more bytes)")
        }
        return sb.toString()
    }

    /**
     * Decodes MSB-first 1-bit packed monochrome bytes (1=black, 0=white) into an ARGB_8888 Bitmap.
     * Used by virtual parsers to prove encoded byte streams decode back to legible pixels.
     */
    fun decodePackedBitsToBitmap(
        widthPx: Int,
        heightPx: Int,
        widthBytes: Int,
        packedBits: ByteArray,
        invertBits: Boolean = false
    ): Bitmap? {
        if (widthPx <= 0 || heightPx <= 0 || widthBytes <= 0) return null
        if (widthPx > 2048 || heightPx > 4096) return null
        if (packedBits.size < widthBytes * heightPx) return null
        return runCatching {
            val pixels = IntArray(widthPx * heightPx)
            for (y in 0 until heightPx) {
                val rowStart = y * widthBytes
                for (x in 0 until widthPx) {
                    val b = packedBits[rowStart + (x shr 3)].toInt() and 0xFF
                    val rawBit = (b ushr (7 - (x and 7))) and 1
                    val isBlack = if (invertBits) rawBit == 0 else rawBit == 1
                    pixels[y * widthPx + x] = if (isBlack) Color.BLACK else Color.WHITE
                }
            }
            val bmp = createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            bmp.setPixels(pixels, 0, widthPx, 0, 0, widthPx, heightPx)
            bmp
        }.getOrNull()
    }

    fun computeMetrics(bitmap: Bitmap): RenderMetrics {
        val w = bitmap.width
        val h = bitmap.height
        val total = w * h
        if (total == 0) {
            return RenderMetrics(w, h, 0, 0, 0f, 0, 0, 0, 0, false)
        }
        val pixels = IntArray(total)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var nonWhite = 0
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val p = pixels[row + x]
                val lum = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
                if (lum < 245) {
                    nonWhite++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val clipped = if (nonWhite == 0) false else (minX == 0 || minY == 0 || maxX == w - 1 || maxY == h - 1)
        val pct = (nonWhite.toFloat() / total.toFloat()) * 100f
        return RenderMetrics(
            widthPx = w,
            heightPx = h,
            nonWhitePixels = nonWhite,
            totalPixels = total,
            inkCoveragePercent = pct,
            minX = if (nonWhite == 0) 0 else minX,
            minY = if (nonWhite == 0) 0 else minY,
            maxX = if (nonWhite == 0) 0 else maxX,
            maxY = if (nonWhite == 0) 0 else maxY,
            clippedEdgeDetected = clipped
        )
    }

    /**
     * Compares an original packed monochrome bit array against a decoded round-trip bit array.
     * Returns match percentage in [0f, 100f].
     */
    fun comparePackedBits(expected: ByteArray, actual: ByteArray): Float {
        if (expected.isEmpty() || actual.isEmpty()) return 0f
        val minLen = minOf(expected.size, actual.size)
        val maxLen = max(expected.size, actual.size)
        var matchingBits = 0
        for (i in 0 until minLen) {
            val diff = (expected[i].toInt() xor actual[i].toInt()) and 0xFF
            matchingBits += 8 - Integer.bitCount(diff)
        }
        return (matchingBits.toFloat() / (maxLen * 8f)) * 100f
    }

    /**
     * Builds a composite virtual receipt/label preview Bitmap from parsed commands & rasters.
     */
    fun buildCompositePreviewBitmap(
        stream: ParsedCommandStream,
        paperWidthMm: Int,
        title: String
    ): Bitmap? {
        return runCatching {
            val headerH = 44
            val rasters = stream.decodedRasters.mapNotNull { it.bitmap }
            val textLines = stream.textLines + stream.barcodes.map { "[BARCODE] $it" } + stream.qrCodes.map { "[QR] $it" }
            val contentW = when {
                rasters.isNotEmpty() -> rasters.maxOf { it.width }.coerceIn(240, 832)
                paperWidthMm <= 58 -> 384
                paperWidthMm <= 80 -> 576
                else -> 600
            }
            val textBlockH = if (textLines.isNotEmpty()) (textLines.size * 22) + 20 else 0
            val rastersH = rasters.sumOf { it.height + 8 }
            val totalW = contentW + 24
            val totalH = (headerH + rastersH + textBlockH + 24).coerceIn(120, 4096)

            val out = createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(Color.rgb(245, 246, 244))

            // Paper sheet
            val paperPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
            val borderPaint = Paint().apply { color = Color.rgb(180, 190, 185); style = Paint.Style.STROKE; strokeWidth = 2f }
            canvas.drawRect(8f, 8f, (totalW - 8).toFloat(), (totalH - 8).toFloat(), paperPaint)
            canvas.drawRect(8f, 8f, (totalW - 8).toFloat(), (totalH - 8).toFloat(), borderPaint)

            val hdrPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(18, 68, 48)
                textSize = 14f
                isFakeBoldText = true
            }
            canvas.drawText(
                "$title • ${stream.protocol.name} • ${paperWidthMm}mm",
                16f,
                28f,
                hdrPaint
            )
            val dividerPaint = Paint().apply { color = Color.rgb(210, 218, 214); strokeWidth = 1f }
            canvas.drawLine(12f, 38f, (totalW - 12).toFloat(), 38f, dividerPaint)

            var y = headerH.toFloat()
            rasters.forEach { bmp ->
                val destLeft = 12
                val destTop = y.toInt()
                val drawW = minOf(bmp.width, contentW)
                val remainingH = (totalH - destTop - 16).coerceAtLeast(1)
                val drawH = minOf(bmp.height, remainingH)
                if (drawH > 0) {
                    canvas.drawBitmap(
                        bmp,
                        Rect(0, 0, drawW, drawH),
                        Rect(destLeft, destTop, destLeft + drawW, destTop + drawH),
                        null
                    )
                    y += drawH + 8f
                }
            }

            if (textLines.isNotEmpty() && y < totalH - 20) {
                val txtPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    textSize = 14f
                }
                textLines.forEach { line ->
                    if (y < totalH - 16) {
                        canvas.drawText(line.take(64), 16f, y + 14f, txtPaint)
                        y += 22f
                    }
                }
            }
            out
        }.getOrNull()
    }

    fun buildTextSummary(stream: ParsedCommandStream, rawSize: Int, paperWidthMm: Int): String = buildString {
        appendLine("Protocol: ${stream.protocol.name} | Paper: ${paperWidthMm}mm | Raw: $rawSize bytes")
        appendLine("Commands: ${stream.commands.size} (${stream.supportedCount} supported, ${stream.unsupportedCount} unsupported)")
        if (stream.labelWidthMm != null || stream.labelHeightMm != null) {
            appendLine("Label Size: ${stream.labelWidthMm ?: "?"}mm x ${stream.labelHeightMm ?: "?"}mm (Gap: ${stream.gapMm ?: 0}mm)")
        }
        appendLine("Decoded Rasters: ${stream.decodedRasters.size} | Copies: ${stream.copies} | Valid: ${stream.isValid}")
        if (stream.textLines.isNotEmpty()) {
            appendLine("Text Lines (${stream.textLines.size}): ${stream.textLines.take(5).joinToString(" | ")}")
        }
        if (stream.barcodes.isNotEmpty()) {
            appendLine("Barcodes: ${stream.barcodes.joinToString(", ")}")
        }
        if (stream.qrCodes.isNotEmpty()) {
            appendLine("QR Codes: ${stream.qrCodes.joinToString(", ")}")
        }
        if (stream.warnings.isNotEmpty()) {
            appendLine("Warnings (${stream.warnings.size}):")
            stream.warnings.take(10).forEach { appendLine("  - $it") }
        }
        if (!stream.errorSummary.isNullOrBlank()) {
            appendLine("Error: ${stream.errorSummary}")
        }
    }.trimEnd()

    fun saveCaptureArtifacts(capture: PrintOutputCapture, outputDir: File, baseName: String): List<File> {
        outputDir.mkdirs()
        val saved = mutableListOf<File>()
        val ext = when (capture.protocol) {
            com.example.printer.domain.PrinterProtocol.TSPL,
            com.example.printer.domain.PrinterProtocol.ZPL,
            com.example.printer.domain.PrinterProtocol.CPCL -> "txt"
            else -> "bin"
        }
        val rawFile = File(outputDir, "$baseName.$ext")
        rawFile.writeBytes(capture.rawBytes)
        saved.add(rawFile)

        val metaFile = File(outputDir, "$baseName.summary.txt")
        metaFile.writeText(
            buildString {
                appendLine("Capture ID: ${capture.captureId}")
                appendLine("Printer: ${capture.printerName} (${capture.transport})")
                appendLine("SHA-256: ${capture.sha256Hex}")
                appendLine("Expected Bytes: ${capture.expectedByteCount} | Received Bytes: ${capture.receivedByteCount}")
                appendLine("Truncated: ${capture.truncated} | Corrupted: ${capture.corrupted}")
                appendLine(capture.renderedTextSummary)
                capture.renderMetrics?.let { m ->
                    appendLine("Render Metrics: ${m.widthPx}x${m.heightPx} px, ink=${"%.2f".format(m.inkCoveragePercent)}%, bbox=(${m.minX},${m.minY})-(${m.maxX},${m.maxY}), clipped=${m.clippedEdgeDetected}")
                }
            }
        )
        saved.add(metaFile)

        capture.previewBitmap?.let { bmp ->
            val pngFile = File(outputDir, "$baseName.preview.png")
            runCatching {
                FileOutputStream(pngFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                saved.add(pngFile)
            }
        }
        return saved
    }
}
