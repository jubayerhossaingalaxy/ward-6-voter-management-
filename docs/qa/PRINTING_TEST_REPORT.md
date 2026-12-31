# Printing & Document Generator Test Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Source Files:** `app/src/main/java/com/example/data/pdf/DocumentGenerator.kt` (list, slip and template generators), `ui/studio/DocumentTemplateModels.kt` (`resolvePageDimensionsPt`)  
**Last executed:** 2026-12-31 (continuous execution session 1)

## Status Breakdown

| Test ID | Feature | Test Description | Expected Result | Actual Result | Environment | Evidence | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| PRT-01 | A4 Layout & Typography Audit | Verify `PdfDocument` A4 dimensions (595×842pt) & Bengali font loading | Neutral administrative PDF with Bengali headers, footers, page numbers, SHA-256 checksum | **Session 1 correction:** the "bundled `hind_siliguri`" file in the original audit was a Latin-only subset with **no Bengali glyphs** (SEC-09). It has been replaced with the genuine OFL Hind Siliguri. Drawn copy is strictly neutral (static audit of the generator's literal strings) | Static Code Audit | `DocumentGenerator.kt`, `SECURITY_FINDINGS.md` SEC-09 | `PASS` (font fix); glyph shaping on real output `PENDING` device |
| PRT-02 | Android `PrintManager` Integration | Verify `PrintDocumentAdapter` (`onLayout`, `onWrite`, `ISO_A4`) and cancellation check | Clean streaming copy via `FileInputStream` -> `FileOutputStream` | Verified in code (unchanged) | Static Code Audit | `DocumentGenerator.kt` | `PASS` (audit); runtime `PENDING` device |
| PRT-03 | `FileProvider` Sharing Security | Verify content URI sharing uses `${packageName}.fileprovider` + `FLAG_GRANT_READ_URI_PERMISSION` | No `file://` URI exposure | Verified in code (unchanged) | Static Code Audit | `DocumentGenerator.kt`, `res/xml/file_paths.xml` | `PASS` (audit) |
| PRT-04 | Physical Printer Output & Conjunct Shaping | Print real multi-page Bengali A4 PDF to a printer and inspect glyph shaping | Clean Bengali conjuncts (`যুক্তাক্ষর`), accurate margins | Not executed (no printer / print spooler) | — | — | `PENDING` (EXT-02) |
| PRT-05 | List PDF pagination plan (DOC-01, testable half) | A4 portrait 11 cards/page, A6 5, A4 landscape 7, empty set = 1 page, minimum 1 card, page geometry per size | Exact plan | 2/2 `DocumentLayoutPlanTest` | JVM | `DocumentLayoutPlanTest.kt` | `PASS` |
| PRT-06 | PDF byte verification on JVM | Assert real PDF bytes, page objects, `/MediaBox [0 0 595 842]`, checksum | — | **Not possible on a JVM:** `android.graphics.pdf.PdfDocument` is non-functional even in Robolectric native graphics mode (`IllegalStateException: document is closed!` from `startPage`); the byte-level test was removed instead of kept as a false signal | Robolectric native mode | session log | `BLOCKED (external)` → needs a device (EXT-02) |

## Notes

- The pagination math now lives in the pure `planListPages` (same numbers as before); `DocumentGenerator.generateA4Pdf` consumes it. No rendering behaviour changed.
- `SHA-256` checksums are computed from the written file (`HashUtils.sha256HexBytes(outFile.readBytes())`) and stored in `document_metadata.sha256Checksum`; their correctness is covered by `BackupEnvelopeAndRestoreTest` for the same helper.
