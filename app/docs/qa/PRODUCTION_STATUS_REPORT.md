# Production Data Implementation Status Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান (`com.aistudio.wardvotersearch.sklqmr`)
**Creator:** মোঃ শাকিল
**Schema Version:** Room SQLite `v3` (`MIGRATION_1_2`, `MIGRATION_2_3`)
**Last reviewed:** 2026-12-31 (continuous execution session 1; "Tested" = executed in this session, see `docs/qa/EXECUTION_PROGRESS.md`)

## Truthful Feature Status Matrix

| Requirement | Status | Notes |
| --- | --- | --- |
| Remove fake/demo records from Production Mode | **Implemented + Tested** | `SyntheticSeedData.buildRecords()` returns `emptyList()`. `ProductionDataImplementationTest.productionAreas_matchWard6HierarchyWithZeroFakeRecords` asserts 0 records. Guest Demo Mode remains completely isolated (`GuestDemoModeTest` 9/9). |
| Real Ward 6 Area Hierarchy (`৬ নং ওয়ার্ড`, `পদুঘর`, `উলাক`, `বাড়ীখালী`) | **Implemented + Tested** | `area_configurations` with `parentAreaCode` and `isMainArea`; cached counts refreshed on insert/delete/restore. |
| Full `AuthorizedRecordEntity` fields | **Implemented + Tested** | Round-trip of all v3 fields through backup + restore verified (`BackupEnvelopeAndRestoreTest`). |
| Room `v1 → v2 → v3` and `v2 → v3` Migrations | **Implemented + Tested** | `roomMigration2To3_passesFullRoomSchemaValidation` (Robolectric, real v2 schema on disk). |
| Indexed Search + filters + pagination + history | **Implemented + Tested** | `advancedSearch_filtersByFieldAreaGenderSortPaginationAndHistory`. |
| Local PDF Import without fabricated data | **Implemented + Tested (JVM)** | Real `PdfRenderer` rasterisation (device) and, since 2026-12-31, a real **on-device Bengali OCR pass** (Tesseract 5.5.1, `ben+eng`, PSM 4) producing mandatory-review drafts. Engine unavailability is reported honestly with zero drafts (`OcrEngineFallbackTest`). The native pass on a device is **not yet tested** (no emulator). |
| Live On-Device Bengali OCR (Tesseract) | **Implemented; device run `PENDING`** | Dependency `cz.adaptech.tesseract4android:4.9.0` (JitPack), `assets/tessdata/ben.traineddata` (tessdata_fast) + `eng.traineddata`. Desktop benchmark with the same models/settings: CER 0.057–0.135, ASCII serial recall 0.96–1.00 (`docs/qa/BENGALI_OCR_TEST_REPORT.md`). |
| Custom Document Design Studio | **Implemented + Tested** | `designStudioTemplatesAndCandidateProfiles_crudAndSeparation`, `designStudioUi_opensEditorOnClick`. |
| Separate Candidate Information Profile | **Implemented + Tested** | `candidateProfileUi_showsEmptyStateAndOpensForm`; stored in `candidate_profiles`, strictly separate from `authorized_records`. |
| Standard Printer PDF Generator | **Implemented; pagination Tested; rendering device `PENDING`** | `planListPages` (A4/A5/A6/custom, portrait/landscape, multi-page) 2/2 on JVM. `PdfDocument` bytes cannot be produced on a JVM. |
| Bundled Bengali typeface | **Fixed 2026-12-31** | The previous `hind_siliguri.ttf` was a Latin-only subset (0 Bengali glyphs). Replaced with the genuine OFL font; licence bundled in `assets/licenses`. |
| Universal Print Hub (5 transports, 9 drivers) | **Implemented + Unit Tested** | `UniversalPrinterEngineTest` 9/9. Physical Bluetooth/USB/Wi-Fi printer output **Pending / Not Physically Tested**. |
| 5-Role RBAC + Firestore Rules | **Implemented + Tested** | 94/94 JVM; 11/11 emulator. New: rejected-request purge guard (LC-07), bounded offline session window (RBAC-09, 7 days, automatic re-verification on reconnect). |
| Re-invitation after REJECTED | **Implemented + Tested** | LC-07: `PendingRequestsScreen → প্রত্যাখ্যাত আবেদন`, SUPER_ADMIN only, confirmed dialog, immutable audit event; emulator test #11. |
| Encrypted backup & restore | **Envelope + restore Tested; Keystore device `PENDING`** | `BackupCipher` boundary allows the AES-256-GCM envelope, SHA-256 integrity and 9-step restore to run on real SQLite in Robolectric (3/3). |
| Responsive layout (bar ↔ rail, split-screen / fold / freeform) | **Tested on JVM; live device `PENDING`** | `MultiWindowResizeTest` 5/5 + `DemoSessionRecreationTest` 1/1: state and focus kept across the 840 dp switch, session kept on Activity recreation. Live divider drag / fold / hover not executed. |
| Android Lint | **0 errors; 116 documented warnings** | First recorded run found 1 error (`WrongConstant`), fixed. Report: `docs/qa/evidence/lint-results-debug.txt`. |
| Real Android Emulator / Physical Device UI & TalkBack | **Pending** | No emulator or `adb` in the sandbox. |
| Signed Release APK/AAB Build & Play Store Review | **Release build smoke only** | See `docs/qa/ANDROID_EMULATOR_TEST_REPORT.md` EMU-06; real signing and store review are owner actions. |

## Verification Summary (session 1)
- `./gradlew :app:testDebugUnitTest` -> **94/94 passed**, 17 classes, 0 failed, 0 errors, 0 skipped.
- `node --test firestore.test.js` (emulator) -> **11/11 passed**.
- Raw color check outside `ui/theme/`: `ZERO_RAW_COLORS`. Prohibited auth calls: `ZERO_MATCHES`. No `GEMINI_API_KEY` in client code.
- `./gradlew :app:assembleDebug` -> `BUILD SUCCESSFUL` (62.8 MB).
- `./gradlew :app:assembleRelease` (throwaway keystore) -> `BUILD SUCCESSFUL` on the final tree (54.3 MB, `apksigner verify` v2).
- `./gradlew :app:lintDebug` -> 0 errors, 116 warnings.
