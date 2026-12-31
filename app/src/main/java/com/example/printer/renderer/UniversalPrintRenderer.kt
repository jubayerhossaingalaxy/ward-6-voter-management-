package com.example.printer.renderer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import com.example.R
import com.example.core.common.HashUtils
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrinterCapabilities
import com.example.printer.domain.PrinterProtocol
import com.example.printer.transport.PrinterPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

data class MonochromeRaster(
    val widthPx: Int,
    val heightPx: Int,
    val widthBytes: Int,
    val packedBits: ByteArray
)

data class RenderedPrintPayload(
    val pageBitmaps: List<Bitmap>,
    val rasterPages: List<MonochromeRaster>,
    val pdfFile: File? = null,
    val pageCount: Int
)

/**
 * Validates encoded raw printer command payloads before sending bytes to hardware.
 */
object PrinterProtocolValidator {
    fun validate(protocol: PrinterProtocol, bytes: ByteArray): Result<Unit> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("খালি প্রিন্ট পেলোড পাঠানো যাবে না।"))
        }
        if (bytes.size > PrinterPermissions.MAX_PRINT_PAYLOAD_BYTES) {
            return Result.failure(IllegalArgumentException("পেলোড সর্বোচ্চ সীমার (${PrinterPermissions.MAX_PRINT_PAYLOAD_BYTES} বাইট) চেয়ে বড়।"))
        }
        val valid = when (protocol) {
            PrinterProtocol.ESC_POS, PrinterProtocol.RAW_JETDIRECT ->
                bytes.size >= 10 &&
                    bytes[0] == 0x1B.toByte() && bytes[1] == 0x40.toByte() &&
                    bytes[2] == 0x1D.toByte() && bytes[3] == 0x76.toByte() && bytes[4] == 0x30.toByte()
            PrinterProtocol.TSPL -> {
                val head = bytes.copyOfRange(0, minOf(bytes.size, 64)).toString(Charsets.US_ASCII)
                val tail = bytes.copyOfRange(maxOf(0, bytes.size - 32), bytes.size).toString(Charsets.US_ASCII)
                head.startsWith("SIZE ") && head.contains("BITMAP ") && tail.contains("PRINT 1,1")
            }
            PrinterProtocol.ZPL -> {
                val s = bytes.toString(Charsets.US_ASCII)
                s.startsWith("^XA") && s.contains("^GFA,") && s.trimEnd().endsWith("^XZ")
            }
            PrinterProtocol.CPCL -> {
                val s = bytes.toString(Charsets.US_ASCII)
                s.startsWith("! 0 200 200 ") && s.contains("EG ") && s.trimEnd().endsWith("PRINT")
            }
            PrinterProtocol.IPP_PDF, PrinterProtocol.SYSTEM_PRINT_SERVICE, PrinterProtocol.MANUFACTURER_SDK -> true
            PrinterProtocol.UNKNOWN -> false
        }
        return if (valid) Result.success(Unit)
        else Result.failure(IllegalArgumentException("প্রোটোকল পেলোড যাচাই ব্যর্থ (${protocol.name})।"))
    }
}

/**
 * Universal document & Bengali text renderer.
 * Renders Bengali text via Android StaticLayout + bundled Hind Siliguri font so output
 * NEVER depends on a thermal printer's native Bengali ROM font.
 */
class UniversalPrintRenderer(private val context: Context) {

    private fun loadBengaliTypeface(): Typeface {
        return runCatching { ResourcesCompat.getFont(context, R.font.hind_siliguri) }
            .getOrNull() ?: Typeface.DEFAULT
    }

