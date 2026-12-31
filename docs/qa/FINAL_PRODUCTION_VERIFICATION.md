# Final Production Engineering & Verification Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান (`com.aistudio.wardvotersearch.sklqmr`, namespace `com.example`)  
**Creator:** মোঃ শাকিল  
**Firestore DB ID:** `ai-studio-android-f68351c2-7f45-4f7e-9980-60c2535a17fe`  
**Owner Bootstrap Email:** `jubayerhossaingalaxy@gmail.com`  
**Room Schema Version:** `v3` (`MIGRATION_1_2`, `MIGRATION_2_3`)  
**Verification Date:** 2026-12-31 (Session 4 — complete lint cleanup, live Firestore emulator run, expanded test suites, real R8 verification)

> Status vocabulary: **PASS** (directly executed & verified), **FAIL**, **BLOCKED** (missing hardware/keystore/emulator), **UNVERIFIED** (implemented, not runtime-verified on device), **NOT RUN**, **N/A**.

---

## A. Project Overview
- Native Android Kotlin + Jetpack Compose + Material 3 following Clean Architecture + MVVM.
- Local-first boundary: all voter/administrative records, areas, PDF imports, templates, candidate profiles, logs, and encrypted backups reside exclusively in local Room SQLite (`ward6_local_records.db`).
- Minimal Cloud Firestore metadata only: `users/{uid}`, `invitations/{codeHash}`, `registrationRequests/{uid}`, and immutable `auditLogs/{eventId}`.
- Zero forbidden services (no Firebase Storage, RTDB, Cloud Functions, Data Connect, political persuasion, or vote-choice tracking).

## B. Applied Fixes Summary (Session 3 & Session 4)

| File | Change | Impact |
| --- | --- | --- |
| `app/src/main/java/com/example/ui/auth/AuthHelper.kt` | Explicit `NoCredentialException` handling in silent & interactive flows | Cleared 2 `CredentialManagerMisuse` warnings; clear Bengali error copy when no Google account exists |
| `app/src/main/java/com/example/ui/studio/DesignStudioScreen.kt` | `BackHandler(enabled = isEditorOpen)` + async image copy on `Dispatchers.IO` | System Back closes editor instead of popping route; no UI thread stalls |
| `app/src/main/java/com/example/ui/studio/CandidateProfileScreen.kt` | `BackHandler(enabled = showForm)` + `produceState` async `inJustDecodeBounds` downsampling (512 px cap) + async image copy | Prevents ANR/OOM on high-res photos; proper Back behavior |
| `app/src/main/java/com/example/data/pdf/PdfProcessor.kt` | Replaced `ocrDraft!!` with `activeOcrDraft`; KTX `createBitmap` / `scale` | Eliminated unsafe non-null assertions & `UseKtx` warnings |
| `app/src/main/java/com/example/core/security/BackupManager.kt` | `MessageDigest.isEqual` for SHA-256 envelope comparison | Constant-time checksum verification |
| `app/src/main/java/com/example/core/security/AppCheckConfig.kt` | Direct `R.string.recaptcha_site_key` reference; KTX `prefs.edit(commit = true)` | Cleared `DiscouragedApi`, `UnusedResources`, and `UseKtx` (scoped `ApplySharedPref` for race-free debug secret init) |
| `app/src/main/java/com/example/data/pdf/DocumentGenerator.kt` | KTX `String.toColorInt()` and `Canvas.withTranslation()` | Cleared 29 `UseKtx` warnings |
| `app/src/main/java/com/example/data/pdf/PdfImagePreprocessor.kt` | KTX `createBitmap` and `Bitmap.scale` | Cleared 2 `UseKtx` warnings |
| `app/src/main/java/com/example/printer/renderer/UniversalPrintRenderer.kt` | KTX `createBitmap`, `scale`, `withClip`, `withTranslation` + temporary bitmap recycling | Cleared 6 `UseKtx` warnings & lowered memory retention |
| `app/src/main/res/values/colors.xml` | Removed 7 unused template colors | Cleared 7 `UnusedResources` warnings |
| `app/src/main/res/values/strings.xml` | Removed 23 unreferenced strings | Cleared 23 `UnusedResources` warnings |
| `app/src/main/java/com/example/ui/components/AppIcons.kt` | `Icons.AutoMirrored.Rounded.Logout` | Cleared deprecation warning |
| `app/src/main/java/com/example/ui/settings/SettingsScreens.kt` | `Icons.AutoMirrored.Rounded.Logout` | Cleared deprecation warning |
| `app/src/main/java/com/example/ui/ai/AiAssistantScreen.kt` | `PrimaryTabRow` (replacing `TabRow`) | Cleared deprecation warning |
| `app/src/main/java/com/example/ui/printer/UniversalPrintHubScreen.kt` | `Icons.AutoMirrored.Rounded.BluetoothSearching` | Cleared deprecation warning |
| `app/src/main/java/com/example/ui/records/RecordsScreens.kt` | Removed unnecessary `?.` on smart-cast `editingRecord` | Cleared Kotlin compiler warning |
| `app/src/main/java/com/example/printer/transport/BluetoothBleTransport.kt` | Passed `BluetoothDevice.TRANSPORT_LE` to `connectGatt` | Explicit BLE transport selection (API 37 still flags Java `connectGatt` overload) |
| `app/proguard-rules.pro` | Added keep rules for Firestore DTOs, enums, Room entities, Credential Manager, reCAPTCHA, `SourceFile,LineNumberTable` | Passed real `:app:minifyReleaseWithR8` verification |

