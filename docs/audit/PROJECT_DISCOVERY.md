# Project Discovery & Baseline Audit

- **Project:** `৬ নং ওয়ার্ড ভোটার অনুসন্ধান` (Ward 6 Voter Search)
- **Creator:** `মোঃ শাকিল`
- **Package / Application ID:** `com.aistudio.wardvotersearch.sklqmr` (`namespace = "com.example"`)
- **Inspection Method:** Static source-code inspection & Gradle JVM/Robolectric testing (no live Android Emulator / ADB attached in this build container).

## Verified Source Inventory (Baseline before Redesign Pass)
- 43 Kotlin source files (`8,896` total lines) under `app/src/main/java/com/example/`.
- Architecture: MVVM + Clean-layered packages (`core/`, `domain/`, `data/`, `ui/`), manual `AppContainer` DI (`WardVoterApp.kt`).
- Local persistence: Room SQLite `ward6_local_records.db` (10 entities, 8 DAOs, `MIGRATION_1_2`, synthetic 12-record seed).
- Cloud metadata only: Cloud Firestore named DB `ai-studio-android-f68351c2-7f45-4f7e-9980-60c2535a17fe` with deployed zero-trust `firestore.rules`.
- Auth: Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption` interactive + `GetGoogleIdOption` silent).
- PDF Engine: `Android PdfRenderer` + `PdfImagePreprocessor` + `PdfLayoutEngine` (1/2/3-column separation, A–J fixture suite) + `DocumentGenerator` (A4 PDF with `Hind Siliguri`).
- Security: Android Keystore `AES/GCM/NoPadding` encrypted backups (`*.w6bak`) with SHA-256 envelope integrity.
- AI Logic: Firebase AI Logic (`Firebase.ai`) + App Check (`gemini-4-carbon`, `gemini-helium`, `gemini-3.5-flash-lite`, `gemini-nano-banana-3`).

## Baseline Key Findings
1. Raw hex color literals appeared outside `ui/theme/` in `DesignSystem.kt` (4), `AuthScreens.kt` (2), `DashboardScreen.kt` (1), and `Theme.kt` (7).
2. `StatusBadge` and `OfflineBanner` used light-only semantic containers even when Dark Mode was active.
3. Only `app_name` lived in `strings.xml`; common Bengali labels/statuses were hardcoded in Composables.
4. `ModalDrawerSheet` lacked vertical scrolling for landscape, compact phones, and large font scales.
5. `PdfImportScreen` lacked an active Cancel control, file-size limit guard, and detailed inspection card.
6. Destructive Admin actions (`Suspend` / `Revoke`) executed without an explicit confirmation dialog.
7. `RecordSearchScreen` had a redundant `maskedDisplay` conditional branch and lacked an accessible Clear button inside the search field.
8. Oversized files noted as technical debt: `AppViewModel.kt` (934 lines) and `AppRoot.kt` (879 lines).

## Visually Unverified Items
- Live emulator rendering, TalkBack voice traversal, multi-window/foldable drag resizing, and real hardware printer output could not be executed in this container because no emulator/ADB is available.
