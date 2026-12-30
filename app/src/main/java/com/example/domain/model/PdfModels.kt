package com.example.domain.model

enum class PdfLayoutType(val labelBn: String, val expectedColumns: Int) {
    ONE_COLUMN("১-কলাম লেআউট", 1),
    TWO_COLUMN("২-কলাম লেআউট", 2),
    THREE_COLUMN("৩-কলাম লেআউট", 3),
    MIXED("মিশ্র লেআউট", 2),
    EMPTY("ফাঁকা পৃষ্ঠা", 0),
    CORRUPTED("আংশিক ক্ষতিগ্রস্ত", 0)
}

enum class PdfSourceMode(val labelBn: String) {
    TEXT_BASED("টেক্সট-ভিত্তিক PDF"),
    SCANNED_OCR("স্ক্যানকৃত PDF (OCR প্রি-প্রসেস)")
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
}

data class TextBlock(
    val text: String,
    val bounds: NormalizedRect,
    val pageNumber: Int,
    val confidence: Float = 1.0f
)

data class ColumnRegion(
    val columnIndex: Int,
    val xStart: Float,
    val xEnd: Float,
    val blocks: List<TextBlock>
)

data class ParsedRecordDraft(
    val pageNumber: Int,
    val columnIndex: Int,
    val serialCode: String,
    val fullNameBn: String,
    val guardianNameBn: String,
    val areaNameBn: String,
    val householdNo: String,
    val referenceMasked: String,
    val confidence: Float,
    val warning: String? = null
)

data class PageInspectionResult(
    val pageNumber: Int,
    val widthPx: Int,
    val heightPx: Int,
    val isLandscape: Boolean,
    val rotationDegrees: Int,
    val detectedLayout: PdfLayoutType,
    val detectedColumnCount: Int,
    val sourceMode: PdfSourceMode,
    val confidence: Float,
    val columnsMergedDetected: Boolean,
    val extractedRecords: List<ParsedRecordDraft>,
    val issues: List<String>
)

data class FixtureTestSpec(
    val id: String,
    val titleBn: String,
    val descriptionBn: String,
    val expectedLayout: PdfLayoutType,
    val expectedColumns: Int,
    val expectedMinRecords: Int,
    val sourceMode: PdfSourceMode,
    val rotatedDegrees: Int = 0,
    val lowResolution: Boolean = false
)

data class FixtureTestResult(
    val spec: FixtureTestSpec,
    val detectedLayout: PdfLayoutType,
    val detectedColumns: Int,
    val extractedRecordCount: Int,
    val columnsMerged: Boolean,
    val confidence: Float,
    val passed: Boolean,
    val detailBn: String
)