## C. Automated Test & Verification Results (Session 4)

| Verification Gate | Status | Result & Exact Evidence |
| --- | --- | --- |
| Debug Build (`compile_applet`) | **PASS** | `Build succeeded - the applet is compiled` |
| Unit & Robolectric Tests (`:app:testDebugUnitTest`) | **PASS** | **109/109 passed** across **21 classes** (0 failed, 0 errors, 0 skipped) |
| Firestore Security Rules (`firestore.test.js` vs live Emulator) | **PASS** | **11/11 passed** (`0 fail, 0 skipped`) on JDK 21 + `firebase-tools@15.38.1` (`docs/qa/evidence/firestore-rules-test-output.txt`) |
| Release Kotlin Compilation (`:app:compileReleaseKotlin`) | **PASS** | Clean build |
| Real R8 Minification (`:app:minifyReleaseWithR8` via temporary init script) | **PASS** | `BUILD SUCCESSFUL` with updated `app/proguard-rules.pro` (`signingConfigs` untouched) |
| Android Lint (`:app:lintDebug`) | **PASS** | **0 errors, 47 warnings** (down from 123 → 121 → 47; `docs/qa/evidence/lint-results-debug.txt`) |

### Unit & Robolectric Breakdown (109/109)
- **New in Session 4 (+15 tests):**
  - `AccessibilityAndNavigationTest`: 3/3 (48 dp touch targets on Login/Studio/Candidate Profile + `BackHandler` verification)
  - `AuthAndRoleMatrixTest`: 5/5 (5-role × all statuses × online admin matrix + `firestore.rules` alignment + `OfflineProfilePolicy`)
  - `BackupSecurityAndEdgeCasesTest`: 5/5 (wrong/invalidated key, tampered ciphertext, constant-time checksum, corrupt/unsupported envelopes, empty DB round-trip)
  - `PdfAndPrintRendererTest`: 2/2 (empty/custom/1000-record layout speed + MSB raster packing + ESC/POS, TSPL, ZPL, CPCL framing)
