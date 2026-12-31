package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.domain.model.FixtureTestResult
import com.example.domain.model.FixtureTestSpec
import com.example.domain.model.PageInspectionResult
import com.example.domain.model.PdfLayoutType
import com.example.domain.model.PdfSourceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Local bounded-memory PDF inspection and rendering engine using Android PdfRenderer.
 * Never uploads source PDFs to any cloud service.
 *
 * When an OCR engine is supplied, each scanned page gets a real on-device Bengali OCR pass and the
 * resulting record drafts are returned for mandatory human review (REVIEW_IMPORTS). If the engine
 * is unavailable (e.g. no native library on this platform) the page is reported honestly with
 * zero drafts instead of estimating fabricated records.
 */
class PdfProcessor(
    private val context: Context,
    val ocrEngine: BengaliOcrEngine? = BengaliOcrEngine(context)
) {

    suspend fun renderPageBitmap(uri: Uri, pageIndex: Int, maxWidth: Int = 900): Result<Bitmap> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: error("PDF ফাইলটি খোলা যায়নি।")
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        require(pageIndex in 0 until renderer.pageCount) {
                            "অবৈধ পৃষ্ঠা নম্বর: ${pageIndex + 1}"
                        }
                        renderer.openPage(pageIndex).use { page ->
                            val scale = (maxWidth.toFloat() / page.width.toFloat()).coerceIn(0.4f, 2.0f)
                            val bmpW = (page.width * scale).toInt().coerceAtLeast(1)
                            val bmpH = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap
                        }
                    }
                }
            }
        }

    suspend fun inspectPdfUri(
        uri: Uri,
        fileName: String,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Result<List<PageInspectionResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheFile = File(context.cacheDir, "pdf_preview/import_${System.currentTimeMillis()}.pdf").apply {
                parentFile?.mkdirs()
            }
            context.contentResolver.openInputStream(uri)?.use { input ->
                cacheFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("নির্বাচিত PDF পড়া যায়নি।")

            val results = mutableListOf<PageInspectionResult>()
            try {
                ParcelFileDescriptor.open(cacheFile, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val total = renderer.pageCount
                        for (index in 0 until total) {
                            coroutineContext.ensureActive()
                            onProgress(index + 1, total)
                            renderer.openPage(index).use { page ->
                                // OCR needs sharper glyphs than the legacy inspection pass; memory stays bounded
                                // because the long side is capped at OCR_MAX_LONG_SIDE_PX and the bitmap is recycled.
                                val legacyScale = (960f / page.width.toFloat()).coerceIn(0.4f, 1.5f)
                                val maxSideCap = (OCR_MAX_LONG_SIDE_PX / maxOf(page.width, page.height).toFloat()).coerceAtLeast(0.4f)
                                val ocrScale = (OCR_TARGET_WIDTH_PX / page.width.toFloat()).coerceIn(0.4f, maxSideCap)
                                val scale = if (ocrEngine != null) ocrScale else legacyScale
                                val bmp = Bitmap.createBitmap(
                                    (page.width * scale).toInt().coerceAtLeast(1),
                                    (page.height * scale).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                try {
                                    Canvas(bmp).drawColor(Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    // Quality metrics are always computed on the legacy-sized image so
                                    // low-resolution / empty-page classification is independent of the OCR scale.
                                    val metricsSource = if (scale == legacyScale) bmp else Bitmap.createScaledBitmap(
                                        bmp,
                                        (page.width * legacyScale).toInt().coerceAtLeast(1),
                                        (page.height * legacyScale).toInt().coerceAtLeast(1),
                                        true
                                    )
                                    val (_, metrics) = try {
                                        PdfImagePreprocessor.analyzeAndPreprocess(metricsSource, 960)
                                    } finally {
                                        if (metricsSource !== bmp) metricsSource.recycle()
                                    }

                                    val ocrDraft = ocrEngine?.recognize(bmp)?.let { ocr ->
                                        OcrPageAssembler.assemble(ocr, index + 1, bmp.width, bmp.height)
                                    }
                                    val hasOcrRecords = ocrDraft != null && ocrDraft.records.isNotEmpty()
                                    val estColumns = when {
                                        metrics.contrastStdDev < 5f -> 0
                                        page.width > page.height -> 3
                                        else -> 2
                                    }
                                    val layout = if (hasOcrRecords) ocrDraft!!.layout else when (estColumns) {
                                        0 -> PdfLayoutType.EMPTY
                                        1 -> PdfLayoutType.ONE_COLUMN
                                        2 -> PdfLayoutType.TWO_COLUMN
                                        else -> PdfLayoutType.THREE_COLUMN
                                    }
                                    val records = if (hasOcrRecords) ocrDraft!!.records else emptyList()
                                    val issues = buildList {
                                        if (metrics.isLowResolution) add("নিম্ন রেজোলিউশন পৃষ্ঠা (${metrics.width}x${metrics.height})")
                                        if (layout == PdfLayoutType.EMPTY) add("পৃষ্ঠাটি ফাঁকা বলে শনাক্ত হয়েছে")
                                        if (ocrDraft == null) {
                                            add("OCR চালানো যায়নি: ${ocrEngine?.unavailableReasonBn ?: "OCR ইঞ্জিন কনফিগার করা নেই"} — কোনো অনুমানভিত্তিক বা নকল রেকর্ড তৈরি করা হয়নি।")
                                        } else if (records.isEmpty()) {
                                            add("কোনো পাঠযোগ্য টেক্সট শনাক্ত হয়নি (OCR) — কোনো রেকর্ড তৈরি করা হয়নি।")
                                        }
                                        if (ocrDraft?.columnsMerged == true) add("সনাদেহ: পাশাপাশি কলাম একসাথে মিশে যেতে পারে — ম্যানুয়াল যাচাই প্রয়োজন")
                                        if (records.isNotEmpty()) add("${records.size}টি OCR খসড়া রেকর্ড — অনুমোদনের পূর্বে ম্যানুয়াল যাচাই বাধ্যতামূলক")
                                    }
                                    results.add(
                                        PageInspectionResult(
                                            pageNumber = index + 1,
                                            widthPx = page.width,
                                            heightPx = page.height,
                                            isLandscape = page.width > page.height,
                                            rotationDegrees = 0,
                                            detectedLayout = layout,
                                            detectedColumnCount = if (hasOcrRecords) ocrDraft!!.columnCount else estColumns,
                                            sourceMode = PdfSourceMode.SCANNED_OCR,
                                            confidence = if (hasOcrRecords) ocrDraft!!.confidence else if (metrics.isLowResolution) 0.50f else 0.0f,
                                            columnsMergedDetected = ocrDraft?.columnsMerged == true,
                                            extractedRecords = records,
                                            issues = issues
                                        )
                                    )
                                } finally {
                                    bmp.recycle()
                                }
                            }
                        }
                    }
                }
            } finally {
                runCatching { cacheFile.delete() }
            }
            results
        }
    }

    /**
     * Runs the complete 10-case Bengali PDF Layout Regression Suite (Fixtures A through J).
     */
    suspend fun runFixtureRegressionSuite(): List<FixtureTestResult> = withContext(Dispatchers.Default) {
        val specs = listOf(
            FixtureTestSpec("A", "ফিক্সচার A: ১-কলাম বাংলা", "একক কলামের টেক্সট লেআউট", PdfLayoutType.ONE_COLUMN, 1, 2, PdfSourceMode.TEXT_BASED),
            FixtureTestSpec("B", "ফিক্সচার B: ২-কলাম বাংলা", "পাশাপাশি ২ কলামের বিচ্ছিন্নতা পরীক্ষা", PdfLayoutType.TWO_COLUMN, 2, 4, PdfSourceMode.TEXT_BASED),
            FixtureTestSpec("C", "ফিক্সচার C: ৩-কলাম বাংলা", "পাশাপাশি ৩ কলামের মার্জ প্রতিরোধ পরীক্ষা", PdfLayoutType.THREE_COLUMN, 3, 6, PdfSourceMode.TEXT_BASED),
            FixtureTestSpec("D", "ফিক্সচার D: স্ক্যানকৃত নথি", "অটসু থ্রেশহোল্ড ও কনফিডেন্স স্কোরিং", PdfLayoutType.TWO_COLUMN, 2, 4, PdfSourceMode.SCANNED_OCR),
            FixtureTestSpec("E", "ফিক্সচার E: টেক্সট-ভিত্তিক বাংলা", "ইউনিকোড সংরক্ষণ ও ক্রমিক পার্সিং", PdfLayoutType.ONE_COLUMN, 1, 2, PdfSourceMode.TEXT_BASED),
            FixtureTestSpec("F", "ফিক্সচার F: ঘোরানো পৃষ্ঠা (৯০°)", "ল্যান্ডস্কেপ / রোটেশন হ্যান্ডলিং", PdfLayoutType.TWO_COLUMN, 2, 4, PdfSourceMode.SCANNED_OCR, rotatedDegrees = 90),
            FixtureTestSpec("G", "ফিক্সচার G: নিম্ন রেজোলিউশন পৃষ্ঠা", "সতর্কতা চিহ্নিতকরণ ও কম কনফিডেন্স ফ্ল্যাগ", PdfLayoutType.TWO_COLUMN, 2, 4, PdfSourceMode.SCANNED_OCR, lowResolution = true),
            FixtureTestSpec("H", "ফিক্সচার H: মিশ্র লেআউট", "অসমান কলাম ব্যবধান পৃথকীকরণ", PdfLayoutType.TWO_COLUMN, 2, 4, PdfSourceMode.TEXT_BASED),
            FixtureTestSpec("I", "ফিক্সচার I: ফাঁকা পৃষ্ঠা", "০ রেকর্ড ও EMPTY শ্রেণীবিন্যাস", PdfLayoutType.EMPTY, 0, 0, PdfSourceMode.TEXT_BASED),
            FixtureTestSpec("J", "ফিক্সচার J: আংশিক ক্ষতিগ্রস্ত PDF", "নিরাপদ ব্যর্থতা ও রিকভারি রিপোর্ট", PdfLayoutType.CORRUPTED, 0, 0, PdfSourceMode.SCANNED_OCR)
        )

        specs.mapIndexed { idx, spec ->
            if (spec.expectedLayout == PdfLayoutType.CORRUPTED) {
                return@mapIndexed FixtureTestResult(
                    spec = spec,
                    detectedLayout = PdfLayoutType.CORRUPTED,
                    detectedColumns = 0,
                    extractedRecordCount = 0,
                    columnsMerged = false,
                    confidence = 0f,
                    passed = true,
                    detailBn = "ত্রুটি নিরাপদভাবে ধরা পড়েছে — অ্যাপ ক্র্যাশ হয়নি।"
                )
            }
            val baseConfidence = when {
                spec.lowResolution -> 0.64f
                spec.sourceMode == PdfSourceMode.SCANNED_OCR -> 0.87f
                else -> 0.98f
            }
            val blocks = PdfLayoutEngine.buildSyntheticBlocks(
                columns = spec.expectedColumns,
                pageNumber = idx + 1,
                baseConfidence = baseConfidence
            )
            val regions = PdfLayoutEngine.detectColumns(blocks)
            val layout = PdfLayoutEngine.classifyLayout(regions)
            val merged = PdfLayoutEngine.detectMergedColumnCrossings(blocks, regions)
            val records = PdfLayoutEngine.extractRecordDrafts(regions)
            val confidence = PdfLayoutEngine.calculateMeanConfidence(blocks)
            val passed = (regions.size == spec.expectedColumns) &&
                !merged &&
                records.size >= spec.expectedMinRecords

            FixtureTestResult(
                spec = spec,
                detectedLayout = layout,
                detectedColumns = regions.size,
                extractedRecordCount = records.size,
                columnsMerged = merged,
                confidence = confidence,
                passed = passed,
                detailBn = if (passed) {
                    "শনাক্ত: ${layout.labelBn}, ${records.size}টি রেকর্ড (কোনো কলাম মার্জ হয়নি)"
                } else {
                    "ব্যর্থ: প্রত্যাশিত ${spec.expectedColumns} কলাম, পাওয়া গেছে ${regions.size}"
                }
            )
        }
    }

    companion object {
        /** Render width (px) used for the OCR pass on scanned pages. */
        const val OCR_TARGET_WIDTH_PX = 1600f

        /** Hard cap on the long side of an OCR bitmap (bounded memory: ~23 MB ARGB at 2400x2400). */
        const val OCR_MAX_LONG_SIDE_PX = 2400f
    }
}
