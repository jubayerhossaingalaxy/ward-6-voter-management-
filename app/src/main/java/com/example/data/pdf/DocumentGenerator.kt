package com.example.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withTranslation
import com.example.R
import com.example.core.common.HashUtils
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.DocumentMetadataEntity
import com.example.core.database.DocumentTemplateEntity
import com.example.ui.studio.OrientationOption
import com.example.ui.studio.PageSizeOption
import com.example.ui.studio.TemplateElementType
import com.example.ui.studio.TemplateElementsCodec
import com.example.ui.studio.TextAlignOption
import com.example.ui.studio.resolvePageDimensionsPt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** Pagination plan of the multi-page list PDF (pure Kotlin; unit-tested on the JVM). */
data class ListPagePlan(
    val pageWidthPt: Int,
    val pageHeightPt: Int,
    val marginPt: Float,
    val cardHeightPt: Float,
    val gapPt: Float,
    val headerHeightPt: Float,
    val recordsPerPage: Int,
    val pages: List<List<AuthorizedRecordEntity>>
)

/**
 * Computes the same layout numbers [DocumentGenerator] draws with, without touching
 * android.graphics (PdfDocument cannot render on a JVM, so this is the testable half of DOC-01).
 */
internal fun planListPages(
    records: List<AuthorizedRecordEntity>,
    recordsPerPage: Int,
    pageSizeCode: String,
    orientationCode: String,
    customWidthMm: Int = 210,
    customHeightMm: Int = 297
): ListPagePlan {
    val dims = resolvePageDimensionsPt(pageSizeCode, orientationCode, customWidthMm, customHeightMm)
    val pageHeight = dims.heightPt
    val margin = if (pageSizeCode == "A6") 18f else 30f
    val cardHeight = if (pageSizeCode == "A6") 46f else 54f
    val gap = 8f
    val headerHeight = if (pageSizeCode == "A6") 56f else 74f
    val usableHeight = (pageHeight - headerHeight - 60f).coerceAtLeast(cardHeight)
    val maxFit = (usableHeight / (cardHeight + gap)).toInt().coerceAtLeast(1)
    val perPage = recordsPerPage.coerceIn(1, maxFit)
    val chunks = if (records.isEmpty()) listOf(emptyList()) else records.chunked(perPage)
    return ListPagePlan(dims.widthPt, pageHeight, margin, cardHeight, gap, headerHeight, perPage, chunks)
}

/**
 * Neutral administrative PDF document generator supporting A4, A5, A6, Custom sizes,
 * Portrait/Landscape orientation, Multi-page PDFs, Neutral Information Slips (masked IDs),
 * and Custom Design Studio Template rendering with Hind Siliguri Bengali typography.
 */
class DocumentGenerator(private val context: Context) {

    private val docsDir: File
        get() = File(context.filesDir, "documents").apply { mkdirs() }

    private fun resolveBengaliTypeface(): Typeface =
        ResourcesCompat.getFont(context, R.font.hind_siliguri) ?: Typeface.DEFAULT

    suspend fun generateA4Pdf(
        titleBn: String,
        headerSubtitleBn: String,
        footerNoteBn: String,
        records: List<AuthorizedRecordEntity>,
        recordsPerPage: Int = 8,
        actorUid: String,
        pageSizeCode: String = "A4",
        orientationCode: String = "PORTRAIT",
        customWidthMm: Int = 210,
        customHeightMm: Int = 297
    ): Result<DocumentMetadataEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val typeface = resolveBengaliTypeface()
            val plan = planListPages(records, recordsPerPage, pageSizeCode, orientationCode, customWidthMm, customHeightMm)
            val pageWidth = plan.pageWidthPt
            val pageHeight = plan.pageHeightPt
            val margin = plan.marginPt
            val cardHeight = plan.cardHeightPt
            val gap = plan.gapPt
            val headerHeight = plan.headerHeightPt
            val chunks = plan.pages