- **Existing retained intact (94/94):** `BackupEnvelopeAndRestoreTest` (3), `ComposeUiAndRoomTest` (5), `DemoSessionRecreationTest` (1), `DesignTokensAndContrastTest` (3), `DocumentLayoutPlanTest` (2), `ExampleRobolectricTest` (1), `ExampleUnitTest` (1), `GuestDemoModeTest` (9), `LargeFontScaleRenderTest` (3), `MasterRbacAndSecurityTest` (16), `MultiWindowResizeTest` (5), `OcrEngineFallbackTest` (3), `OcrPageAssemblerTest` (8), `OfflineProfilePolicyTest` (8), `ProductionDataImplementationTest` (8), `RbacAndPdfEngineTest` (9), `UniversalPrinterEngineTest` (9).

### Exact Breakdown of Remaining 47 Lint Warnings (0 Errors)
- **Pinned toolchain/dependency versions (34):** `GradleDependency` (23), `NewerVersionAvailable` (9), `AndroidGradlePluginVersion` (2) — intentionally held as a tested compatible group (e.g., Robolectric 4.16.1 pinned for SDK 36, Firebase BoM 35.1.0, AGP 9.1.1, Kotlin 2.4.21).
- **Shared Compose API shape (7):** `ModifierParameter` in `AppControls.kt` (2) and `DesignSystem.kt` (5) — kept unchanged to avoid breaking positional callers across screens.
- **Icon / legacy asset hints (6):** `IconLauncherShape` (5 legacy square PNGs; API 26+ uses adaptive icon), `IconLocation` (1 densityless JPG `ic_ward_emblem_1798665709997.jpg`).
- **Security / KTX / API / Unused Resource / CredentialManager warnings:** **0**.

## D. Feature & Acceptance Status Matrix

| Acceptance Criteria | Status | Notes |
| --- | --- | --- |
| Debug Build | **PASS** | `compile_applet` |
| Release Compilation | **PASS** | `:app:compileReleaseKotlin` |
| Existing Tests (94) + New Tests (15) | **PASS** | 109/109 passed |
| Firestore Rules Suite | **PASS** | 11/11 passed live on Firestore Emulator |
| Critical Security & RBAC Tests | **PASS** | `MasterRbacAndSecurityTest`, `AuthAndRoleMatrixTest`, `firestore.test.js` |
| Android Lint Errors | **PASS (0)** | `0 errors` |
| Actionable Lint Warnings | **PASS (0)** | Only pinned version hints, shared `ModifierParameter` API shape, and legacy icon asset hints remain |
| App Check Configuration | **PASS (wired)** / **UNVERIFIED (device)** | `R.string.recaptcha_site_key` is already present in `firebase_applet_config.xml` and referenced directly in `AppCheckConfig.kt` |
| R8 Release Verification | **PASS (build)** / **UNVERIFIED (runtime)** | `:app:minifyReleaseWithR8` succeeded; minified APK smoke test still needs real device |
| Local Backup / Restore | **PASS (JVM)** / **UNVERIFIED (Keystore device)** | Note: backup v1 covers `area_configurations` and `authorized_records` |
| Bengali OCR (Tesseract 5.5.1) | **UNVERIFIED (device)** | Assets bundled; live native OCR on real scanned PDFs requires Android device/emulator |
| `PdfDocument` On-Device Render | **UNVERIFIED (device)** | Pagination & print protocol encoding pass on JVM; real PDF rendering needs device |
| Accessibility Automated Checks | **PASS (JVM)** / **BLOCKED (TalkBack)** | 48 dp touch targets, contrast tokens, large font scale pass; live TalkBack requires device |
| Physical Printer Verification | **BLOCKED** | Requires real BT/USB/Wi-Fi printer hardware |
| Signed AAB & Play Store Upload | **BLOCKED** | Requires owner upload keystore (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) & Play Console access |

