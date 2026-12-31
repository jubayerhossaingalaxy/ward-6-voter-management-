# Final Build & Release Readiness Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান (Ward 6 Voter Search)  
**App Creator:** মোঃ শাকিল  
**Package / Application ID:** `com.aistudio.wardvotersearch.sklqmr` (namespace `com.example`)  
**Date:** 2026-12-31 (continuous-execution session 1; original report 2026-12-30)  
**Task-level evidence (commands, files, results):** `docs/qa/EXECUTION_PROGRESS.md`

## Build & Deployment Verification
- **Android Build:** `compile_applet` (AI Studio) `PASS` on 2026-12-30 — AI Studio only, not re-runnable in this sandbox. Replaced for session 1 by the Gradle wrapper: `./gradlew :app:assembleDebug` → `BUILD SUCCESSFUL` (62.8 MB; 31.1 MB before the 4-ABI Tesseract library + trained data were added). `./gradlew :app:assembleRelease` with a throwaway keystore → `BUILD SUCCESSFUL` (54.3 MB, `apksigner verify` → APK Signature Scheme v2 verified; re-run on the final tree, fatal lint `lintVitalRelease` included and passing). The repository `signingConfigs` are untouched (`git diff 54c2c49 -- app/build.gradle.kts` contains only the Tesseract dependency line).
- **Unit & Robolectric Tests (`./gradlew :app:testDebugUnitTest`):** `PASS` (**94/94 passed** in 17 classes, 0 failed, 0 errors, 0 skipped; recounted from `app/build/test-results/testDebugUnitTest/*.xml`). The original report said 37/37; the suite had grown to 54 before this session and by 40 during it. Last run on the final source tree of the session.
- **Android Lint (`./gradlew :app:lintDebug`):** `PASS` at error level. Lint had never been run for this project; the first recorded run found 1 error (`WrongConstant`, `BluetoothBleTransport.kt`) + 116 warnings, now **0 errors, 116 warnings** (`docs/qa/evidence/lint-results-debug.txt`; the warnings are style, unused resources, upgrade hints or deliberate patterns and were left untouched).
- **Firestore Security Rules Emulator (`npm run test:rules`):** `PASS` (**11/11 passed**, 0 failed) through `firebase emulators:exec --only firestore` (`@firebase/rules-unit-testing` 6.0.0, emulator v1.23.0, JDK 25).
- **Firestore Security Rules Deployment (`deploy_firebase`):** `PASS` on 2026-12-30 (AI Studio). **Not re-deployed in session 1** (no Firebase credentials in the sandbox, EXT-03). `firestore.rules` is unchanged in the repository (`git diff 54c2c49 HEAD -- firestore.rules` is empty), so the deployed rules should still match — not verifiable from here.
- **Static Policy & Secret Checks (re-run on the final tree):** `PASS` — 0 prohibited auth/cloud calls (`signInAnonymously`, email/password auth, hard-coded Google client IDs, `GEMINI_API_KEY`, Firebase Storage / Realtime Database / Cloud Functions), 0 raw `Color(0x` literals outside `ui/theme/`, 0 tracked keystores / service-account files / `.env`, `app/google-services.json` not tracked.
- **Debug Logs Ignored:** `.gitignore` includes `*-debug.log`.

## Release Acceptance Gates

