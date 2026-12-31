package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.pdf.BengaliOcrEngine
import com.example.data.pdf.PdfProcessor
import com.googlecode.tesseract.android.TessBaseAPI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * OCR-04 on a JVM: the bundled Bengali trained data must be present and the engine must degrade
 * honestly (no crash, no fabricated output) when the native Tesseract library cannot be loaded.
 * The real OCR pass itself needs a device/emulator (documented as pending in docs/qa).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OcrEngineFallbackTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun trainedData_isBundledAndInstalledFromAssets() {
        assertEquals(listOf("tessdata/ben.traineddata", "tessdata/eng.traineddata"), BengaliOcrEngine.TRAINED_DATA_ASSETS)
        // ben = tessdata_fast integer LSTM (855,841 bytes); eng = tessdata_fast (4,113,088 bytes)
        val minimumBytes = mapOf("ben.traineddata" to 800_000L, "eng.traineddata" to 1_000_000L)
        BengaliOcrEngine.TRAINED_DATA_ASSETS.forEach { asset ->
            context.assets.open(asset).use { input ->
                assertTrue("$asset must be a real model, not a stub", input.available() >= minimumBytes.getValue(asset.substringAfterLast('/')))
            }
        }
        val engine = BengaliOcrEngine(context)
        engine.prepare()
        File(context.filesDir, BengaliOcrEngine.TESSDATA_DIR).listFiles()
            .orEmpty()
            .map { it.name }
            .also { assertTrue("prepare() must install every trained data file into filesDir/tessdata: $it", it.containsAll(listOf("ben.traineddata", "eng.traineddata"))) }
        minimumBytes.forEach { (name, min) ->
            assertTrue("$name must be fully copied", File(context.filesDir, "${BengaliOcrEngine.TESSDATA_DIR}/$name").length() >= min)
        }
    }

    @Test
    fun engine_degradesHonestlyWhenNativeLibraryIsMissing() {
        val engine = BengaliOcrEngine(context)
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        // Pinned by the OCR-05 benchmark: PSM_AUTO silently drops whole record lines (see BENGALI_OCR_TEST_REPORT.md)
        assertEquals("ben+eng must be loaded so ASCII serial codes survive", "ben+eng", BengaliOcrEngine.LANGUAGES)
        assertEquals(TessBaseAPI.PageSegMode.PSM_SINGLE_COLUMN, BengaliOcrEngine.PAGE_SEG_MODE)

        assertFalse("No native Tesseract on a plain JVM: prepare must fail, not throw", engine.prepare())
        assertEquals(BengaliOcrEngine.Status.UNAVAILABLE, engine.status())
        assertNotNull("A user-readable Bengali reason is required", engine.unavailableReasonBn)
        assertTrue(engine.unavailableReasonBn!!.contains("OCR"))
        assertNull("recognize must return null instead of inventing text", engine.recognize(bitmap))
        assertNull(engine.engineVersion)
        // A second attempt stays unavailable and never throws
        assertFalse(engine.prepare())
        assertNull(engine.recognize(bitmap))
        bitmap.recycle()
        engine.release()
    }

    @Test
    fun pdfProcessor_fixtureSuiteIsUnaffectedByTheOcrDependency() = runBlocking {
        val results = PdfProcessor(context).runFixtureRegressionSuite()
        assertEquals(10, results.size)
        assertTrue(results.all { it.passed })
        // The processor defaults to a real engine, which reports itself unavailable on this JVM
        val processor = PdfProcessor(context)
        val engine = processor.ocrEngine!!
        assertFalse(engine.prepare())
        assertEquals(BengaliOcrEngine.Status.UNAVAILABLE, engine.status())
    }
}
