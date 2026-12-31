package com.example

import com.example.data.pdf.HocrParser
import com.example.data.pdf.OcrPageAssembler
import com.example.data.pdf.OcrPageResult
import com.example.data.pdf.OcrWord
import com.example.domain.model.PdfLayoutType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real-OCR pipeline tests (OCR-04). The native Tesseract library cannot load on a plain JVM, so these
 * tests drive the pure-Kotlin stages that turn OCR words into reviewed record drafts. The engine's
 * honest fallback is covered by OcrEngineFallbackTest (Robolectric).
 */
class OcrPageAssemblerTest {

    private val pageW = 1000
    private val pageH = 1400

    /** Lays words of one text line out left-to-right starting at x0 / y (px), ~14px per character. */
    private fun line(y: Int, x0: Int, texts: List<String>, conf: Int = 95): List<OcrWord> {
        var x = x0
        return texts.map { t ->
            val w = t.length * 14
            val word = OcrWord(t, x, y, x + w, y + 24, conf)
            x += w + 8
            word
        }
    }

    private fun record(y: Int, x0: Int, serial: String, name: String, conf: Int = 95): List<OcrWord> = listOf(
        line(y, x0, listOf(serial), conf),
        line(y + 34, x0, listOf("নামঃ", name), conf),
        line(y + 68, x0, listOf("পিতাঃ", "নমুনা", "অভিভাবক"), conf),
        line(y + 102, x0, listOf("বাড়িঃ", "হোল্ডিং-১২"), conf),
        line(y + 136, x0, listOf("এলাকাঃ", "উত্তর", "পাড়া"), conf)
    ).flatten()

    private fun twoColumnPage(conf: Int = 95): OcrPageResult = OcrPageResult(
        engineVersion = "5.5.1-test",
        words = listOf(
            record(100, 40, "W6-101", "নমুনা সদস্য এক", conf),
            record(300, 40, "W6-102", "নমুনা সদস্য দুই", conf),
            record(100, 540, "W6-201", "নমুনা সদস্য তিন", conf),
            record(300, 540, "W6-202", "নমুনা সদস্য চার", conf)
        ).flatten(),
        meanConfidence = conf
    )

    @Test
    fun hocrParser_readsWordBoxesConfidencesAndEntities() {
        val hocr = """
            <div class='ocr_page' id='page_1' title='image "x.png"; bbox 0 0 100 200; ppageno 0'>
            <p class='ocr_par' id='par_1_1' title='bbox 10 10 95 60'>
            <span class='ocr_line' id='line_1_1' title='bbox 10 10 95 60; baseline 0 0; x_size 20'>
            <span class='ocrx_word' id='word_1_1' title='bbox 10 10 50 30; x_wconf 96'>নামঃ</span>
            <span class="ocrx_word" id="word_1_2" title="bbox 55 10 95 30; x_wconf 88">আব্দুল</span>
            <span class='ocrx_word' id='word_1_3' title='bbox 10 40 90 60; x_wconf 300'>করিম&#2527; &amp; সন্তান</span>
            <span class='ocrx_word' id='word_1_4' title='bbox 10 70 90 90; x_wconf 0'></span>
            </span></p></div>
        """.trimIndent()

        val words = HocrParser.parse(hocr)
        assertEquals(3, words.size)
        assertEquals(OcrWord("নামঃ", 10, 10, 50, 30, 96), words[0])
        // double-quoted attributes are accepted too
        assertEquals(OcrWord("আব্দুল", 55, 10, 95, 30, 88), words[1])
        // &#2527; = U+09DF (য়) is decoded as a real code point, not left as an entity
        assertEquals("করিম" + String(Character.toChars(0x9DF)) + " & সন্তান", words[2].text)
        assertEquals(0x9DF, words[2].text.codePointAt(4))
        // out-of-range confidence is clamped
        assertEquals(100, words[2].confidence)

        // `&amp;` is unescaped last so a double-escaped value stays literal
        assertEquals("&lt; &gt; \" ' &#x9FE;", HocrParser.unescapeHtml("&amp;lt; &amp;gt; &quot; &apos; &amp;#x9FE;"))
        assertEquals("ক", HocrParser.unescapeHtml("&#2453;"))
        assertTrue(HocrParser.parse("<html><body>no words</body></html>").isEmpty())
    }

    @Test
    fun assembler_twoColumnPage_keepsColumnsSeparateAndParsesDrafts() {
        val draft = OcrPageAssembler.assemble(twoColumnPage(), pageNumber = 1, widthPx = pageW, heightPx = pageH)

        assertEquals(PdfLayoutType.TWO_COLUMN, draft.layout)
        assertEquals(2, draft.columnCount)
        assertFalse(draft.columnsMerged)
        assertEquals(4, draft.records.size)
        assertEquals(0.95f, draft.confidence, 0.001f)

        val first = draft.records[0]
        assertEquals(0, first.columnIndex)
        assertEquals("W6-101", first.serialCode)
        assertEquals("নমুনা সদস্য এক", first.fullNameBn)
        assertEquals("নমুনা অভিভাবক", first.guardianNameBn)
        assertEquals("হোল্ডিং-১২", first.householdNo)
        assertEquals("উত্তর পাড়া", first.areaNameBn)
        // Reading order: column 1 top-to-bottom, then column 2
        assertEquals(listOf("W6-101", "W6-102", "W6-201", "W6-202"), draft.records.map { it.serialCode })
        assertEquals(listOf(0, 0, 1, 1), draft.records.map { it.columnIndex })
    }

