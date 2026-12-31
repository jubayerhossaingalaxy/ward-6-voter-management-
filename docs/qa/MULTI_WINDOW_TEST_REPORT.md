# Multi-Window & Responsive Layout Test Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Container Constraint:** No Android Emulator, `adb`, or physical device is available in the build sandbox (no `/dev/kvm`, 2 vCPU). Live divider drags on real foldables/tablets and ChromeOS were not executed.  
**Last executed:** 2026-12-31 (continuous execution session 1)

## Status Breakdown

| Test ID | Feature | Test Description | Expected Result | Actual Result | Environment | Evidence | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| MW-01 | Container-Based Responsive Code | Use `BoxWithConstraints` + `NavigationRail` on wide screens and `widthIn(max = ...)` | Present in root shells and auth screens | Verified in `AppRoot.kt` (`BoxWithConstraints` L465, `useRail = maxWidth >= 840.dp` L466, `NavigationRail` L532, drawer `widthIn(max = 310.dp)` L425), `DemoWorkspace.kt` (L126–127, `NavigationRail` L208) and `AuthScreens.kt` (`widthIn(max = 420.dp / 480.dp)`). Both shells share the 840 dp rule | Static Code Audit (`grep`, 2026-12-31) | command output | `PASS` |
| MW-02 | Compact Viewport Rendering (320×470dp) | Render Guest Demo & Admin UI under Robolectric compact viewport | Scrollable content, no crashes, accessible controls | Passed after relocating role strip into `DemoHomeTab` and scrolling `LazyColumn` | JVM + Robolectric SDK 36 | `GuestDemoModeTest.kt` (9), `MasterRbacAndSecurityTest.kt` (16) | `PASS` |
| MW-03 | Split-Screen / Foldable Resize (JVM half) | Change the window constraints while composed, as a divider drag or unfold does | `NavigationBar` ↔ `NavigationRail` switch without state loss | **`MultiWindowResizeTest` 5/5.** 360 dp and 839 dp keep the bottom bar; the rail starts exactly at 840 dp and replaces the bar. Crossing the threshold in both directions keeps the selected tab, the search query, the filtered results and the text-field focus. A 780 × 340 dp landscape split window keeps the demo banner and navigation usable. **`DemoSessionRecreationTest` 1/1:** recreating the Activity (fold / rotate; `MainActivity` declares no `configChanges`) retains the Activity-scoped `DemoViewModel` and re-renders role, tab and query. Negative control run once and not kept: the same scenario with a `remember`-ed ViewModel loses the session, so the emulation is real | JVM + Robolectric SDK 36, 1300 × 900 dp canvas | `MultiWindowResizeTest.kt`, `DemoSessionRecreationTest.kt` → `./gradlew :app:testDebugUnitTest` | `PASS` (JVM); **live device drag `PENDING`** (EXT-02) |
| MW-03b | Live Split-Screen / Foldable Resize (device) | Drag the divider on Android 12–16 foldable / tablet; fold and unfold | Seamless switch without state loss, correct system insets | Not executed (no emulator / device, no KVM) | — | — | `PENDING` (EXT-02) |
| MW-04 | ChromeOS / Freeform Window Drag | Continuous resize; hover states with mouse/trackpad | Smooth resize, focus kept | **JVM half PASS:** a six-step freeform resize (500 → 1200 → 650 → 840 → 390 → 1000 dp) switches the chrome on every step and keeps the search. Hover / pointer visuals are not verifiable on a JVM | JVM + Robolectric SDK 36 | `MultiWindowResizeTest.freeformResizing_switchesChromeOnEveryStepWithoutLosingTheSearch` | `PARTIAL` — hover states and real freeform window `PENDING` (EXT-02) |

## Scope and limits of the JVM evidence

- The exercised shell is `DemoWorkspace` (Guest Demo Mode), the only shell that renders without a live Firebase session. The production shell in `AppRoot.kt` uses the same `useRail = maxWidth >= 840.dp` rule and the same `Scaffold`/`Row` structure (MW-01, static) and owns its state in the Activity-scoped `AppViewModel`, but its runtime behaviour across a resize was **not** executed.
- Real window insets (`WindowInsets.safeDrawing` with cutouts / gesture bars), animation smoothness and TalkBack focus order across a resize need a device.
- The tests declare `qualifiers = "w1300dp-h900dp"` so the Robolectric canvas can host wide frames; the frame itself is a state-driven `Box`, so a resize is a constraint change without Activity recreation, exactly like a divider drag.

> **Honesty Statement:** JVM evidence covers layout behaviour and state retention only. Live multi-window, foldable posture changes and ChromeOS freeform testing must be executed by the operator on the AI Studio Streaming Emulator or real hardware before production release.
