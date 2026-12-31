# Full Feature Regression Summary

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Execution Date:** 2026-12-31 (continuous execution session 1; supersedes the 2026-12-30 run)  
**Build Tool Result:** `./gradlew :app:testDebugUnitTest :app:assembleDebug` -> `BUILD SUCCESSFUL` (debug APK 62.8 MB after adding Tesseract; 31.1 MB before)

## Automated Test Suite Results (Exact Counts)

### 1. JVM & Robolectric Suite (`./gradlew :app:testDebugUnitTest`)
| Test Class | Tests | Passed | Failed | Errors | Skipped | Added in session 1 |
| --- | :---: | :---: | :---: | :---: | :---: | :--- |
| `com.example.BackupEnvelopeAndRestoreTest` | 3 | 3 | 0 | 0 | 0 | +3 (BAK-01) |
| `com.example.ComposeUiAndRoomTest` | 5 | 5 | 0 | 0 | 0 | |
| `com.example.DesignTokensAndContrastTest` | 3 | 3 | 0 | 0 | 0 | |
| `com.example.DemoSessionRecreationTest` | 1 | 1 | 0 | 0 | 0 | +1 (MW-03) |
| `com.example.DocumentLayoutPlanTest` | 2 | 2 | 0 | 0 | 0 | +2 (DOC-01) |
| `com.example.ExampleRobolectricTest` | 1 | 1 | 0 | 0 | 0 | |
| `com.example.ExampleUnitTest` | 1 | 1 | 0 | 0 | 0 | |
| `com.example.GuestDemoModeTest` | 9 | 9 | 0 | 0 | 0 | |
| `com.example.LargeFontScaleRenderTest` | 3 | 3 | 0 | 0 | 0 | +3 (A11Y-05) |
| `com.example.MasterRbacAndSecurityTest` | 16 | 16 | 0 | 0 | 0 | +7 (LC-07, RBAC-09) |
| `com.example.MultiWindowResizeTest` | 5 | 5 | 0 | 0 | 0 | +5 (MW-03/04) |
| `com.example.OcrEngineFallbackTest` | 3 | 3 | 0 | 0 | 0 | +3 (OCR-04) |
| `com.example.OcrPageAssemblerTest` | 8 | 8 | 0 | 0 | 0 | +8 (OCR-04) |
| `com.example.OfflineProfilePolicyTest` | 8 | 8 | 0 | 0 | 0 | +8 (RBAC-09) |
| `com.example.ProductionDataImplementationTest` | 8 | 8 | 0 | 0 | 0 | |
| `com.example.RbacAndPdfEngineTest` | 9 | 9 | 0 | 0 | 0 | |
| `com.example.UniversalPrinterEngineTest` | 9 | 9 | 0 | 0 | 0 | |
| **TOTAL (17 classes)** | **94** | **94** | **0** | **0** | **0** | **+40** |

(History: 37 at the original report, 54 at the start of this session, 94 now. The last run is on the final source tree of the session; all 17 result files were rewritten by it.)

### 1b. Android Lint (`./gradlew :app:lintDebug`)
- First recorded run for this project: **1 error, 116 warnings**. The error (`WrongConstant`, `BluetoothBleTransport.kt`: API-33 `writeCharacteristic` result compared with a magic `0`) is fixed → **0 errors, 116 warnings**, exit 0. Full report: `docs/qa/evidence/lint-results-debug.txt`.
- The 116 warnings were read by category and left untouched: `UseKtx` 41, `UnusedResources` 31, `GradleDependency` 24 / `AndroidGradlePluginVersion` 2 / `NewerVersionAvailable` 1 (upgrades need their own verification), `ModifierParameter` 7, `IconLauncherShape` 5 / `IconLocation` 1, `CredentialManagerMisuse` 2 (both sign-in flows handle the exceptions, but a device without a Google account gets a generic error string), `ApplySharedPref` 1, `DiscouragedApi` 1 (deliberate resource reflection in `AppCheckConfig`).

### 2. Live Firestore Security Rules Suite (`npm run test:rules` / `node --test firestore.test.js` with the emulator on `127.0.0.1:8085`)
- **TOTAL:** `tests 11 | pass 11 | fail 0 | skipped 0` (emulator `cloud-firestore-emulator-v1.23.0`, Node 24.24.0, JDK 25). Test 11 (LC-07 re-invitation lifecycle) added in session 1.

### 3. Static Security & Policy Checks (re-run on the final tree, 2026-12-31)
- Prohibited auth (`signInAnonymously`, `signInWithEmailAndPassword`, hard-coded `.apps.googleusercontent.com`): `ZERO_MATCHES` (`PASS`)
- Raw hardcoded colors (`Color(0x`) outside `ui/theme/`: `ZERO_MATCHES` (`PASS`)
- Raw email PII in `Log.*` (`FirestoreErrorHandler.kt`): masked via `maskEmailForLog` (`PASS`, unchanged)
- No `GEMINI_API_KEY` in client code (`PASS`)
- AES-256-GCM Backup: now **executed** on real Room SQLite with a software key through the new `BackupCipher` boundary (`BackupEnvelopeAndRestoreTest`, 3/3) — envelope is ciphertext only, SHA-256 verified before decryption, tamper rejected, 9-step restore preserves all v3 fields and creates the safety backup first. Hardware Keystore test still `PENDING` on device.

## Feature Matrix Status
| Feature | Automated Verification | Hardware / Live Device Verification |
| --- | :---: | :---: |
| 5-Role RBAC & Guards | `PASS` (94/94) | `PENDING` |
| Firestore Security Rules (deployed 2026-12-30, unchanged) | `PASS` (11/11 Emulator) | `PENDING` (production smoke test; no credentials in sandbox) |
| Guest Demo Mode (isolated) | `PASS` (9/9) | `PENDING` |
| Room DB CRUD, FK RESTRICT, Unique Index, Migrations 1→2→3 | `PASS` | `PENDING` |
| PDF Layout Engine & 10 Synthetic Fixtures (A–J) | `PASS` | N/A |
| **On-device Bengali OCR (Tesseract 5.5.1)** | `PASS` for the JVM-testable pipeline (11 tests) + desktop benchmark (CER 0.057–0.135 by variant) | **`NOT TESTED`** on a device (native library cannot load on a JVM) |
| A4 PDF Generation & Printing | `PASS` (pagination plan 2/2; PDF bytes not verifiable on JVM) | `PENDING` (physical printer) |
| AES-256-GCM Local Backup & Restore | `PASS` (3/3, software key) | `PENDING` (Android Keystore on device) |
| Accessibility & Dark/Light Contrast | `PASS` (3/3 + 200% font scale 3/3) | `PENDING` (physical TalkBack, pixel clipping) |
| Multi-Window / Responsive Layout | `PASS` (resize 5/5 + Activity recreation 1/1, code audit, compact viewport) | `PENDING` (live divider drag, fold/unfold, ChromeOS hover on a device) |
| Offline session window (RBAC-09) | `PASS` (policy 8/8, UI 3/3) | `PENDING` (ViewModel runtime path needs a real Firebase user) |

## Honest environment caveats for this run
- `compile_applet` is not available outside AI Studio; `./gradlew` (added to the repo) was used.
- `app/google-services.json` is required to compile; a sandbox placeholder was used (never committed).
- Maven Central was reached through Google's mirror because of HTTP 429 from the sandbox IP.
- Transient `No space left on device` and an OOM-killed Gradle daemon (unrelated process holding 5–6 GB) each caused one failing run; both were reproduced and resolved before recording these numbers.