    @Test
    fun assembler_ocrDraftsNeverCarryFabricatedReferenceAndAreFlaggedForReview() {
        val draft = OcrPageAssembler.assemble(twoColumnPage(), 1, pageW, pageH)
        draft.records.forEach { r ->
            assertEquals("OCR must not invent a reference number", "", r.referenceMasked)
            assertNotNull(r.warning)
            assertTrue("Every OCR draft needs manual review: ${r.warning}", r.warning!!.contains("OCR খসড়া"))
            assertTrue(r.warning!!.contains("রেফারেন্স নম্বর OCR থেকে সংগ্রহ করা হয়নি"))
            assertFalse(r.warning!!.contains("ক্রমিক নম্বর পাঠযোগ্য হয়নি"))
        }
    }

    @Test
    fun assembler_lowConfidenceAndMissingSerial_addMandatoryReviewWarnings() {
        val draft = OcrPageAssembler.assemble(twoColumnPage(conf = 55), 2, pageW, pageH)
        assertTrue(draft.confidence < 0.6f)
        draft.records.forEach { r ->
            assertTrue(r.warning!!.contains("নিম্ন OCR আত্মবিশ্বাস"))
            assertTrue(r.warning!!.contains("OCR খসড়া"))
        }

        // No serial number in the text -> placeholder serial is flagged, never presented as real
        val noSerial = twoColumnPage().let { res ->
            res.copy(words = res.words.map { w -> if (w.text.startsWith("W6-")) w.copy(text = "নামঃ আলী") else w })
        }
        val flagged = OcrPageAssembler.assemble(noSerial, 3, pageW, pageH).records
        assertTrue(flagged.isNotEmpty())
        flagged.forEach { r ->
            assertTrue(r.serialCode.startsWith("W6-P3C")) // engine placeholder, clearly positional
            assertTrue(r.warning!!.contains("ক্রমিক নম্বর পাঠযোগ্য হয়নি"))
        }
    }

    @Test
    fun assembler_bengaliSerialDigitsAndThreeColumnPage() {
        val words = listOf(
            record(100, 40, "ক্রমিক ১২৩", "নমুনা সদস্য এক"),
            record(300, 440, "W6-222", "নমুনা সদস্য দুই"),
            record(100, 840, "W6-333", "নমুনা সদস্য তিন")
        ).flatten()
        val draft = OcrPageAssembler.assemble(OcrPageResult("5.5.1-test", words, 95), 4, 1200, 1400)

        assertEquals(PdfLayoutType.THREE_COLUMN, draft.layout)
        assertEquals(3, draft.columnCount)
        assertFalse(draft.columnsMerged)
        assertEquals(3, draft.records.size)
        assertEquals("W6-১২৩", draft.records[0].serialCode)
    }

    @Test
    fun assembler_emptyPageAndDegenerateInputs_returnEmptyLayoutWithNoDrafts() {
        val empty = OcrPageAssembler.assemble(OcrPageResult("5.5.1-test", emptyList(), 0), 1, pageW, pageH)
        assertEquals(PdfLayoutType.EMPTY, empty.layout)
        assertEquals(0, empty.columnCount)
        assertTrue(empty.records.isEmpty())

        val degenerate = OcrPageAssembler.assemble(twoColumnPage(), 1, 0, 0)
        assertEquals(PdfLayoutType.EMPTY, degenerate.layout)
        assertTrue(degenerate.records.isEmpty())
    }

    @Test
    fun assembler_missingGuardian_isFlaggedInsteadOfInvented() {
        val words = listOf(
            line(100, 40, listOf("W6-301")),
            line(134, 40, listOf("নামঃ", "শুধু", "নাম")),
            line(234, 40, listOf("W6-302")),
            line(268, 40, listOf("নামঃ", "দ্বিতীয়", "নাম"))
        ).flatten()
        val draft = OcrPageAssembler.assemble(OcrPageResult("5.5.1-test", words, 95), 5, pageW, pageH)
        assertEquals(2, draft.records.size)
        draft.records.forEach { r ->
            assertEquals("অনির্ধারিত (রিভিউ প্রয়োজন)", r.guardianNameBn)
            assertFalse(r.fullNameBn.isBlank())
            assertTrue(r.warning!!.contains("অভিভাবকের নাম পাওয়া যায়নি"))
        }
    }

    @Test
    fun groupIntoRecordBlocks_splitsOnLargeGapEvenWithoutSerialNumbers() {
        val words = listOf(
            line(100, 40, listOf("নামঃ", "প্রথম", "ব্যক্তি")),
            line(134, 40, listOf("পিতাঃ", "পিতা", "এক")),
            // large vertical gap (>> 1.7 line heights) starts a new record
            line(400, 40, listOf("নামঃ", "দ্বিতীয়", "ব্যক্তি")),
            line(434, 40, listOf("পিতাঃ", "পিতা", "দুই"))
        ).flatten()
        val draft = OcrPageAssembler.assemble(OcrPageResult("5.5.1-test", words, 95), 6, pageW, pageH)
        assertEquals(2, draft.records.size)
        assertEquals("প্রথম ব্যক্তি", draft.records[0].fullNameBn)
        assertEquals("দ্বিতীয় ব্যক্তি", draft.records[1].fullNameBn)
    }
}