## E. Notes & Repository Follow-Ups for Owner
1. **CI workflow note (`.github/workflows/ci.yml`):** Line 171 runs `npm ci`, which requires a committed `package-lock.json` (currently absent). Also note `firebase-tools@15.38.1` runs Firestore emulator tests cleanly on JDK 21 (whereas `package.json` specifies `^16.0.1` which needs JDK 25+).
2. **Release signing:** Enable `isMinifyEnabled = true` in `app/build.gradle.kts` when ready to generate the signed release AAB with your upload keystore, then smoke-test the minified APK on a real Android device (especially Google Sign-In, Firestore DTO loading, App Check, and Tesseract OCR).
3. **Backup scope decision:** Confirm whether Room v3 tables `document_templates` and `candidate_profiles` should be included in a future backup format v2.
4. **Device/Hardware QA needed before Play release:** Real Android device/emulator testing (5-role Google Sign-In, real Bengali scanned PDF OCR, `PdfDocument` rendering, Keystore backup/restore, TalkBack, 200% font scale, split-screen resize) + physical Bluetooth/USB/Wi-Fi printer output.

## F. Evidence Paths
- `docs/qa/evidence/firestore-rules-test-output.txt` (11/11 live Firestore Emulator output)
- `docs/qa/evidence/lint-results-debug.txt` (0 errors, 47 warnings)
- `app/build/test-results/testDebugUnitTest/TEST-*.xml` (109/109 passed across 21 suites)
- `docs/qa/EXECUTION_PROGRESS.md`
- `app/proguard-rules.pro`

---

## Session 5 Addendum — Feature / Screen / Data Inventory & Real-Data Demo Verification (2026-12-31)

| Area | Status | Notes / File Path |
|---|---|---|
| Dark-Mode Black Text Visibility Fix | IMPLEMENTED & VERIFIED (JVM) | `ui/theme/Theme.kt`, `ui/auth/AuthScreens.kt`, `ui/components/DesignSystem.kt`, `ThemeVisibilityAndContrastTest.kt` |
| Light/Dark System Bar Icon Sync | IMPLEMENTED (Device Check BLOCKED) | `ui/theme/Theme.kt` (`WindowCompat.getInsetsController`) |
| Single Clean Launch Flow (No Duplicate Onboarding) | IMPLEMENTED & VERIFIED (JVM) | `ui/AppRoot.kt` (`SignedOut` -> `LoginScreen` directly) |
| Zero-Fake-Data Real Room DB Demo Mode | IMPLEMENTED & VERIFIED (JVM) | `data/demo/DemoDataSource.kt`, `data/demo/DemoRepository.kt`, `ui/demo/DemoViewModel.kt`, `MainActivity.kt` |
| Demo PII Privacy Masking & RBAC Isolation | IMPLEMENTED & VERIFIED (JVM) | `DemoRecordSummary`, `SessionGuard`, `GuestDemoModeTest.kt` |
| Full 12-Module Demo UI Coverage | IMPLEMENTED & VERIFIED (JVM) | `ui/demo/DemoWorkspace.kt`, `DemoTabScreens.kt`, `DemoExtendedScreens.kt` |
| Theme-Aware Accent Tints (Dashboard/Admin/Settings) | IMPLEMENTED & VERIFIED (JVM) | `DashboardScreen.kt`, `AdminScreens.kt`, `SettingsScreens.kt` |
| Build & Tests | PASS | `compile_applet` PASS, `:app:compileReleaseKotlin` PASS, `109/109` tests (22 classes) PASS, `:app:lintDebug` `0 errors, 47 warnings` |
| Visual Device Screenshots / Real Printer / Release Keystore | BLOCKED | Cloud container has no emulator, `adb`, physical printer, or upload keystore |


---

## Session 6 — Android Printer System Deep Audit, Gap Fixes & Hardening (2026-12-31)

