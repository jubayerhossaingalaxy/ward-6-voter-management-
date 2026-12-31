package com.example.data.pdf

import com.example.domain.model.NormalizedRect
import com.example.domain.model.ParsedRecordDraft
import com.example.domain.model.PdfLayoutType
import com.example.domain.model.TextBlock

/** A single word recognised by the OCR engine with its pixel bounding box (Tesseract `x_wconf`, 0..100). */
data class OcrWord(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val confidence: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

/** Raw output of one real OCR pass over a page bitmap. */
data class OcrPageResult(
    val engineVersion: String,
    val words: List<OcrWord>,
    val meanConfidence: Int
)

/** Layout + record drafts assembled from OCR words (pure Kotlin; no Android dependency). */
data class OcrPageDraft(
    val pageNumber: Int,
    val widthPx: Int,
    val heightPx: Int,
    val layout: PdfLayoutType,
    val columnCount: Int,
    val columnsMerged: Boolean,
    val confidence: Float,
    val records: List<ParsedRecordDraft>
)

/**
 * Parses Tesseract hOCR (`<span class='ocrx_word' title='bbox l t r b; x_wconf NN'>text</span>`).
 * Tesseract emits single-quoted attributes; double quotes are accepted too for robustness.
 */
object HocrParser {
    private val WORD_SPAN = Regex(
        "<span\\s+class=['\"]ocrx_word['\"][^>]*?title=['\"]bbox\\s+(\\d+)\\s+(\\d+)\\s+(\\d+)\\s+(\\d+);\\s*x_wconf\\s+(\\d+)['\"][^>]*>(.*?)</span>",
        RegexOption.DOT_MATCHES_ALL
    )
    private val DECIMAL_ENTITY = Regex("&#(\\d+);")
    private val HEX_ENTITY = Regex("&#x([0-9a-fA-F]+);")

    fun parse(hocr: String): List<OcrWord> = WORD_SPAN.findAll(hocr).mapNotNull { m ->
        val g = m.groupValues
        // groups: 1-4 = bbox left/top/right/bottom, 5 = x_wconf, 6 = escaped word text
        val text = unescapeHtml(g[6])
        if (text.isBlank()) null
        else OcrWord(
            text = text.trim(),
            left = g[1].toInt(),
            top = g[2].toInt(),
            right = g[3].toInt(),
            bottom = g[4].toInt(),
            confidence = g[5].toInt().coerceIn(0, 100)
        )
    }.toList()

    /** Unescapes the XML entities Tesseract emits; `&amp;` last so `&amp;lt;` stays a literal `&lt;`. */
    fun unescapeHtml(raw: String): String = raw
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace(HEX_ENTITY) { m -> codePointsToString(m.groupValues[1].toInt(16)) }
        .replace(DECIMAL_ENTITY) { m -> m.groupValues[1].toInt().let(::codePointsToString) }
        .replace("&amp;", "&")

    private fun codePointsToString(codePoint: Int): String =
        if (Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else ""
}

/**
 * Turns OCR words into column regions, record blocks and [ParsedRecordDraft]s using the shared
 * [PdfLayoutEngine] (so the same "never merge adjacent columns" invariants apply to real OCR).
 * Never invents data: fields the OCR text does not contain stay empty/flagged for manual review.
 */
object OcrPageAssembler {
    private const val RECORD_GAP_FACTOR = 1.7f
    private const val SAME_LINE_BAND = 0.35f
    private const val SERIAL_PREFIX = "W6"
    private const val ENGINE_PLACEHOLDER_MARKER = "$SERIAL_PREFIX-P"
    private val SERIAL_LINE = Regex("""^\s*(W\d+-\d{3,6}|ক্রমিক[:\sঃ]*[\d০-৯]+)""")

    fun assemble(result: OcrPageResult, pageNumber: Int, widthPx: Int, heightPx: Int): OcrPageDraft {
        if (result.words.isEmpty() || widthPx <= 0 || heightPx <= 0) {
            return OcrPageDraft(pageNumber, widthPx, heightPx, PdfLayoutType.EMPTY, 0, false, 0f, emptyList())
        }
        val w = widthPx.toFloat()
        val h = heightPx.toFloat()
        val wordBlocks = result.words.map { word ->
            TextBlock(
                text = word.text,
                bounds = NormalizedRect(word.left / w, word.top / h, word.right / w, word.bottom / h),
                pageNumber = pageNumber,
                confidence = word.confidence / 100f
            )
        }
        val columnRegions = PdfLayoutEngine.detectColumns(wordBlocks)
        val layout = PdfLayoutEngine.classifyLayout(columnRegions)
        val merged = PdfLayoutEngine.detectMergedColumnCrossings(wordBlocks, columnRegions)
        val recordRegions = columnRegions.mapNotNull { region ->
            val recordBlocks = groupIntoRecordBlocks(region.blocks)
            if (recordBlocks.isEmpty()) null else region.copy(blocks = recordBlocks)
        }
        val drafts = PdfLayoutEngine.extractRecordDrafts(recordRegions).map { it.asOcrDraft() }
        val confidence = result.words.map { it.confidence }.average().toFloat() / 100f
        return OcrPageDraft(
            pageNumber = pageNumber,
            widthPx = widthPx,
            heightPx = heightPx,
            layout = layout,
            columnCount = columnRegions.size,
            columnsMerged = merged,
            confidence = confidence,
            records = drafts
        )
    }

    /** Groups a column's word blocks (sorted top-left first) into lines, then lines into record blocks. */
    fun groupIntoRecordBlocks(blocks: List<TextBlock>): List<TextBlock> {
        if (blocks.isEmpty()) return emptyList()
        val sorted = blocks.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
        val lines = mutableListOf<List<TextBlock>>()
        var current = mutableListOf(sorted.first())
        var lineTop = sorted.first().bounds.top
        var lineBottom = sorted.first().bounds.bottom
        for (block in sorted.drop(1)) {
            val band = (lineBottom - lineTop) * SAME_LINE_BAND
            if (block.bounds.top <= lineBottom - band) {
                current.add(block)
                lineTop = minOf(lineTop, block.bounds.top)
                lineBottom = maxOf(lineBottom, block.bounds.bottom)
            } else {
                lines.add(current)
                current = mutableListOf(block)
                lineTop = block.bounds.top
                lineBottom = block.bounds.bottom
            }
        }
        lines.add(current)

        val heights = lines.map { line -> (line.maxOf { it.bounds.bottom } - line.minOf { it.bounds.top }).coerceAtLeast(0.005f) }.sorted()
        val medianHeight = heights[heights.size / 2]

        val records = mutableListOf<MutableList<List<TextBlock>>>()
        var acc = mutableListOf(lines.first())
        for (i in 1 until lines.size) {
            val previous = lines[i - 1]
            val line = lines[i]
            val gap = line.minOf { it.bounds.top } - previous.maxOf { it.bounds.bottom }
            val lineStartsWithSerial = SERIAL_LINE.containsMatchIn(lineText(line))
            // A second serial-number line always begins a new record; otherwise a large vertical gap does.
            val accAlreadyHasSerialBody = acc.size > 1 || SERIAL_LINE.containsMatchIn(lineText(acc.first()))
            val startsNewRecord = gap > medianHeight * RECORD_GAP_FACTOR ||
                (lineStartsWithSerial && accAlreadyHasSerialBody)
            if (startsNewRecord) {
                records.add(acc)
                acc = mutableListOf(line)
            } else {
                acc.add(line)
            }
        }
        records.add(acc)

        return records.map { recordLines ->
            val words = recordLines.flatten()
            val leftBound = words.minOf { it.bounds.left }
            val topBound = words.minOf { it.bounds.top }
            val rightBound = words.maxOf { it.bounds.right }
            val bottomBound = words.maxOf { it.bounds.bottom }
            TextBlock(
                text = recordLines.joinToString("\n") { lineText(it) },
                bounds = NormalizedRect(leftBound, topBound, rightBound, bottomBound),
                pageNumber = words.first().pageNumber,
                confidence = (words.sumOf { it.confidence.toDouble() } / words.size).toFloat()
            )
        }
    }

    private fun lineText(line: List<TextBlock>): String =
        line.sortedBy { it.bounds.left }.joinToString(" ") { PdfLayoutEngine.normalizeBengaliText(it.text) }

    /**
     * OCR drafts never carry a fabricated reference number, and every one of them is flagged for
     * manual review because the engine can mis-read conjuncts (যুক্তাক্ষর) and digits.
     */
    private fun ParsedRecordDraft.asOcrDraft(): ParsedRecordDraft {
        val serialWasInferred = serialCode.startsWith(ENGINE_PLACEHOLDER_MARKER)
        val notes = buildList {
            add(warning)
            add("OCR খসড়া — ম্যানুয়াল যাচাই প্রয়োজন")
            if (serialWasInferred) add("ক্রমিক নম্বর পাঠযোগ্য হয়নি — ম্যানুয়াল এন্ট্রি প্রয়োজন")
            add("রেফারেন্স নম্বর OCR থেকে সংগ্রহ করা হয়নি")
        }.filterNotNull().distinct()
        return copy(
            referenceMasked = "",
            warning = notes.joinToString(" • ")
        )
    }
}