    /**
     * Normalizes line endings and strips unsafe ASCII control characters (preventing command injection)
     * while preserving Bengali shaping codepoints (ZWNJ U+200C and ZWJ U+200D).
     */
    fun normalizeBengaliForPrint(raw: String): String {
        val unified = raw.replace("\r\n", "\n").replace("\r", "\n")
        val sb = StringBuilder(unified.length)
        for (ch in unified) {
            when {
                ch == '\n' || ch == '\t' -> sb.append(ch)
                ch == '\u200C' || ch == '\u200D' -> sb.append(ch) // Preserve Bengali ZWNJ / ZWJ
                ch.code < 0x20 || ch.code == 0x7F -> Unit // Strip ESC, GS, NUL, DEL, etc.
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun targetWidthPx(capabilities: PrinterCapabilities, preferredPaperMm: Int?): Int {
        val mm = preferredPaperMm ?: capabilities.paperWidthMm
        return when {
            mm <= 58 -> 384
            mm in 59..80 -> 576
            mm >= 200 -> 595
            else -> ((mm * capabilities.dpi) / 25.4f).roundToInt().coerceIn(240, 832)
        }
    }

    suspend fun renderForThermal(
        input: PrintDocumentInput,
        capabilities: PrinterCapabilities
    ): Result<RenderedPrintPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val widthPx = targetWidthPx(capabilities, input.preferredPaperWidthMm)
            val rawPages = renderInputToBitmaps(input, widthPx)
            val splitPages = rawPages.flatMap { splitBitmapIfTall(it, maxSliceHeight = 640) }
            val rasters = splitPages.map { bitmapToMonochromeRaster(it, useDithering = true) }
            RenderedPrintPayload(
                pageBitmaps = splitPages,
                rasterPages = rasters,
                pageCount = rasters.size
            )
        }
    }

    suspend fun renderToA4Pdf(input: PrintDocumentInput): Result<RenderedPrintPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existingPdf = input.localFilePath?.let { File(it) }?.takeIf {
                    it.exists() && input.type == PrintDocumentType.PDF
                }
                if (existingPdf != null) {
                    val count = countPdfPages(existingPdf).coerceAtLeast(1)
                    return@runCatching RenderedPrintPayload(
                        pageBitmaps = emptyList(),
                        rasterPages = emptyList(),
                        pdfFile = existingPdf,
                        pageCount = count
                    )
                }

                val outDir = File(context.cacheDir, "universal_print_pdf").apply { mkdirs() }
                val outFile = File(outDir, "print_${System.currentTimeMillis()}.pdf")
                val pdf = PdfDocument()
                val pageWidth = 595
                val pageHeight = 842
                val margin = 32f
                val contentWidth = (pageWidth - (margin * 2)).toInt()
                val typeface = loadBengaliTypeface()
                val safeTitle = normalizeBengaliForPrint(input.title).ifBlank { "প্রশাসনিক নথি" }

                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = Typeface.create(typeface, Typeface.BOLD)
                    color = Color.BLACK
                    textSize = 15f
                }
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    color = Color.DKGRAY
                    textSize = 12f
                }
                val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    color = Color.GRAY
                    textSize = 10f
                }

                val totalPages: Int
                try {
                    val bitmaps = if (input.type in setOf(PrintDocumentType.PNG, PrintDocumentType.JPEG, PrintDocumentType.WEBP)) {
                        renderInputToBitmaps(input, contentWidth)
                    } else emptyList()

                    if (bitmaps.isNotEmpty()) {
                        val titleLayout = buildStaticLayout(safeTitle, titlePaint, contentWidth)
                        bitmaps.forEachIndexed { idx, bmp ->
                            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create())
                            page.canvas.drawColor(Color.WHITE)
                            page.canvas.withTranslation(margin, 24f) { titleLayout.draw(this) }
                            val topY = 24f + titleLayout.height + 12f
                            val availH = (pageHeight - topY - 40f).roundToInt().coerceAtLeast(1)
                            val scaledH = (bmp.height * (contentWidth.toFloat() / bmp.width.coerceAtLeast(1))).roundToInt()
                                .coerceAtMost(availH)
                            val scaled = bmp.scale(contentWidth, scaledH.coerceAtLeast(1))
                            page.canvas.drawBitmap(scaled, margin, topY, null)
                            if (scaled !== bmp) scaled.recycle()
                            bmp.recycle()
                            pdf.finishPage(page)
                        }
                    } else {
                        val content = normalizeBengaliForPrint(input.textContent).ifBlank { safeTitle }
                        val titleLayout = buildStaticLayout(safeTitle, titlePaint, contentWidth)
                        val bodyLayout = buildStaticLayout(content, bodyPaint, contentWidth)
                        val bodyTopY = 24f + titleLayout.height + 14f
                        val usableHeight = (pageHeight - bodyTopY - 44f).coerceAtLeast(80f)
                        val pageLineRanges = computeLineBoundaryPages(bodyLayout, usableHeight)
                        val pageCount = pageLineRanges.size.coerceAtMost(MAX_RENDER_PAGES)

                        for (p in 0 until pageCount) {
                            val (startLine, endLine) = pageLineRanges[p]
                            val sliceTop = bodyLayout.getLineTop(startLine)
                            val sliceBottom = bodyLayout.getLineBottom(endLine)
                            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, p + 1).create())
                            val canvas = page.canvas
                            canvas.drawColor(Color.WHITE)
                            canvas.withTranslation(margin, 24f) { titleLayout.draw(this) }
                            val clipBottom = (bodyTopY + (sliceBottom - sliceTop)).toInt().coerceAtMost(pageHeight - 36)
                            canvas.withClip(margin.toInt(), bodyTopY.toInt(), pageWidth - margin.toInt(), clipBottom) {
                                translate(margin, bodyTopY - sliceTop)
                                bodyLayout.draw(this)
                            }
                            canvas.drawText(
                                "পৃষ্ঠা ${HashUtils.toBengaliDigits(p + 1)} / ${HashUtils.toBengaliDigits(pageCount)}",
                                pageWidth - 110f,
                                pageHeight - 20f,
                                footerPaint
                            )
                            pdf.finishPage(page)
                        }
                    }
                    totalPages = pdf.pages.size.coerceAtLeast(1)
                    FileOutputStream(outFile).use { pdf.writeTo(it) }
                } finally {
                    pdf.close()
                }

                RenderedPrintPayload(
                    pageBitmaps = emptyList(),
                    rasterPages = emptyList(),
                    pdfFile = outFile,
                    pageCount = totalPages
                )
            }
        }

    /**
     * Groups StaticLayout lines into pages so NO Bengali glyph/conjunct/matra is ever sliced horizontally.
     */
    internal fun computeLineBoundaryPages(layout: StaticLayout, usableHeightPx: Float): List<Pair<Int, Int>> {
        if (layout.lineCount <= 0) return listOf(0 to 0)
        val ranges = mutableListOf<Pair<Int, Int>>()
        var pageStartLine = 0
        var pageStartY = layout.getLineTop(0)
        for (line in 0 until layout.lineCount) {
            val lineBottom = layout.getLineBottom(line)
            if (line > pageStartLine && (lineBottom - pageStartY) > usableHeightPx) {
                ranges.add(pageStartLine to (line - 1))
                pageStartLine = line
                pageStartY = layout.getLineTop(line)
            }
        }
        ranges.add(pageStartLine to (layout.lineCount - 1))
        return ranges
    }

    fun renderBengaliTextToBitmap(
        title: String,
        body: String,
        widthPx: Int
    ): Bitmap {
        val safeWidth = widthPx.coerceIn(240, 832)
        val padding = 12
        val textWidth = (safeWidth - padding * 2).coerceAtLeast(120)
        val typeface = loadBengaliTypeface()
        val safeTitle = normalizeBengaliForPrint(title)
        val safeBody = normalizeBengaliForPrint(body)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            color = Color.BLACK
            textSize = if (safeWidth <= 400) 22f else 26f
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = Color.BLACK
            textSize = if (safeWidth <= 400) 19f else 22f
        }

        val titleLayout = buildStaticLayout(safeTitle, titlePaint, textWidth)
        val bodyLayout = buildStaticLayout(safeBody, bodyPaint, textWidth)
        val totalHeight = (padding + titleLayout.height + 12 + bodyLayout.height + padding + 16).coerceAtLeast(64)

        val bitmap = createBitmap(safeWidth, totalHeight)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        canvas.withTranslation(padding.toFloat(), padding.toFloat()) {
            titleLayout.draw(this)
            translate(0f, (titleLayout.height + 6).toFloat())
            val linePaint = Paint().apply { color = Color.BLACK; strokeWidth = 2f }
            drawLine(0f, 0f, textWidth.toFloat(), 0f, linePaint)
            translate(0f, 8f)
            bodyLayout.draw(this)
        }

        return bitmap
    }

    fun renderPreviewText(input: PrintDocumentInput, capabilities: PrinterCapabilities): String {
        val header = "══ ${normalizeBengaliForPrint(input.title)} ══"
        val widthInfo = "${capabilities.paperWidthMm}mm (${targetWidthPx(capabilities, input.preferredPaperWidthMm)}px)"
        return buildString {
            appendLine(header)
            appendLine("মোড: ${capabilities.bengaliRenderingMode.labelBn} | $widthInfo")
            appendLine("ধরন: ${input.type.labelBn} | কপি: ${input.copies.coerceIn(1, 5)}")
            appendLine("────────────────────────")
            appendLine(normalizeBengaliForPrint(input.textContent).ifBlank { "[ছবি / PDF নথি প্রিভিউ]" })
        }
    }

    private fun decodeImageSafely(input: PrintDocumentInput, targetWidthPx: Int): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        when {
            input.localFilePath != null -> BitmapFactory.decodeFile(input.localFilePath, boundsOpts)
            input.uri != null -> context.contentResolver.openInputStream(input.uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            else -> error("ছবির উৎস পাওয়া যায়নি।")
        }
        var sampleSize = 1
        while (boundsOpts.outWidth > 0 && boundsOpts.outWidth / (sampleSize * 2) >= targetWidthPx) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return when {
            input.localFilePath != null -> BitmapFactory.decodeFile(input.localFilePath, decodeOpts)
            input.uri != null -> context.contentResolver.openInputStream(input.uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
            else -> null
        } ?: error("ছবি ডিকোড করা যায়নি।")
    }

    private fun renderInputToBitmaps(input: PrintDocumentInput, widthPx: Int): List<Bitmap> {
        return when (input.type) {
            PrintDocumentType.PNG, PrintDocumentType.JPEG, PrintDocumentType.WEBP -> {
                val decoded = decodeImageSafely(input, widthPx)
                val scaledH = ((decoded.height.toFloat() / decoded.width.coerceAtLeast(1)) * widthPx).roundToInt()
                    .coerceAtLeast(1)
                val scaled = decoded.scale(widthPx, scaledH)
                if (scaled !== decoded) decoded.recycle()
                listOf(scaled)
            }
            PrintDocumentType.PDF -> {
                val file = input.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                    ?: input.uri?.let { copyUriToCache(it) }
                    ?: error("PDF ফাইল পাওয়া যায়নি।")
                renderPdfToBitmaps(file, widthPx)
            }
            else -> {
                val body = input.textContent.ifBlank { input.title }
                listOf(renderBengaliTextToBitmap(input.title, body, widthPx))
            }
        }
    }

    private fun copyUriToCache(uri: android.net.Uri): File {
        val out = File(context.cacheDir, "print_import_${System.currentTimeMillis()}.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { input.copyTo(it) }
        } ?: error("PDF পড়া যায়নি।")
        return out
    }

    private fun renderPdfToBitmaps(file: File, widthPx: Int): List<Bitmap> {
        val results = mutableListOf<Bitmap>()
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val maxPages = minOf(renderer.pageCount, MAX_RENDER_PAGES)
                for (i in 0 until maxPages) {
                    renderer.openPage(i).use { page ->
                        val scale = widthPx.toFloat() / page.width.coerceAtLeast(1)
                        val h = (page.height * scale).roundToInt().coerceAtLeast(1)
                        val bmp = createBitmap(widthPx, h)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        results.add(bmp)
                    }
                }
            }
        }
        return results
    }

    private fun countPdfPages(file: File): Int = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { it.pageCount }
        }
    }.getOrDefault(1)

    private fun splitBitmapIfTall(src: Bitmap, maxSliceHeight: Int): List<Bitmap> {
        if (src.height <= maxSliceHeight) return listOf(src)
        val slices = mutableListOf<Bitmap>()
        var y = 0
        while (y < src.height) {
            val h = minOf(maxSliceHeight, src.height - y)
            slices.add(Bitmap.createBitmap(src, 0, y, src.width, h))
            y += h
        }
        if (!src.isRecycled) src.recycle()
        return slices
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(32))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.15f)
            .setIncludePad(true)
            .build()
    }

    /**
     * Converts ARGB bitmap into 1-bit monochrome packed bytes (MSB first, black=1)
     * with optional Floyd-Steinberg dithering for crisp images & Bengali glyphs.
     */
    fun bitmapToMonochromeRaster(source: Bitmap, useDithering: Boolean = true): MonochromeRaster {
        val w = source.width
        val h = source.height
        val widthBytes = (w + 7) / 8
        val gray = FloatArray(w * h)
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        for (i in pixels.indices) {
            val p = pixels[i]
            val r = Color.red(p)
            val g = Color.green(p)
            val b = Color.blue(p)
            val a = Color.alpha(p)
            gray[i] = if (a < 128) 255f else (0.299f * r + 0.587f * g + 0.114f * b)
        }

        val packed = ByteArray(widthBytes * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val old = gray[idx].coerceIn(0f, 255f)
                val isBlack = old < 160f
                val quantized = if (isBlack) 0f else 255f
                if (isBlack) {
                    val byteIdx = y * widthBytes + (x shr 3)
                    packed[byteIdx] = (packed[byteIdx].toInt() or (0x80 shr (x and 7))).toByte()
                }
                if (useDithering) {
                    val err = old - quantized
                    if (x + 1 < w) gray[idx + 1] += err * (7f / 16f)
                    if (y + 1 < h) {
                        if (x > 0) gray[idx + w - 1] += err * (3f / 16f)
                        gray[idx + w] += err * (5f / 16f)
                        if (x + 1 < w) gray[idx + w + 1] += err * (1f / 16f)
                    }
                }
            }
        }
        return MonochromeRaster(w, h, widthBytes, packed)
    }

    private fun validateRaster(r: MonochromeRaster) {
        require(r.widthPx > 0 && r.heightPx > 0 && r.widthBytes > 0) {
            "অবৈধ রাস্টার মাত্রা (${r.widthPx}x${r.heightPx})"
        }
        require(r.packedBits.size == r.widthBytes * r.heightPx) {
            "রাস্টার বাইট দৈর্ঘ্য অসামঞ্জস্যপূর্ণ (${r.packedBits.size} != ${r.widthBytes * r.heightPx})"
        }
    }

    private fun bytesToHexUpper(bytes: ByteArray): String {
        val hexChars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hexChars[i * 2] = HEX_ARRAY[v ushr 4]
            hexChars[i * 2 + 1] = HEX_ARRAY[v and 0x0F]
        }
        return String(hexChars)
    }

    /**
     * Verified ESC/POS GS v 0 raster image command builder.
     */
    fun encodeEscPosRaster(
        rasters: List<MonochromeRaster>,
        autoCut: Boolean = false
    ): ByteArray {
        require(rasters.isNotEmpty()) { "প্রিন্টের জন্য কোনো রাস্টার পৃষ্ঠা নেই।" }
        val out = ByteArrayOutputStream()
        // ESC @ (Initialize printer)
        out.write(byteArrayOf(0x1B, 0x40))
        rasters.forEach { r ->
            validateRaster(r)
            val xL = r.widthBytes and 0xFF
            val xH = (r.widthBytes shr 8) and 0xFF
            val yL = r.heightPx and 0xFF
            val yH = (r.heightPx shr 8) and 0xFF
            // GS v 0 m xL xH yL yH d1...dk
            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, xL.toByte(), xH.toByte(), yL.toByte(), yH.toByte()))
            out.write(r.packedBits)
        }
        // Feed 3 lines
        out.write(byteArrayOf(0x1B, 0x64, 0x03))
        if (autoCut) {
            // GS V 66 0 (Partial cut)
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        }
        return out.toByteArray()
    }

    fun encodeTsplBitmap(rasters: List<MonochromeRaster>, paperWidthMm: Int): ByteArray {
        require(rasters.isNotEmpty()) { "লেবেল প্রিন্টের জন্য কোনো রাস্টার নেই।" }
        val safeWidthMm = paperWidthMm.coerceIn(32, 210)
        val out = ByteArrayOutputStream()
        rasters.forEach { r ->
            validateRaster(r)
            val heightMm = ((r.heightPx * 25.4f) / 203f).roundToInt().coerceAtLeast(25)
            val header = "SIZE $safeWidthMm mm,$heightMm mm\r\nGAP 2 mm,0 mm\r\nCLS\r\n" +
                "BITMAP 0,0,${r.widthBytes},${r.heightPx},0,"
            out.write(header.toByteArray(Charsets.US_ASCII))
            // TSPL expects 0=black, 1=white -> invert bits
            val inverted = ByteArray(r.packedBits.size) { i -> r.packedBits[i].toInt().inv().toByte() }
            out.write(inverted)
            out.write("\r\nPRINT 1,1\r\n".toByteArray(Charsets.US_ASCII))
        }
        return out.toByteArray()
    }

    fun encodeZplGraphic(rasters: List<MonochromeRaster>): ByteArray {
        require(rasters.isNotEmpty()) { "ZPL প্রিন্টের জন্য কোনো রাস্টার নেই।" }
        val sb = StringBuilder()
        rasters.forEach { r ->
            validateRaster(r)
            val totalBytes = r.packedBits.size
            val hex = bytesToHexUpper(r.packedBits)
            sb.append("^XA^FO0,0^GFA,$totalBytes,$totalBytes,${r.widthBytes},$hex^XZ\r\n")
        }
        return sb.toString().toByteArray(Charsets.US_ASCII)
    }

    fun encodeCpclGraphic(rasters: List<MonochromeRaster>): ByteArray {
        require(rasters.isNotEmpty()) { "CPCL প্রিন্টের জন্য কোনো রাস্টার নেই।" }
        val sb = StringBuilder()
        rasters.forEach { r ->
            validateRaster(r)
            val height = r.heightPx + 32
            val hex = bytesToHexUpper(r.packedBits)
            sb.append("! 0 200 200 $height 1\r\n")
            sb.append("EG ${r.widthBytes} ${r.heightPx} 0 0 $hex\r\n")
            sb.append("FORM\r\nPRINT\r\n")
        }
        return sb.toString().toByteArray(Charsets.US_ASCII)
    }

    companion object {
        const val MAX_RENDER_PAGES = 100
        private val HEX_ARRAY = "0123456789ABCDEF".toCharArray()
    }
}
