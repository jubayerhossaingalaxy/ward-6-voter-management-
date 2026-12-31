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
 * Universal document & Bengali text renderer.
 * Renders Bengali text via Android StaticLayout + bundled Hind Siliguri font so output
 * NEVER depends on a thermal printer's native Bengali ROM font.
 */
class UniversalPrintRenderer(private val context: Context) {

    private fun loadBengaliTypeface(): Typeface {
        return runCatching { ResourcesCompat.getFont(context, R.font.hind_siliguri) }
            .getOrNull() ?: Typeface.DEFAULT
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
                val typeface = loadBengaliTypeface()

                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = Typeface.create(typeface, Typeface.BOLD)
                    color = Color.BLACK
                    textSize = 16f
                }
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    color = Color.DKGRAY
                    textSize = 12f
                }

                val bitmaps = if (input.type in setOf(PrintDocumentType.PNG, PrintDocumentType.JPEG, PrintDocumentType.WEBP)) {
                    renderInputToBitmaps(input, pageWidth - 64)
                } else emptyList()

                if (bitmaps.isNotEmpty()) {
                    bitmaps.forEachIndexed { idx, bmp ->
                        val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create())
                        page.canvas.drawColor(Color.WHITE)
                        page.canvas.drawText(input.title, 32f, 40f, titlePaint)
                        val scaledH = (bmp.height * ((pageWidth - 64f) / bmp.width.coerceAtLeast(1))).roundToInt()
                            .coerceAtMost(pageHeight - 120)
                        val scaled = bmp.scale(pageWidth - 64, scaledH.coerceAtLeast(1))
                        page.canvas.drawBitmap(scaled, 32f, 60f, null)
                        if (scaled !== bmp) scaled.recycle()
                        pdf.finishPage(page)
                    }
                } else {
                    val content = input.textContent.ifBlank { input.title }
                    val layout = buildStaticLayout(content, bodyPaint, pageWidth - 64)
                    val totalHeight = layout.height.coerceAtLeast(1)
                    val usableHeight = pageHeight - 128
                    val pages = ((totalHeight + usableHeight - 1) / usableHeight).coerceAtLeast(1)
                    for (p in 0 until pages) {
                        val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, p + 1).create())
                        val canvas = page.canvas
                        canvas.drawColor(Color.WHITE)
                        canvas.drawText(input.title, 32f, 40f, titlePaint)
                        canvas.withClip(32, 60, pageWidth - 32, pageHeight - 52) {
                            translate(32f, 60f - (p * usableHeight))
                            layout.draw(this)
                        }
                        canvas.drawText(
                            "পৃষ্ঠা ${HashUtils.toBengaliDigits(p + 1)} / ${HashUtils.toBengaliDigits(pages)}",
                            pageWidth - 110f,
                            pageHeight - 24f,
                            bodyPaint
                        )
                        pdf.finishPage(page)
                    }
                }

                FileOutputStream(outFile).use { pdf.writeTo(it) }
                val totalPages = pdf.pages.size
                pdf.close()

                RenderedPrintPayload(
                    pageBitmaps = emptyList(),
                    rasterPages = emptyList(),
                    pdfFile = outFile,
                    pageCount = totalPages.coerceAtLeast(1)
                )
            }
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

        val titleLayout = buildStaticLayout(title, titlePaint, textWidth)
        val bodyLayout = buildStaticLayout(body, bodyPaint, textWidth)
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
        val header = "══ ${input.title} ══"
        val widthInfo = "${capabilities.paperWidthMm}mm (${targetWidthPx(capabilities, input.preferredPaperWidthMm)}px)"
        return buildString {
            appendLine(header)
            appendLine("মোড: ${capabilities.bengaliRenderingMode.labelBn} | $widthInfo")
            appendLine("ধরন: ${input.type.labelBn}")
            appendLine("────────────────────────")
            appendLine(input.textContent.ifBlank { "[ছবি / PDF নথি প্রিভিউ]" })
        }
    }

    private fun renderInputToBitmaps(input: PrintDocumentInput, widthPx: Int): List<Bitmap> {
        return when (input.type) {
            PrintDocumentType.PNG, PrintDocumentType.JPEG, PrintDocumentType.WEBP -> {
                val decoded = when {
                    input.localFilePath != null -> BitmapFactory.decodeFile(input.localFilePath)
                    input.uri != null -> context.contentResolver.openInputStream(input.uri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                    else -> null
                } ?: error("ছবি ডিকোড করা যায়নি।")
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
                for (i in 0 until renderer.pageCount) {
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
        return slices
    }

    @Suppress("DEPRECATION")
    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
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

    /**
     * Verified ESC/POS GS v 0 raster image command builder.
     */
    fun encodeEscPosRaster(
        rasters: List<MonochromeRaster>,
        autoCut: Boolean = false
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // ESC @ (Initialize printer)
        out.write(byteArrayOf(0x1B, 0x40))
        rasters.forEach { r ->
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
        val out = ByteArrayOutputStream()
        rasters.forEach { r ->
            val heightMm = ((r.heightPx * 25.4f) / 203f).roundToInt().coerceAtLeast(25)
            val header = "SIZE $paperWidthMm mm,$heightMm mm\r\nGAP 2 mm,0 mm\r\nCLS\r\n" +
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
        val sb = StringBuilder()
        rasters.forEach { r ->
            val totalBytes = r.packedBits.size
            val hex = r.packedBits.joinToString("") { "%02X".format(it) }
            sb.append("^XA^FO0,0^GFA,$totalBytes,$totalBytes,${r.widthBytes},$hex^XZ\r\n")
        }
        return sb.toString().toByteArray(Charsets.US_ASCII)
    }

    fun encodeCpclGraphic(rasters: List<MonochromeRaster>): ByteArray {
        val sb = StringBuilder()
        rasters.forEach { r ->
            val height = r.heightPx + 32
            val hex = r.packedBits.joinToString("") { "%02X".format(it) }
            sb.append("! 0 200 200 $height 1\r\n")
            sb.append("EG ${r.widthBytes} ${r.heightPx} 0 0 $hex\r\n")
            sb.append("FORM\r\nPRINT\r\n")
        }
        return sb.toString().toByteArray(Charsets.US_ASCII)
    }
}
