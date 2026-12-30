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
| TD-003 | INFO | Scanned Bengali OCR | `ben.traineddata` not bundled in container | Documented in `KNOWN_LIMITATIONS.md`; local `PdfRenderer` + layout engine active | Pending Binary |
| TD-004 | INFO | Auth Method | Google Sign-In enforced by platform instead of Email/Password | Documented in `ADR 001` and `KNOWN_LIMITATIONS.md` | Accepted Constraint |
