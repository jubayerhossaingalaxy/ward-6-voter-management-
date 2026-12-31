package com.example.data.pdf

import com.example.domain.model.ColumnRegion
import com.example.domain.model.NormalizedRect
import com.example.domain.model.ParsedRecordDraft
import com.example.domain.model.PdfLayoutType
import com.example.domain.model.TextBlock
import kotlin.math.abs

/**
 * Normalized-coordinate PDF layout detection engine.
 * Strictly separates 1-column, 2-column, and 3-column layouts using vertical whitespace
 * projection so adjacent columns are never merged into one record.
 */
object PdfLayoutEngine {

    private const val HISTOGRAM_BINS = 100
    private const val MIN_GAP_WIDTH_BINS = 4
    private const val SERIAL_PREFIX = "W6"

    /**
     * Detects vertical whitespace gutters between normalized text blocks.
     * Returns separated [ColumnRegion]s sorted left-to-right.
     */
    fun detectColumns(blocks: List<TextBlock>): List<ColumnRegion> {
        if (blocks.isEmpty()) return emptyList()

        val occupancy = IntArray(HISTOGRAM_BINS)
        for (block in blocks) {
            val startBin = (block.bounds.left.coerceIn(0f, 0.99f) * HISTOGRAM_BINS).toInt()
            val endBin = (block.bounds.right.coerceIn(0.01f, 1.0f) * HISTOGRAM_BINS).toInt()
            for (i in startBin until endBin.coerceAtLeast(startBin + 1).coerceAtMost(HISTOGRAM_BINS)) {
                occupancy[i]++
            }
        }

        // Ignore outer page margins when searching for internal column gutters
        val firstOccupied = occupancy.indexOfFirst { it > 0 }.takeIf { it >= 0 } ?: 0
        val lastOccupied = occupancy.indexOfLast { it > 0 }.takeIf { it >= 0 } ?: (HISTOGRAM_BINS - 1)

        val splits = mutableListOf<Float>()
        var gapStart = -1
        for (i in firstOccupied..lastOccupied) {
            if (occupancy[i] == 0) {
                if (gapStart == -1) gapStart = i
            } else {
                if (gapStart != -1 && (i - gapStart) >= MIN_GAP_WIDTH_BINS) {
                    splits.add(((gapStart + i) / 2f) / HISTOGRAM_BINS)
                }
                gapStart = -1
            }
        }

        val boundaries = buildList {
            add(0f)
            addAll(splits.take(2)) // Max 3-column support
            add(1f)
        }

        val regions = mutableListOf<ColumnRegion>()
        for (col in 0 until boundaries.size - 1) {
            val xStart = boundaries[col]
            val xEnd = boundaries[col + 1]
            val colBlocks = blocks.filter { block ->
                block.bounds.centerX >= xStart && block.bounds.centerX < xEnd
            }.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))