### Passed Automated Gates
- [x] Five-role RBAC permission matrix verified (23 permissions × 5 roles × 6 statuses)
- [x] Default-deny `RbacEvaluator`, `SessionGuard`, `GuardedRoute`, and `AppViewModel` mutation guards hardened
- [x] Bootstrap owner protection & no-self-action enforced client-side and server-side
- [x] Hardened `firestore.rules` verified on the live Firestore Emulator (11/11 in session 1; 10/10 in the original audit)
- [x] Re-invitation after `REJECTED` (LC-07): SUPER_ADMIN-only purge with confirmation + immutable audit event — emulator test 11 and 4 JVM tests
- [x] Offline cached sessions bounded to 7 days (fail-closed) and re-verified on reconnect — 8 policy tests + 3 UI tests
- [x] Guest Demo Mode completely isolated from production Room DB and Firebase
- [x] Room CRUD, unique index, FK `RESTRICT`, and `MIGRATION_1_2` SQL sanity verified
- [x] PDF layout engine & 10 synthetic fixtures (A–J) pass with 0 column merges
- [x] Encrypted backup envelope and 9-step restore logic (tamper of payload / checksum / header / GCM tag rejected) — 3 tests
- [x] On-device OCR pipeline at JVM level (record assembly from hOCR 8 tests; trained-data installation and fallback 3 tests); accuracy measured on a desktop Tesseract benchmark with the shipped models (`BENGALI_OCR_TEST_REPORT.md`)
- [x] Genuine Bengali font (Hind Siliguri, OFL, 92 Bengali code points; the previous file was a Latin-only subset)
- [x] Dense screens at 200 % font scale on 320 dp (3 tests)
- [x] Responsive shell: `NavigationBar` ↔ `NavigationRail` switch keeps tab, query, results and focus; Activity recreation retains the session (6 tests) — JVM level
- [x] Android Lint: 0 errors (first recorded run: 1 error fixed, 116 warnings documented)
- [x] Manual lazy `AppContainer` DI singleton check passed
- [x] Light & Dark theme contrast tokens and compact Admin UI Robolectric tests passed
- [x] Release build + R8 smoke (build level): with `isMinifyEnabled = true` for one build, 0 "Missing class" warnings and JNI entry points kept un-renamed

### Pending / Blocked Items (must be completed on a device or by the owner)
- [ ] `PENDING` — **On-device OCR pass:** no longer `BLOCKED` — `tesseract4android` 4.9.0 (Tesseract 5.5.1) and `assets/tessdata/{ben,eng}.traineddata` are bundled and the pipeline is JVM-tested, but the native pass has only been exercised through desktop Tesseract. Needs an emulator/device (EXT-02).
- [ ] `PENDING` — **Android Emulator / Physical Device Runtime QA:** live APK install, Google Sign-In across 5 real test accounts, release APK runtime smoke, Android Keystore backup/restore (EXT-02).
- [ ] `PENDING` — **Physical TalkBack & 200 % Font Scale Check:** on-device traversal, Bengali TTS announcements and pixel-level clipping (the JVM halves pass).
- [ ] `PENDING` — **Physical Multi-Window / Foldable Resize:** live divider drag, fold/unfold and ChromeOS hover on tablet/foldable hardware (MW-03, MW-04). The JVM halves pass: resize 5/5 and Activity recreation 1/1; the production shell's runtime behaviour across a resize is not executed.
- [ ] `PENDING` — **Physical Printer Output:** real A4 Bengali conjunct shaping & print margins (list pagination is JVM-verified, PDF bytes are not).
- [ ] `DEFERRED` — **Architectural Tech Debt:** incremental split of `AppViewModel.kt` / `AppRoot.kt` into domain ViewModels (AVM-03). Deliberately not done in session 1: it rewrites working features and cannot be runtime-verified without a device; do it on a dedicated branch with device QA.
- [ ] `OWNER` — push the session's local commits (EXT-01), supply the real `app/google-services.json` (EXT-05), deploy rules + production smoke test (EXT-03), sign the release with the real upload key (EXT-04), confirm the 7-day offline window.

## Exact QA Report Index (`docs/qa/`)
1. `EXECUTION_PROGRESS.md` (continuous-execution log; start here)
2. `FINAL_BUILD_REPORT.md`
3. `FINAL_RBAC_AUDIT.md`
4. `ROLE_PERMISSION_MATRIX.md`
5. `FIRESTORE_SECURITY_REPORT.md`
6. `ACCOUNT_LIFECYCLE_TESTS.md`
7. `ANDROID_EMULATOR_TEST_REPORT.md`
8. `ACCESSIBILITY_REPORT.md`
9. `MULTI_WINDOW_TEST_REPORT.md`
10. `PRINTING_TEST_REPORT.md`
11. `BENGALI_OCR_TEST_REPORT.md` (+ `evidence/ocr_benchmark_results.json`)
12. `DEPENDENCY_INJECTION_REVIEW.md`
13. `APPVIEWMODEL_REFACTOR_REPORT.md`
14. `FULL_FEATURE_REGRESSION.md`
15. `SECURITY_FINDINGS.md`