            val pdf = PdfDocument()
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#064E3B".toColorInt()
                style = Paint.Style.FILL
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.WHITE
                textSize = if (pageSizeCode == "A6") 13f else 17f
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = "#D1FAE5".toColorInt()
                textSize = if (pageSizeCode == "A6") 8.5f else 10.5f
            }
            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#F5F8F6".toColorInt()
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#CBD5D1".toColorInt()
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = "#061C15".toColorInt()
                textSize = if (pageSizeCode == "A6") 9.5f else 11.5f
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = "#1F3A30".toColorInt()
                textSize = if (pageSizeCode == "A6") 8f else 10f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = "#4B6359".toColorInt()
                textSize = if (pageSizeCode == "A6") 7.5f else 9f
            }

            chunks.forEachIndexed { pageIdx, pageRecords ->
                val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIdx + 1).create()
                val page = pdf.startPage(info)
                val canvas: Canvas = page.canvas

                canvas.drawRect(0f, 0f, pageWidth.toFloat(), headerHeight, headerPaint)
                canvas.drawText(titleBn, margin, headerHeight * 0.44f, titlePaint)
                canvas.drawText(headerSubtitleBn, margin, headerHeight * 0.76f, subtitlePaint)

                var topY = headerHeight + 16f
                if (pageRecords.isEmpty()) {
                    canvas.drawText("কোনো রেকর্ড নির্বাচিত বা সংরক্ষিত হয়নি।", margin, topY + 24f, bodyPaint)
                } else {
                    pageRecords.forEach { rec ->
                        canvas.drawRoundRect(margin, topY, pageWidth - margin, topY + cardHeight, 6f, 6f, cardBgPaint)
                        canvas.drawRoundRect(margin, topY, pageWidth - margin, topY + cardHeight, 6f, 6f, borderPaint)
                        canvas.drawText("${rec.serialCode}  •  ${rec.fullNameBn}", margin + 10f, topY + cardHeight * 0.38f, bodyBoldPaint)
                        val parentLabel = rec.fatherNameBn.ifBlank { rec.guardianNameBn }
                        canvas.drawText(
                            "পিতা/অভিভাবক: $parentLabel  |  এলাকা: ${rec.areaNameBn}  |  হোল্ডিং: ${rec.householdNo}  |  রেফ: ${rec.referenceMasked}",
                            margin + 10f,
                            topY + cardHeight * 0.74f,
                            bodyPaint
                        )
                        topY += cardHeight + gap
                    }
                }

                canvas.drawLine(margin, pageHeight - 36f, pageWidth - margin, pageHeight - 36f, borderPaint)
                canvas.drawText(footerNoteBn, margin, pageHeight - 20f, footerPaint)
                canvas.drawText(
                    "পৃষ্ঠা ${HashUtils.toBengaliDigits(pageIdx + 1)} / ${HashUtils.toBengaliDigits(chunks.size)} • $pageSizeCode",
                    pageWidth - margin - 105f,
                    pageHeight - 20f,
                    footerPaint
                )
                pdf.finishPage(page)
            }

            val fileName = "ward6_${pageSizeCode.lowercase()}_${System.currentTimeMillis()}.pdf"
            val outFile = File(docsDir, fileName)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            pdf.close()

            val checksum = HashUtils.sha256HexBytes(outFile.readBytes())
            DocumentMetadataEntity(
                titleBn = "$titleBn ($pageSizeCode)",
                fileName = fileName,
                localPath = outFile.absolutePath,
                docType = "GENERATED_${pageSizeCode}_${orientationCode}",
                pageCount = chunks.size,
                recordCount = records.size,
                fileSizeBytes = outFile.length(),
                sha256Checksum = checksum,
                createdByUid = actorUid
            )
        }
    }

    /**
     * Generates a strictly neutral single-record Administrative Information Slip PDF.
     * Masks sensitive identifiers and excludes all voting participation/campaign branding.
     */
    suspend fun generateNeutralSlipPdf(
        record: AuthorizedRecordEntity,
        actorUid: String,
        pageSizeCode: String = "A6",
        orientationCode: String = "PORTRAIT"
    ): Result<DocumentMetadataEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val typeface = resolveBengaliTypeface()
            val dims = resolvePageDimensionsPt(pageSizeCode, orientationCode)
            val pdf = PdfDocument()
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(dims.widthPt, dims.heightPt, 1).create())
            val canvas = page.canvas

            val margin = 20f
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#064E3B".toColorInt()
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#064E3B".toColorInt()
                style = Paint.Style.FILL
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.WHITE
                textSize = 13f
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = "#4B6359".toColorInt()
                textSize = 9f
            }
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = "#061C15".toColorInt()
                textSize = 10.5f
            }

            canvas.drawRect(margin, margin, dims.widthPt - margin, dims.heightPt - margin, borderPaint)
            canvas.drawRect(margin, margin, dims.widthPt - margin, margin + 40f, headerPaint)
            canvas.drawText("নিরপেক্ষ প্রশাসনিক তথ্য স্লিপ", margin + 12f, margin + 25f, titlePaint)

            val rows = listOf(
                "ক্রমিক নম্বর" to record.serialCode,
                "নাম" to record.fullNameBn,
                "পিতার নাম" to record.fatherNameBn.ifBlank { record.guardianNameBn },
                "মাতার নাম" to record.motherNameBn.ifBlank { "অনির্ধারিত" },
                "এলাকা / ওয়ার্ড" to "${record.areaNameBn} (${record.wardNumber})",
                "ঠিকানা / হোল্ডিং" to record.addressBn.ifBlank { record.householdNo },
                "ভোটকেন্দ্র" to record.pollingCentreName.ifBlank { "অনির্ধারিত" },
                "মাস্কড রেফারেন্স" to record.referenceMasked
            )
            var y = margin + 62f
            rows.forEach { (lbl, value) ->
                if (y < dims.heightPt - 48f) {
                    canvas.drawText("$lbl:", margin + 12f, y, labelPaint)
                    canvas.drawText(value, margin + 96f, y, valPaint)
                    y += 22f
                }
            }
            canvas.drawText(
                "কেবল প্রশাসনিক তথ্য যাচাইয়ের জন্য • কোনো প্রচারণা নেই",
                margin + 12f,
                dims.heightPt - margin - 12f,
                labelPaint
            )

            pdf.finishPage(page)
            val fileName = "neutral_slip_${record.serialCode}_${System.currentTimeMillis()}.pdf"
            val outFile = File(docsDir, fileName)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            pdf.close()

            DocumentMetadataEntity(
                titleBn = "তথ্য স্লিপ: ${record.serialCode}",
                fileName = fileName,
                localPath = outFile.absolutePath,
                docType = "NEUTRAL_SLIP_$pageSizeCode",
                pageCount = 1,
                recordCount = 1,
                fileSizeBytes = outFile.length(),
                sha256Checksum = HashUtils.sha256HexBytes(outFile.readBytes()),
                createdByUid = actorUid
            )
        }
    }

    /**
     * Renders a Custom Document Design Studio template into a local PDF honoring
     * A4/A5/A6/Custom dimensions, orientation, margins, border, logo, and styled elements.
     */
    suspend fun generateTemplatePdf(
        template: DocumentTemplateEntity,
        actorUid: String
    ): Result<DocumentMetadataEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val typeface = resolveBengaliTypeface()
            val dims = resolvePageDimensionsPt(
                pageSizeCode = template.pageSize,
                orientationCode = template.orientation,
                customWidthMm = template.customWidthMm,
                customHeightMm = template.customHeightMm
            )
            val pdf = PdfDocument()
            val margin = template.marginDp.coerceIn(12, 56).toFloat()
            val contentWidth = (dims.widthPt - margin * 2f).toInt().coerceAtLeast(80)
            val elements = TemplateElementsCodec.decode(template.elementsJson).filter { it.visible }

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#064E3B".toColorInt()
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = "#4B6359".toColorInt()
                textSize = 9f
            }

            var pageNumber = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(dims.widthPt, dims.heightPt, pageNumber).create())
            var canvas = page.canvas

            val drawChrome: (Canvas, Int) -> Unit = { c, num ->
                if (template.borderEnabled) {
                    c.drawRect(margin / 2f, margin / 2f, dims.widthPt - margin / 2f, dims.heightPt - margin / 2f, borderPaint)
                }
                if (template.headerTextBn.isNotBlank()) {
                    c.drawText(template.headerTextBn, margin, margin - 4f, metaPaint)
                }
                if (template.footerTextBn.isNotBlank()) {
                    c.drawText(
                        "${template.footerTextBn}  •  পৃষ্ঠা ${HashUtils.toBengaliDigits(num)}",
                        margin,
                        dims.heightPt - (margin / 2f) - 6f,
                        metaPaint
                    )
                }
            }

            drawChrome(canvas, pageNumber)
            var cursorY = margin + 12f
            val bottomLimit = dims.heightPt - margin - 24f

            if (template.logoLocalPath.isNotBlank() && File(template.logoLocalPath).exists()) {
                val bmp = BitmapFactory.decodeFile(template.logoLocalPath)
                if (bmp != null) {
                    val drawSize = 56
                    val left = ((dims.widthPt - drawSize) / 2f).toInt()
                    canvas.drawBitmap(bmp, null, Rect(left, cursorY.toInt(), left + drawSize, cursorY.toInt() + drawSize), null)
                    cursorY += drawSize + 12f
                    bmp.recycle()
                }
            }

            elements.forEach { el ->
                if (el.type == TemplateElementType.DIVIDER) {
                    if (cursorY + 12f > bottomLimit) {
                        pdf.finishPage(page)
                        pageNumber++
                        page = pdf.startPage(PdfDocument.PageInfo.Builder(dims.widthPt, dims.heightPt, pageNumber).create())
                        canvas = page.canvas
                        drawChrome(canvas, pageNumber)
                        cursorY = margin + 12f
                    }
                    canvas.drawLine(margin, cursorY + 4f, dims.widthPt - margin, cursorY + 4f, borderPaint)
                    cursorY += 12f + el.spacingBottomDp
                } else {
                    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.typeface = if (el.bold) Typeface.create(typeface, Typeface.BOLD) else typeface
                        color = "#061C15".toColorInt()
                        textSize = el.fontSizeSp.toFloat()
                    }
                    val align = when (el.alignment) {
                        TextAlignOption.LEFT -> Layout.Alignment.ALIGN_NORMAL
                        TextAlignOption.CENTER -> Layout.Alignment.ALIGN_CENTER
                        TextAlignOption.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                    }
                    val layout = StaticLayout.Builder.obtain(el.content, 0, el.content.length, tp, contentWidth)
                        .setAlignment(align)
                        .setLineSpacing(2f, 1.15f)
                        .build()

                    if (cursorY + layout.height > bottomLimit && cursorY > margin + 20f) {
                        pdf.finishPage(page)
                        pageNumber++
                        page = pdf.startPage(PdfDocument.PageInfo.Builder(dims.widthPt, dims.heightPt, pageNumber).create())
                        canvas = page.canvas
                        drawChrome(canvas, pageNumber)
                        cursorY = margin + 12f
                    }
                    canvas.withTranslation(margin, cursorY) {
                        layout.draw(this)
                    }
                    cursorY += layout.height + el.spacingBottomDp
                }
            }

            pdf.finishPage(page)
            val fileName = "template_${template.pageSize.lowercase()}_${System.currentTimeMillis()}.pdf"
            val outFile = File(docsDir, fileName)
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            pdf.close()

            DocumentMetadataEntity(
                titleBn = template.titleBn,
                fileName = fileName,
                localPath = outFile.absolutePath,
                docType = "TEMPLATE_${template.pageSize}_${template.orientation}",
                pageCount = pageNumber,
                recordCount = 0,
                fileSizeBytes = outFile.length(),
                sha256Checksum = HashUtils.sha256HexBytes(outFile.readBytes()),
                createdByUid = actorUid
            )
        }
    }

    fun printPdfFile(
        activityContext: Context,
        file: File,
        jobName: String,
        pageSizeCode: String = "A4",
        orientationCode: String = "PORTRAIT"
    ) {
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        val baseSize = when (PageSizeOption.fromCode(pageSizeCode)) {
            PageSizeOption.A5 -> PrintAttributes.MediaSize.ISO_A5
            PageSizeOption.A6 -> PrintAttributes.MediaSize.ISO_A6
            else -> PrintAttributes.MediaSize.ISO_A4
        }
        val mediaSize = if (OrientationOption.fromCode(orientationCode) == OrientationOption.LANDSCAPE) {
            baseSize.asLandscape()
        } else {
            baseSize.asPortrait()
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().setMediaSize(mediaSize).build())
    }

    fun shareFile(activityContext: Context, file: File, mimeType: String = "application/pdf", title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activityContext.startActivity(Intent.createChooser(intent, title))
    }
}