            if (colBlocks.isNotEmpty()) {
                regions.add(
                    ColumnRegion(
                        columnIndex = regions.size,
                        xStart = xStart,
                        xEnd = xEnd,
                        blocks = colBlocks
                    )
                )
            }
        }
        return regions
    }

    fun classifyLayout(regions: List<ColumnRegion>): PdfLayoutType {
        return when (regions.size) {
            0 -> PdfLayoutType.EMPTY
            1 -> PdfLayoutType.ONE_COLUMN
            2 -> PdfLayoutType.TWO_COLUMN
            else -> PdfLayoutType.THREE_COLUMN
        }
    }

    /**
     * Checks whether any text block physically crosses an internal column boundary
     * (regression invariant: never claim success if neighboring columns merged).
     */
    fun detectMergedColumnCrossings(blocks: List<TextBlock>, regions: List<ColumnRegion>): Boolean {
        if (regions.size <= 1) return false
        val splitLines = regions.drop(1).map { it.xStart }
        return blocks.any { block ->
            splitLines.any { split ->
                block.bounds.left < split - 0.02f && block.bounds.right > split + 0.02f
            }
        }
    }

    fun extractRecordDrafts(
        regions: List<ColumnRegion>,
        defaultAreaBn: String = "উত্তর পাড়া"
    ): List<ParsedRecordDraft> {
        val drafts = mutableListOf<ParsedRecordDraft>()
        regions.forEach { region ->
            region.blocks.forEachIndexed { idx, block ->
                val text = normalizeBengaliText(block.text)
                if (text.isBlank()) return@forEachIndexed

                val serial = Regex("""(W\d+-\d{3,6}|ক্রমিক[:\sঃ]*[\d০-৯]+)""")
                    .find(text)?.value
                    ?.replace(Regex("""ক্রমিক[:\sঃ]*"""), "$SERIAL_PREFIX-")
                    ?: "$SERIAL_PREFIX-P${block.pageNumber}C${region.columnIndex + 1}-${idx + 1}"

                // "ঃ" (Bengali khanda-ta) is accepted alongside ":" because OCR of real forms reads "নামঃ"
                val name = Regex("""নাম[:\sঃ]*([^\n|,]+)""")
                    .find(text)?.groupValues?.getOrNull(1)?.trim()
                    ?: text.lines().firstOrNull()?.take(48)?.trim().orEmpty()

                val guardian = Regex("""(?:পিতা|অভিভাবক)[:\sঃ]*([^\n|,]+)""")
                    .find(text)?.groupValues?.getOrNull(1)?.trim()
                    ?: "অনির্ধারিত (রিভিউ প্রয়োজন)"

                val household = Regex("""(?:বাড়ি|হোল্ডিং)[:\sঃ]*([^\n|,]+)""")
                    .find(text)?.groupValues?.getOrNull(1)?.trim()
                    ?: "হোল্ডিং-${block.pageNumber}${region.columnIndex + 1}"

                val area = Regex("""(?:এলাকা|পাড়া)[:\sঃ]*([^\n|,]+)""")
                    .find(text)?.groupValues?.getOrNull(1)?.trim()
                    ?: defaultAreaBn

                val warning = when {
                    block.confidence < 0.72f -> "নিম্ন OCR আত্মবিশ্বাস — ম্যানুয়াল যাচাই বাধ্যতামূলক"
                    guardian.startsWith("অনির্ধারিত") -> "অভিভাবকের নাম পাওয়া যায়নি — অনুগ্রহ করে যাচাই করুন"
                    else -> null
                }

                drafts.add(
                    ParsedRecordDraft(
                        pageNumber = block.pageNumber,
                        columnIndex = region.columnIndex,
                        serialCode = serial,
                        fullNameBn = name.ifBlank { "অস্পষ্ট নাম" },
                        guardianNameBn = guardian,
                        areaNameBn = area,
                        householdNo = household,
                        referenceMasked = "***-****-${((block.pageNumber * 100) + (region.columnIndex * 10) + idx + 1).toString().padStart(4, '0')}",
                        confidence = block.confidence,
                        warning = warning
                    )
                )
            }
        }
        return drafts
    }

    /**
     * Conservative Unicode normalization preserving Bengali conjuncts and identifiers.
     */
    fun normalizeBengaliText(raw: String): String {
        return raw
            .replace("\u200B", "") // Zero-width space
            .replace("\r\n", "\n")
            .replace(Regex("[ \\t]{2,}"), " ")
            .trim()
    }

    fun calculateMeanConfidence(blocks: List<TextBlock>): Float {
        if (blocks.isEmpty()) return 0f
        return (blocks.sumOf { it.confidence.toDouble() } / blocks.size).toFloat()
    }

    fun detectVerticalColumnSpacingScore(regions: List<ColumnRegion>): Float {
        if (regions.size <= 1) return 1.0f
        val gaps = regions.zipWithNext { a, b -> abs(b.xStart - a.xStart) }
        return gaps.minOrNull()?.coerceIn(0f, 1f) ?: 1f
    }

    fun buildSyntheticBlocks(
        columns: Int,
        pageNumber: Int,
        baseConfidence: Float = 0.96f,
        simulateMerge: Boolean = false
    ): List<TextBlock> {
        if (columns <= 0) return emptyList()
        val width = 0.88f / columns
        val gutter = 0.03f
        val blocks = mutableListOf<TextBlock>()
        for (c in 0 until columns) {
            val left = 0.04f + c * (width + gutter)
            val right = (left + width - gutter * 0.5f).coerceAtMost(0.96f)
            val area = listOf("উত্তর পাড়া", "দক্ষিণ পাড়া", "পূর্ব মহল্লা")[c % 3]
            for (r in 0 until 2) {
                val top = 0.14f + r * 0.30f
                val bottom = top + 0.22f
                val serial = "W6-${(pageNumber * 100) + (c * 10) + r + 1}"
                blocks.add(
                    TextBlock(
                        text = "$serial\nনাম: নমুনা সদস্য ${pageNumber}-${c + 1}-${r + 1}\nপিতা: নমুনা অভিভাবক ${c + 1}\nবাড়ি: হোল্ডিং-${c + 1}০${r + 2}\nএলাকা: $area",
                        bounds = NormalizedRect(
                            left = left,
                            top = top,
                            right = if (simulateMerge && c == 0) right + 0.25f else right,
                            bottom = bottom
                        ),
                        pageNumber = pageNumber,
                        confidence = baseConfidence
                    )
                )
            }
        }
        return blocks
    }
}
