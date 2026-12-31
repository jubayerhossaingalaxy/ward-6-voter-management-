# Bengali OCR & PDF Engine Test Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Source files:** `app/src/main/java/com/example/data/pdf/PdfProcessor.kt`, `BengaliOcrEngine.kt`, `OcrPageAssembler.kt`, `PdfLayoutEngine.kt`, `PdfImagePreprocessor.kt`  
**Last executed:** 2026-12-31 (continuous execution session 1; previous report dated it `BLOCKED`)

## Engine facts (verified in session 1)

| Item | Value | How verified |
| --- | --- | --- |
| Library | `cz.adaptech.tesseract4android:tesseract4android:4.9.0` (JitPack, Apache-2.0), minSdk 21, ABIs arm64-v8a / armeabi-v7a / x86 / x86_64, AAR 12.8 MB | AAR downloaded and unlisted; `classes.jar` inspected with `javap` |
| Bundled Tesseract engine | **5.5.1** | `strings libtesseract.so` → `tesseract 5.5.1` |
| Java API | `com.googlecode.tesseract.android.TessBaseAPI` (`init`, `setPageSegMode`, `setImage(Bitmap)`, `getHOCRText`, `meanConfidence`, `version`) | `javap` listing |
| Bengali model (shipped) | `tessdata/ben.traineddata` from `tesseract-ocr/tessdata_fast` (integer LSTM), 855,841 bytes, SHA-256 `31163084c279aaebd376216f0c3d5c17ad4b5fee8db49dae79c20000b5de5964` — chosen over the larger `tessdata/main` float model by the benchmark below | downloaded from the official repository; bundled at `app/src/main/assets/tessdata/` |
| English model | `tessdata/eng.traineddata` from `tesseract-ocr/tessdata_fast`, 4,113,088 bytes, SHA-256 `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2` | same |
| Languages loaded | `ben+eng` (OEM LSTM only) | benchmark (below): the Bengali-only model maps ASCII serials like `W6-563` to `৮/6-563` |
| Page segmentation | `PSM_SINGLE_COLUMN` (4) | benchmark (below): `PSM_AUTO` silently dropped whole record lines |
| Font used for the benchmark | genuine Hind Siliguri Regular (OFL), the one shipped in `res/font` | see FONT-01 in `EXECUTION_PROGRESS.md` (the previous file was a Latin-only subset with no Bengali glyphs) |

## Detailed test results

