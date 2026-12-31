package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.CancellationException
import java.io.File

/**
 * On-device Bengali OCR engine (Tesseract 5.5.1 via tesseract4android + bundled trained data in
 * `assets/tessdata`). Everything runs locally; no bitmap or text ever leaves the device
 * (AGENTS.md local-first rule).
 *
 * The engine loads `ben+eng`: the Bengali model alone maps Latin glyphs (serial codes such as
 * `W6-563`) onto Bengali digits, so the small English model is required to read ASCII identifiers.
 *
 * The engine degrades honestly instead of throwing: on a platform without the native library
 * (plain JVM / Robolectric) or when the trained data cannot be installed, [prepare] returns
 * `false` with a user-readable [unavailableReasonBn] and [recognize] returns `null`, so the caller
 * keeps reporting "no OCR" instead of fabricating records.
 */
class BengaliOcrEngine(
    private val context: Context,
    private val languages: String = LANGUAGES
) {
    enum class Status { NOT_PREPARED, READY, UNAVAILABLE }

    private var api: TessBaseAPI? = null
    private var status: Status = Status.NOT_PREPARED

    var unavailableReasonBn: String? = null
        private set

    val engineVersion: String?
        get() = api?.version

    fun status(): Status = status

    fun isReady(): Boolean = api != null

    /**
     * Installs the bundled trained data into `filesDir/tessdata` (idempotent) and initialises the
     * engine. Thread-confined: callers use one engine per coroutine/sequential pass.
     */
    fun prepare(): Boolean {
        if (api != null) return true
        if (status == Status.UNAVAILABLE) return false
        if (!ensureTrainedData()) {
            markUnavailable("OCR ভাষার ডেটা (${languages.replace('+', '/')} traineddata) ইনস্টল করা যায়নি।")
            return false
        }
        return try {
            val tess = TessBaseAPI()
            val initialised = tess.init(tessDataRoot().absolutePath, languages, TessBaseAPI.OEM_LSTM_ONLY)
            if (!initialised) {
                runCatching { tess.recycle() }
                markUnavailable("OCR ইঞ্জিন আরম্ভ করা যায়নি (ভাষার ডেটা অসমর্থিত)।")
                false
            } else {
                tess.setPageSegMode(PAGE_SEG_MODE)
                api = tess
                status = Status.READY
                true
            }
        } catch (e: UnsatisfiedLinkError) {
            markUnavailable("নেটিভ OCR লাইব্রেরি লোড করা যায়নি (এই প্ল্যাটফর্মে অসমর্থিত)।")
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            markUnavailable("OCR ইঞ্জিন আরম্ভ করা যায়নি (${e.javaClass.simpleName})।")
            false
        }
    }

    /** Runs a real OCR pass over one page bitmap and returns word boxes + confidences, or `null`. */
    fun recognize(bitmap: Bitmap): OcrPageResult? {
        if (!prepare()) return null
        val tess = api ?: return null
        return try {
            tess.setImage(bitmap)
            val hocr = tess.getHOCRText(0)
            if (hocr.isNullOrBlank()) null
            else OcrPageResult(
                engineVersion = tess.version ?: "tesseract",
                words = HocrParser.parse(hocr),
                meanConfidence = tess.meanConfidence()
            )
        } catch (e: UnsatisfiedLinkError) {
            markUnavailable("নেটিভ OCR লাইব্রেরি লোড করা যায়নি (এই প্ল্যাটফর্মে অসমর্থিত)।")
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            unavailableReasonBn = "OCR প্রসেসিং ব্যর্থ (${e.javaClass.simpleName})।"
            null
        } finally {
            runCatching { tess.clear() }
        }
    }

    fun release() {
        runCatching { api?.recycle() }
        api = null
        if (status == Status.READY) status = Status.NOT_PREPARED
    }

    private fun markUnavailable(reason: String) {
        status = Status.UNAVAILABLE
        unavailableReasonBn = reason
    }

    /** Tesseract expects `<root>/tessdata/<lang>.traineddata`, so the root is filesDir. */
    private fun tessDataRoot(): File = context.filesDir

    private fun ensureTrainedData(): Boolean {
        val languagesList = languages.split('+').filter { it.isNotBlank() }
        return languagesList.isNotEmpty() && languagesList.all { lang -> installTrainedDataFile(lang) }
    }

    private fun installTrainedDataFile(language: String): Boolean {
        val assetPath = "$TESSDATA_DIR/$language.traineddata"
        val target = File(File(context.filesDir, TESSDATA_DIR), "$language.traineddata")
        val minimumBytes = if (language == LANGUAGE_ENGLISH) MIN_ENGLISH_TRAINEDDATA_BYTES else MIN_TRAINEDDATA_BYTES
        if (target.length() >= minimumBytes) return true
        target.parentFile?.mkdirs()
        return try {
            context.assets.open(assetPath).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.length() >= minimumBytes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            false
        }
    }

    companion object {
        const val LANGUAGE_BENGALI = "ben"
        const val LANGUAGE_ENGLISH = "eng"
        const val LANGUAGES = "$LANGUAGE_BENGALI+$LANGUAGE_ENGLISH"
        const val TESSDATA_DIR = "tessdata"

        /**
         * `PSM_SINGLE_COLUMN` (4) rather than `PSM_AUTO`: measured in docs/qa/BENGALI_OCR_TEST_REPORT.md
         * on 18 rendered pages — Tesseract's automatic layout analysis silently dropped whole record
         * lines (CER 0.142), while mode 4 recovered them (CER 0.075, 100% serial recall). The app
         * performs its own column detection from word boxes (OcrPageAssembler), so Tesseract must only
         * find text, not a page layout.
         */
        const val PAGE_SEG_MODE: Int = TessBaseAPI.PageSegMode.PSM_SINGLE_COLUMN

        /** Trained data shipped with the app (ben: tesseract-ocr/tessdata, eng: tessdata_fast). */
        val TRAINED_DATA_ASSETS: List<String> =
            listOf("$TESSDATA_DIR/$LANGUAGE_BENGALI.traineddata", "$TESSDATA_DIR/$LANGUAGE_ENGLISH.traineddata")
        const val TRAINED_DATA_ASSET: String = "$TESSDATA_DIR/$LANGUAGE_BENGALI.traineddata"

        private const val MIN_TRAINEDDATA_BYTES = 200_000L
        private const val MIN_ENGLISH_TRAINEDDATA_BYTES = 1_000_000L
    }
}
