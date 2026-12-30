# Multi-Window & Responsive Layout Test Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান

## Status Breakdown

| Test ID | Feature | Test Description | Expected Result | Actual Result | Environment | Evidence | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| MW-01 | Container-Based Responsive Code | Use `BoxWithConstraints` + `NavigationRail` on wide screens and `widthIn(max = ...)` | Present in root shells and auth screens | Verified in `AppRoot.kt` (`BoxWithConstraints` L448, `NavigationRail` L515, `widthIn(max = 310.dp)` L408), `DemoWorkspace.kt` (L126, L208), `AuthScreens.kt` (`widthIn(max = 420.dp / 480.dp)`) | Static Code Audit | `grep` output | `PASS` |
| MW-02 | Compact Viewport Rendering (320×470dp) | Render Guest Demo & Admin UI under Robolectric compact viewport | Scrollable content, no crashes, accessible controls | Passed after relocating role strip into `DemoHomeTab` and scrolling `LazyColumn` | JVM + Robolectric SDK 36 | `GuestDemoModeTest.kt`, `MasterRbacAndSecurityTest.kt` | `PASS` |
| MW-03 | Physical Split-Screen / Foldable Resize | Drag window divider live on Android 12–16 foldable / tablet | Seamless `NavigationBar` <-> `NavigationRail` switch without state loss | Not executed (no physical device / emulator) | Cloud build container | None | `PENDING` |
| MW-04 | ChromeOS / Freeform Window Drag | Verify hover states and dynamic resize with mouse/trackpad | Smooth resize & focus | Not executed | Cloud build container | None | `PENDING` |
