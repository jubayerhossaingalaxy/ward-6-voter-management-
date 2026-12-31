# Android Emulator Test Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Container Constraint:** No Android Emulator, `adb`, or physical device is available in the build sandbox (no `/dev/kvm`, 2 vCPU). No live emulator UI/runtime screenshots or instrumented (`androidTest/`) tests were executed.  
**Last executed:** 2026-12-31 (continuous execution session 1)

## Status Breakdown

| Test ID | Feature | Test Description | Expected Result | Actual Result | Environment | Evidence | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| EMU-01 | Live Emulator Boot & APK Install | Install debug APK on Android Emulator API 24–37 | Clean launch to Login screen | Not executed (no emulator/`adb`, no KVM) | Cloud build sandbox | None | `PENDING` (external blocker EXT-02) |
| EMU-02 | Live Google Sign-In (`CredentialManager`) | Complete OAuth sign-in dialog on emulator | Verified Firebase Auth user session | Not executed | Cloud build sandbox | None | `PENDING` (EXT-02) |
| EMU-03 | Automated Robolectric Compose UI Suite | Headless JVM Compose UI verification (SDK 36) | All UI tests pass without crash | **94 / 94 passed** across 17 classes (was 37/37 at the time of the original report; the suite had grown to 54 before this session and by 40 tests during it) | JVM + Robolectric SDK 36 | `./gradlew :app:testDebugUnitTest` → `app/build/test-results/testDebugUnitTest/*.xml` | `PASS` |
| EMU-04 | Guest Demo Mode UI Flow | Login -> Explore Demo -> Banner -> Role switch -> Search -> Exit | Works offline with isolated `DemoRepository` | 9/9 passed | JVM + Robolectric SDK 36 | `GuestDemoModeTest.kt` | `PASS` |
| EMU-05 | Admin Security UI Flows | Protected owner badge, hidden self-approval buttons, role lock, permission matrix, rejected-request purge controls | Unauthorized actions hidden/blocked | 16/16 `MasterRbacAndSecurityTest` (Light & Dark themes), incl. 7 new `lc07Ui_*` / `rbac09Ui_*` tests | JVM + Robolectric SDK 36 | `MasterRbacAndSecurityTest.kt` | `PASS` |
| EMU-06 | Release APK Signing / R8 Shrinking Build | Build the signed release APK; smoke-test R8 shrinking | Build succeeds; APK verified by `apksigner`; R8 keeps JNI/Audit entry points | Release build `./gradlew :app:assembleRelease` (repository signing config untouched; throwaway keystore + passwords via `KEYSTORE_PATH`/`STORE_PASSWORD`/`KEY_PASSWORD`): `BUILD SUCCESSFUL`, `app-release.apk` 54.3 MB, `apksigner verify` → "Verifies" (APK Signature Scheme v2), package `com.aistudio.wardvotersearch.sklqmr` versionCode 1, targetSdk 37, both trained-data models and Tesseract/Leptonica for 4 ABIs present. **R8 smoke (one-off, flag reverted afterwards):** with `isMinifyEnabled = true` the build succeeds (`minifyReleaseWithR8` ran, 37.6 MB, 0 "Missing class" warnings), `TessBaseAPI`/`Pix` kept un-renamed for JNI (the 2 removed items in `usage.txt` are synthetic backport lambdas). The release build was re-run on the final source tree at the end of the session (`lintVitalRelease` included). Not done: installing on a device and a runtime crash check | Gradle 9.3.1, SDK 37.0 | `app/build/outputs/apk/release/`, R8 `mapping.txt` | `PASS` (build + R8 smoke); runtime install/crash check `PENDING` (EXT-02); real signing needs the owner (EXT-04) |
| EMU-07 | 200% Font Scale (JVM half of A11Y-05) | Dense Bengali screens at `fontScale = 2.0` on 320 dp | No crash; content reachable | 3/3 `LargeFontScaleRenderTest` (found and fixed a `LazyColumn` duplicate-key crash in `RecordSearchScreen`) | JVM + Robolectric SDK 36 | `LargeFontScaleRenderTest.kt` | `PASS` (JVM); physical clipping/overlap `PENDING` |
| EMU-08 | Responsive shell (JVM half of MW-03/MW-04) | `NavigationBar` ↔ `NavigationRail` across window sizes, freeform resize loop, short landscape window, Activity recreation | No crash; tab, query, results and focus kept across the switch; session kept on recreation | 6/6: `MultiWindowResizeTest` (5) + `DemoSessionRecreationTest` (1). A negative control with a `remember`-ed ViewModel lost the session, so the recreation emulation is real | JVM + Robolectric SDK 36 (1300 × 900 dp canvas, state-driven window frame) | `MultiWindowResizeTest.kt`, `DemoSessionRecreationTest.kt` | `PASS` (JVM); live drag / fold / hover `PENDING` (EXT-02) |

> **Honesty Statement:** Live Android Emulator runtime testing remains `PENDING` and must be executed by the operator on the AI Studio Streaming Emulator or a physical Android device before production release. The new on-device OCR pass (Tesseract native library) in particular has only been exercised through desktop Tesseract and JVM tests of the surrounding pipeline.

## Session-1 environment notes

- A complete toolchain had to be assembled in the sandbox: full JDK 21 (only a JRE was installed), Gradle 9.3.1, Android SDK `platforms;android-37.0` + `build-tools;37.0.0`, and Maven Central through Google's mirror (the sandbox IP is rate-limited by `repo.maven.apache.org`).
- `app/google-services.json` is required for compilation (`R.string.default_web_client_id`); a non-committed placeholder was used.
- The debug APK builds (62.8 MB after adding Tesseract for 4 ABIs + 5 MB of models; 31.1 MB before).
