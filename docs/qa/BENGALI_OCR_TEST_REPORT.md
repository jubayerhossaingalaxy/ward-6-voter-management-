# Bengali OCR & PDF Engine Test Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Source File:** `app/src/main/java/com/example/data/pdf/PdfProcessor.kt` (197 lines)  

## Critical Honesty Finding
**Live on-device Bengali Tesseract OCR is NOT implemented / `BLOCKED`:**
- `app/src/main/assets/` does **not** exist (`NO_ASSETS_DIR`).
- No Tesseract library (`tess-two` / `tesseract4android`) is declared in `app/build.gradle.kts` or `gradle/libs.versions.toml` (`NO_TESSERACT_DEP`).
- `ben.traineddata` is **not** bundled.
- `PdfProcessor.inspectPdfUri()` currently performs real Android `PdfRenderer` rasterization and image preprocessing (`PdfImagePreprocessor.analyzeAndPreprocess`), **then** builds synthetic layout estimation blocks via `PdfLayoutEngine.buildSyntheticBlocks(...)` (L88) and explicitly attaches a Bengali note stating that bundling Tesseract Bengali trained data is required for live scanned OCR (L99).

## Detailed Test Results

| Test ID | Feature | Test Description | Expected Result | Actual Result | Environment | Evidence | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OCR-01 | 10-Case PDF Layout Regression Suite (A–J) | Validate 1/2/3-column separation, empty page, low-res confidence, rotation, mixed layout, corrupted PDF recovery | 10/10 pass, 0 merged columns | 10/10 passed in Robolectric (`J` safely returns `CORRUPTED`, `I` returns `EMPTY` with 0 records) | JVM + Robolectric SDK 36 | `MasterRbacAndSecurityTest.pdfProcessor_allTenFixturesPassWithoutColumnMerge` | `PASS` |
| OCR-02 | Column Crossing & Merge Detection | Detect block crossing 2-column gutter | Crossing flagged `true`; clean fixtures `false` | Passed | JVM | `RbacAndPdfEngineTest.pdfLayoutEngine_emptyPageAndMergeDetection` | `PASS` |
| OCR-03 | Zero-Width Space & Bengali Unicode Normalization | Normalize `\u200B`, `\r\n`, extra whitespace | Clean normalized Bengali text | Passed | JVM | `RbacAndPdfEngineTest.pdfLayoutEngine_normalizesZeroWidthSpacesAndWhitespace` | `PASS` |
| OCR-04 | Live Scanned Bengali Tesseract OCR | Run real optical character recognition on scanned Bengali voter-list PDF | Accurate Bengali text extraction from raster bitmap | **Missing `tesseract4android`/`tess-two` dependency and `assets/tessdata/ben.traineddata`** | Cloud build container | `ls app/src/main/assets` -> `NO_ASSETS_DIR`; `grep tesseract` -> `NO_TESSERACT_DEP` | `BLOCKED` |
| OCR-05 | Real Scanned Multi-Page PDF Accuracy | Benchmark CER/WER against real Bengali scanned fixtures | Measured character/word error rates | Cannot execute until OCR engine & traineddata are added | N/A | N/A | `NOT TESTED` |