- **Audit Scope:** All 27 printer Kotlin source files, `AndroidManifest.xml`, `res/xml/file_paths.xml`, `DocumentGenerator.kt`, and 5 printer test suites (`docs/qa/PRINTER_DEEP_AUDIT.md`).
- **Gaps Identified & Fixed:** 32 gaps catalogued (`PRN-01`–`PRN-32`), including 7 CRITICAL fixes:
  1. `res/xml/file_paths.xml` missing `universal_print_pdf/` (prevented `FileProvider` crash on manufacturer share).
  2. `NetworkPrinterTransport.kt` SSRF/IPv4/port/CRLF validation + real NSD resolution (`registerServiceInfoCallback` / `resolveService`) + 16 MB cap + IPP raw-write block.
  3. `UsbPrinterTransport.kt` `FLAG_MUTABLE` `PendingIntent` on Android 12+, `BroadcastReceiver` registration/detach cleanup, `FEATURE_USB_HOST`, `break@outer`, and `sent == 0` infinite-loop guard.
  4. `BluetoothBleTransport.kt` MTU negotiation + clamped packet size + real `onCharacteristicWrite()` ACK sync.
  5. `BluetoothClassicTransport.kt` Mutex/`@Volatile`, socket close on timeout, accurate error classification.
  6. `UniversalPrintHubViewModel.kt` RBAC enforced on ALL mutating printer methods + manual RFC1918 LAN dialog + Rename/Set-Default profile UI + copies selector + queue cleanup.
  7. `PrintJobCoordinator.kt` Mutex sequential execution, duplicate active doc guard, `RETRY_PENDING` + safe transient retry (never auto-retries `PARTIAL_PRINT`), bounded queue (100 items), cancellation checks.
- **Additional Fixes:** `AndroidManifest.xml` `<queries>` block for manufacturer print apps, API 33 `PackageInfoFlags`, `UniversalPrintRenderer` Bengali ZWJ/ZWNJ-safe control sanitizer + line-boundary PDF pagination + bitmap recycling + `inSampleSize` downsampling + `PrinterProtocolValidator`, `ManufacturerShareDriver` package allowlist, `PrinterProfileRepository` MAC/IP redaction + `renameProfile()`.
- **Verified Results:**
  - `compile_applet`: **PASS**
  - `./gradlew :app:compileReleaseKotlin --console=plain`: **PASS**
  - `./gradlew :app:testDebugUnitTest --console=plain`: **`CLASSES=25 TESTS=129 FAIL=0 ERR=0 SKIP=0`** (31 printer tests = 11 existing + 20 new)
  - `./gradlew :app:lintDebug --console=plain`: **`0 errors, 47 warnings`** (`docs/qa/evidence/lint-results-debug.txt`)
  - Evidence saved under `docs/qa/evidence/printer/` (unit, integration, protocol, security, compatibility matrix, hardware results, Bengali rendering results).
- **Physical Hardware Status:** **BLOCKED** (no physical BT/BLE/USB/Wi-Fi/ESC-POS/TSPL/ZPL/CPCL printers, emulator, or ADB in container).


---

## Addendum — Virtual Printer System (2026-12-31)
- **Debug Compilation (`compile_applet`)**: PASS
- **Release Kotlin Compilation (`:app:compileReleaseKotlin`)**: PASS (zero debug virtual printer symbols in `src/main` or `src/release`)
- **Automated Test Suite (`:app:testDebugUnitTest`)**: **`CLASSES=29 TESTS=152 FAIL=0 ERR=0 SKIP=0`** (includes 23 new Virtual Printer System tests)
- **Virtual Scenarios A–J**: Scenarios A–H & J PASS (real `127.0.0.1` loopback TCP + Robolectric `NATIVE` HarfBuzz Bengali previews); Scenario I PDF pass-through PASS (on-device `PdfDocument` / OS Print Spooler remains BLOCKED).
- **Physical Hardware Status**: **UNVERIFIED / BLOCKED** (no physical printers or Android emulator available).
- **Report**: `docs/qa/PRINTER_VIRTUAL_TEST_REPORT.md`