| Test ID | Feature | Test description | Expected result | Actual result | Environment | Evidence | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OCR-01 | 10-case layout regression (A–J) | synthetic fixtures through `PdfLayoutEngine` | 10/10, 0 merged columns | 10/10 PASS | JVM + Robolectric | `MasterRbacAndSecurityTest.pdfProcessor_allTenFixturesPassWithoutColumnMerge`, re-run with the OCR dependency present (`OcrEngineFallbackTest.pdfProcessor_fixtureSuiteIsUnaffectedByTheOcrDependency`) | `PASS` |
| OCR-02 | Column crossing / merge detection | unchanged | `true` for crossing blocks | PASS | JVM | `RbacAndPdfEngineTest` | `PASS` |
| OCR-03 | Unicode normalisation | unchanged | clean Bengali text | PASS | JVM | `RbacAndPdfEngineTest` | `PASS` |
| OCR-04 | **Live Bengali OCR integration** | Real on-device engine (`BengaliOcrEngine`), trained data installed from assets, hOCR → words → columns → record drafts, honest fallback | Drafts returned when the engine works; zero fabricated records when it cannot | Implemented. Pipeline stages that run on a JVM are tested (11 tests). Engine behaviour confirmed with desktop Tesseract **5.5.0** + the shipped models (OCR-05). Native pass on an Android device: **NOT TESTED** (the `.so` is an Android library; Robolectric cannot load it — verified: `prepare()` reports `UNAVAILABLE` with a Bengali reason and `recognize()` returns `null`) | JVM + Robolectric + desktop Tesseract | `OcrPageAssemblerTest.kt` (8), `OcrEngineFallbackTest.kt` (3), `tools/ocr_benchmark.py` | `IMPLEMENTED + TESTED (JVM)` / device `PENDING` |
| OCR-05 | **Recognition accuracy (CER/WER)** | Synthetic 2-column voter-list pages (16 records/page, 1600 px = the app's OCR render width), degraded clean / scan (0.6° skew, blur, noise, JPEG q62) / low-res (2/3 resolution), 3 pages per cell, exactly the app's settings (`ben+eng`, OEM 1, PSM 4) | Measured error rates | See table below; evidence `docs/qa/evidence/ocr_benchmark_results.json` | Desktop Tesseract 5.5.0, Hind Siliguri | `tools/ocr_benchmark.py` | `PASS` (synthetic) — real scans `NOT TESTED` |
| OCR-06 | PSM selection | PSM 3 (auto) vs 4 vs 6 vs 11, 6 pages × 3 variants, ASCII serials | Pick the mode with the lowest CER and best serial recall | CER: 3 → 0.142 (lines dropped), 4 → 0.075, 6 → 0.074, 11 → 0.075; serial recall: 3 → 0.95, 4 → 1.00, 6 → 1.00, 11 → 0.82. **Chosen: PSM 4** | Desktop Tesseract 5.5.0 | `EXECUTION_PROGRESS.md` session notes, benchmark script | `PASS` |
| OCR-07 | Trained-data installer | `prepare()` must copy every model to `filesDir/tessdata` | both files present | PASS (after fixing a missing `mkdirs()` that the first test run caught — SEC-13) | Robolectric | `OcrEngineFallbackTest.trainedData_isBundledAndInstalledFromAssets` | `PASS` |
| OCR-08 | hOCR parsing | single/double-quoted attributes, `bbox`, `x_wconf` clamping, numeric/named entities, blank words | exact word boxes and text | PASS | JVM | `OcrPageAssemblerTest.hocrParser_readsWordBoxesConfidencesAndEntities` | `PASS` |
| OCR-09 | Draft integrity | OCR drafts never carry a fabricated reference number; every draft flagged for manual review; inferred serials flagged | as described | PASS | JVM | `OcrPageAssemblerTest.assembler_ocrDraftsNeverCarryFabricatedReferenceAndAreFlaggedForReview`, `…lowConfidenceAndMissingSerial…`, `…missingGuardian…` | `PASS` |
| OCR-10 | Column separation on OCR words | 1/2/3-column synthetic word clouds, Bengali-digit serials, large-gap record splitting, degenerate inputs | no column merge, correct reading order | PASS | JVM | `OcrPageAssemblerTest.assembler_*` | `PASS` |

## OCR-05 results (final run)

Engine: `tesseract 5.5.0`, `-l ben+eng --oem 1 --psm 4`, page 1600×2265 px, 16 records/page in 2 columns, 3 synthetic pages per cell. Metric: per-line CER/WER after column-aware grouping; recall = exact normalised-substring hit rate per record field. Raw data: `docs/qa/evidence/ocr_benchmark_results.json`.

Models compared with the same English model (`tessdata_fast/eng.traineddata`):
- **A** — `ben` from `tesseract-ocr/tessdata` (float LSTM + legacy, 1.79 MB)
- **B (shipped)** — `ben` from `tesseract-ocr/tessdata_fast` (integer LSTM, 0.86 MB)

| Model | ascii / clean | ascii / scan | ascii / low-res | bn-serial / clean | bn-serial / scan | bn-serial / low-res |
| --- | --- | --- | --- | --- | --- | --- |
| **A** CER | 0.074 | 0.056 | 0.135 | 0.104 | 0.078 | 0.163 |
| **A** WER | 0.129 | 0.099 | 0.203 | 0.180 | 0.151 | 0.248 |
| **A** name recall | 0.62 | 0.85 | 0.62 | 0.62 | 0.85 | 0.62 |
| **A** guardian recall | 0.83 | 0.79 | 0.50 | 0.83 | 0.79 | 0.50 |
| **A** serial recall | 1.00 | 1.00 | 0.98 | 0.27 | 0.21 | 0.23 |
| **A** s/page | 3.4 | 3.6 | 3.2 | 3.9 | 3.9 | 3.6 |
| **B (shipped)** CER | 0.073 | 0.060 | 0.129 | 0.085 | 0.057 | 0.122 |
| **B (shipped)** WER | 0.112 | 0.096 | 0.192 | 0.142 | 0.100 | 0.185 |
| **B (shipped)** name recall | 0.69 | 0.85 | 0.67 | 0.65 | 0.81 | 0.62 |
| **B (shipped)** guardian recall | 0.96 | 0.88 | 0.52 | 0.96 | 0.90 | 0.52 |
| **B (shipped)** serial recall | 1.00 | 0.98 | 0.96 | 0.52 | 0.77 | 0.88 |
| **B (shipped)** s/page | 2.9 | 3.2 | 2.4 | 3.0 | 2.7 | 2.4 |

**Means over the six cells** (on 2 vCPU):

| Model | CER | WER | Name recall | Guardian recall | Serial recall | s/page |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **A** | 0.102 | 0.168 | 0.70 | 0.71 | 0.61 | 3.6 |
| **B (shipped)** | 0.088 | 0.138 | 0.72 | 0.79 | 0.85 | 2.8 |

Key observations:
- **ASCII serials (`W6-563`) are read essentially perfectly** with `ben+eng` (0.96–1.00). **Bengali-digit serials (`ক্রমিক: ১২৩`) are far less reliable** (0.21–0.88): the "ক্রমিক" label and Bengali digits are frequently mis-read. Serial codes that must be machine-matched should use ASCII digits; otherwise the draft is flagged "ক্রমিক নম্বর পাঠযোগ্য হয়নি".
- Exact name recall is only 0.62–0.85: Bengali conjuncts (যুক্তাক্ষর) and vowel signs are the main error source even on clean renders. This is why every OCR draft is mandatory-review and never auto-committed.
- Low-resolution input (2/3 scale, then up-scaled) roughly doubles CER; the app renders pages at 1600 px to avoid this.
- Model **B** is shipped: better or equal on every aggregate and ~22 % faster on this CPU. Three synthetic pages per cell is a small sample; real scans will differ.


Interpretation and limits:

- CER/WER are computed per line after column-aware grouping, so interleaved reading order between the two columns does not penalise the score; "name / guardian / serial recall" are exact normalised-substring matches over the whole page (a strict measure: one mis-read conjunct counts as a miss).
- The pages are **synthetic** renders (no real voter list exists in the sandbox; none should). Real phone scans add perspective distortion, fingerprints and variable lighting; expect worse numbers. This is why every OCR draft is mandatory-review and OCR never fills a reference number.
- Desktop timings (3–4 s/page on 2 vCPU at 1600 px) are not a phone measurement.

## Previous honesty finding, now resolved

- `NO_TESSERACT_DEP` / `NO_ASSETS_DIR` (2026-12-30): **resolved** — the dependency (JitPack), `assets/tessdata/ben.traineddata` and `eng.traineddata` are bundled, `PdfProcessor.inspectPdfUri()` runs a real OCR pass, and the "layout estimation only" note is replaced by either real drafts or an honest reason (`OCR চালানো যায়নি: <reason>` / `কোনো পাঠযোগ্য টেক্সট শনাক্ত হয়নি`).
