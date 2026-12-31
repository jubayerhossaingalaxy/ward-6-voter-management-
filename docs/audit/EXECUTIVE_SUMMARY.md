# Executive Summary & Issue Backlog

## Summary
Completed an evidence-based UI/UX, design-token, accessibility, and engineering audit followed by direct Kotlin/Compose implementation upgrades, WCAG 2.2 luminance contrast unit tests, and Robolectric Room + Compose UI tests.

## Prioritized Issue Backlog & Resolution Status
| Issue ID | Severity | Screen / Component | Root Cause & Evidence | Fix Implemented | Status |
| --- | --- | --- | --- | --- | --- |
| UX-001 | HIGH | `StatusBadge`, `OfflineBanner` | Light-only semantic containers used in Dark Mode (`DesignSystem.kt`) | Added `WardSemanticColors` + `LocalWardSemanticColors` (`Tokens.kt`) wired in `WardVoterTheme` | Implemented & Contrast-Tested |
| UX-002 | HIGH | `AccountActionListScreen` (`AdminScreens.kt`) | Single-tap Suspend/Revoke without confirmation dialog | Added `AppConfirmationDialog` + `DestructiveButton` before state change | Implemented |
| UX-003 | HIGH | `PdfImportScreen`, `AppViewModel` | No cancel button, 25 MB check, or file inspection card during PDF processing | Added `ProcessingStatusCard` with `cancelPdfProcessing()`, `MAX_LOCAL_PDF_BYTES`, inspection metadata, and `CANCELLED` job state | Implemented & UI-Tested |
| UX-004 | HIGH | `ModalNavigationDrawer` (`AppRoot.kt`) | Non-scrollable drawer clips items in landscape / large font scale | Added `verticalScroll(rememberScrollState())` and `UserAvatar` | Implemented |
| UX-005 | MEDIUM | `DesignSystem.kt`, `AuthScreens.kt`, `DashboardScreen.kt`, `Theme.kt` | Hardcoded `Color(0x...)` literals outside `Color.kt` | Centralized all hex colors into `Color.kt` and `Tokens.kt` | Implemented |
| UX-006 | MEDIUM | `RecordsScreens.kt` | Redundant `maskedDisplay` ternary & missing search clear icon | Replaced with `SearchField` (clear button) and explicit masked vs compact last-4 display | Implemented & UI-Tested |
| UX-007 | MEDIUM | `strings.xml` | Only `app_name` stored in XML resources | Added centralized brand, status, nav, action, and PDF resource strings | Implemented |
| UX-008 | MEDIUM | `DesignSystem.kt`, `AppControls.kt` | Missing `heading()` / `LiveRegionMode.Polite` semantics on dynamic banners/headers | Added `SectionHeader` (`heading()`), live regions on banners/progress/errors | Implemented |
| TD-001 | MEDIUM | `AppViewModel.kt`, `AppRoot.kt` | Large files (934 / 879 lines) | Documented as future modularization target without risking broad refactor | Pending |
| TD-002 | INFO | DI Strategy | Manual `AppContainer` used instead of Hilt | Documented in `ADR 001` (avoids AGP 9.1.1 / Kotlin 2.4.21 KSP metadata risk) | Accepted |
| TD-003 | INFO | Scanned Bengali OCR | `ben.traineddata` not bundled in container | Documented in `KNOWN_LIMITATIONS.md`; local `PdfRenderer` + layout engine active | **Resolved 2026-12-31:** Tesseract 5.5.1 + `ben`/`eng` models bundled; real OCR drafts with mandatory review (`docs/qa/BENGALI_OCR_TEST_REPORT.md`). Device run still pending |
| TD-004 | INFO | Auth Method | Google Sign-In enforced by platform instead of Email/Password | Documented in `ADR 001` and `KNOWN_LIMITATIONS.md` | Accepted Constraint |

### Session 1 additions (2026-12-31, continuous execution)

| Issue ID | Severity | Screen / Component | Root Cause & Evidence | Fix Implemented | Status |
| --- | --- | --- | --- | --- | --- |
| TD-005 | **HIGH** | `res/font/hind_siliguri.ttf` | The "Design Token Coverage" claims above were false for typography: the bundled file was a 35 KB Latin-only subset (cmap: 213 code points, **0 Bengali**). Found while rendering OCR benchmark pages (Bengali came out as tofu boxes). | Replaced with the genuine OFL Hind Siliguri (92 Bengali code points); licence in `assets/licenses` | Implemented & contrast/UI re-tested (94/94). Device visual check pending |
| TD-006 | **HIGH** | `AppViewModel.kt` offline session | Cached profile had no time box and was never re-verified on reconnect | `OfflineProfilePolicy` (7 days, fail-closed) + reconnect re-verification | Implemented & tested (11 tests) |
| TD-007 | **MEDIUM** | `PendingRequestsScreen` | No client path to purge a `REJECTED` request (LC-07) | SUPER_ADMIN-only purge with confirmation and audit event | Implemented & tested (emulator #11 + 4 JVM) |
| TD-008 | **MEDIUM** | Build reproducibility | No `gradlew`, no `package.json`; `google-services.json` prerequisite undocumented | Wrapper + package.json added; prerequisite documented | Implemented (BUILD-01/02/03 in `EXECUTION_PROGRESS.md`) |
| TD-009 | **LOW** | `RecordSearchScreen` `LazyColumn` key | `key = { it.id }` crashed on records sharing the default id 0 (found by the 200% font-scale test) | Key = `"$id:$serialCode"` | Implemented & tested |
| TD-010 | **LOW** | `BluetoothBleTransport.kt` | Android Lint had never been run; first run: 1 error (`WrongConstant`: API-33 `writeCharacteristic` result compared with a magic `0`) + 116 warnings | Compare with `BluetoothStatusCodes.SUCCESS` (same value); 0 errors now; warnings documented in `KNOWN_LIMITATIONS.md` #9 | Implemented & lint-clean (error level) |
| TD-011 | **LOW** | Responsive shell (MW-03/04) | The `NavigationRail` branch had never executed in any test; multi-window was `PENDING` everywhere | 6 JVM tests: rail/bar switch keeps state and focus, freeform resize, short landscape, Activity recreation keeps the session | Implemented & tested (JVM); device drag `PENDING` |
