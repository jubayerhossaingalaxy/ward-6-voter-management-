# Virtual Printer System — Environment & Baseline Audit

**Date:** 2026-12-31
**Project:** `৬ নং ওয়ার্ড ভোটার অনুসন্ধান` (`com.aistudio.wardvotersearch.sklqmr`)
**Creator:** `মোঃ শাকিল`
**Baseline Tests:** `CLASSES=25 TESTS=129 FAIL=0 ERR=0 SKIP=0`
**Baseline Compile:** `compile_applet` PASS | `:app:compileReleaseKotlin` PASS
**Baseline Lint:** `0 errors, 47 warnings`

## 1. Execution Environment
| Component | Detected Value | Status |
|---|---|---|
| JDK | OpenJDK Temurin `21.0.13.1` LTS | AVAILABLE |
| Gradle | `9.3.1` (Kotlin `2.2.21`) | AVAILABLE |
| Android SDK Platforms | `android-36`, `android-36.1`, `android-37.0` | AVAILABLE |
| Build Tools | `36.0.0`, `37.0.0` | AVAILABLE |
| `adb` | `/opt/android/sdk/platform-tools/adb` (no device/emulator attached) | PRESENT / NO DEVICE |
| Android Emulator | Not installed in cloud container | BLOCKED |
| Physical Printers | None (no BT/BLE/USB OTG/Wi-Fi/ESC-POS/TSPL/ZPL/CPCL) | BLOCKED |
| Local Loopback TCP | Linux `127.0.0.1` ephemeral `ServerSocket` | AVAILABLE |
| Robolectric SDK | `4.16.1` (`@Config(sdk = [36])`) | AVAILABLE |

## 2. Production Printing Pipeline Flow
```
UniversalPrintHubScreen (UI)
  └─> UniversalPrintHubViewModel (RBAC check: Permission.GENERATE_DOCUMENTS)
        └─> UniversalPrinterManager (Façade)
              ├─> PrinterDiscoveryEngine ──> PrintTransportManager (BT/BLE/USB/LAN/System)
              ├─> PrinterIdentityResolver / PrinterProtocolResolver / PrinterCapabilityDetector
              ├─> PrinterConnectionManager (Mutex, blocks UNKNOWN/UNSUPPORTED)
              └─> PrintJobCoordinator (Mutex sequential queue, duplicate guard, transient retry)
                    └─> PrinterDriverFactory / PrinterDriverRegistry
                          ├─> EscPosDriver (BT Classic / BLE / USB / Wi-Fi 9100)
                          ├─> TsplDriver / ZplDriver / CpclDriver (Label Bitmap drivers)
                          ├─> AndroidSystemPrintDriver (A4 PDF -> PrintManager)
                          └─> ManufacturerShareDriver (Allowlisted FileProvider SHARE)
                                └─> UniversalPrintRenderer (Hind Siliguri + StaticLayout -> 1-bit raster / PDF)
                                      └─> PrinterProtocolValidator (pre-send check)
                                            └─> PrintTransport.write(bytes)
```

## 3. Existing Printer Module Audit Matrix
| File / Component | Status | Notes |
|---|---|---|
| `printer/domain/PrinterModels.kt` | FULLY IMPLEMENTED | 8 compatibility statuses, 14 troubleshoot codes, identifier masking |
| `printer/domain/PrinterCompatibilityDatabase.kt` | FULLY IMPLEMENTED | Known vendor/VID/PID/package allowlist |
| `printer/domain/PrinterIdentityResolver.kt` | FULLY IMPLEMENTED | Deterministic brand/transport resolution |
| `printer/domain/PrinterProtocolResolver.kt` | FULLY IMPLEMENTED | Honest protocol mapping; defaults unknown to `UNKNOWN` |
| `printer/domain/PrinterCapabilityDetector.kt` | FULLY IMPLEMENTED | Conservative capability flags; never claims unverified status query |
| `printer/renderer/UniversalPrintRenderer.kt` | PARTIALLY IMPLEMENTED | Raster-only encoders (`ESC @`, `GS v 0`, `ESC d 3`, `GS V 66 0`; TSPL `SIZE/GAP/CLS/BITMAP/PRINT`; ZPL `^XA/^FO/^GFA/^XZ`; CPCL `!/EG/FORM/PRINT`). Native ESC/POS/TSPL/ZPL/CPCL text/barcode/QR commands are NOT emitted (intentional for Bengali shaping via `StaticLayout`). `PdfDocument` JNI unavailable in Robolectric. |
| `printer/driver/EscPosDriver.kt` | FULLY IMPLEMENTED | Uses `PrinterProtocolValidator`, honors copies `1..5`, partial-copy diagnostic |
| `printer/driver/LabelAndSystemDrivers.kt` | FULLY IMPLEMENTED | TSPL/ZPL/CPCL bitmap drivers + System Print + Allowlisted Manufacturer Share |
| `printer/driver/PrinterDriver.kt` / `PrinterDriverRegistry.kt` | FULLY IMPLEMENTED | Deterministic selection, fallback routing |
| `printer/transport/PrintTransport.kt` | FULLY IMPLEMENTED | `NetworkAddressValidator` (RFC1918/link-local, port allowlist, control-char rejection), 16 MB cap |
| `printer/transport/PrintTransportManager.kt` | FULLY IMPLEMENTED | Supports `allowLoopbackForTesting` & `customTransports` DI |
| `printer/transport/BluetoothClassicTransport.kt` | FULLY IMPLEMENTED (HW UNVERIFIED) | Mutex, timeout cleanup, error classification; requires physical device |
| `printer/transport/BluetoothBleTransport.kt` | FULLY IMPLEMENTED (HW UNVERIFIED) | MTU negotiation, write ACK deferred sync; requires physical device |
| `printer/transport/UsbPrinterTransport.kt` | FULLY IMPLEMENTED (HW UNVERIFIED) | Dynamic action, `FLAG_MUTABLE`, `FEATURE_USB_HOST`, zero-write guard; requires physical device |
| `printer/transport/NetworkPrinterTransport.kt` | FULLY IMPLEMENTED (HW UNVERIFIED) | NSD API 34+ & legacy, SSRF protection, IPP 631 raw-write block; **testable locally via loopback TCP server** |
| `printer/transport/AndroidSystemPrintTransport.kt` | FULLY IMPLEMENTED (HW UNVERIFIED) | Discovers installed print services; API 33 `PackageInfoFlags` |
| `printer/engine/PrinterConnectionManager.kt` | FULLY IMPLEMENTED | Mutex-serialized, blocks direct connect to `UNKNOWN`/`UNSUPPORTED` |
| `printer/engine/PrinterDiscoveryEngine.kt` | FULLY IMPLEMENTED | `runCatching` isolation + deduplication |
| `printer/engine/PrintFallbackManager.kt` | FULLY IMPLEMENTED | 5-step fallback chain |
| `printer/engine/PrintJobCoordinator.kt` | PARTIALLY IMPLEMENTED | Missing `pauseQueue()`, `resumeQueue()`, and `retryJob(jobId)` (to be added cleanly for full queue control) |
| `printer/engine/UniversalPrinterManager.kt` | FULLY IMPLEMENTED | Façade exposing DI hooks (`allowLoopbackForTesting`, `customTransports`, `retryDelayMs`) |
| `printer/data/PrinterProfileRepository.kt` | FULLY IMPLEMENTED | Rename, set default, delete, MAC/IP redaction in history |
| `ui/printer/UniversalPrintHubScreen.kt` | FULLY IMPLEMENTED | 3 tabs, LAN manual dialog, profile CRUD; will add subtle debug-only entry button gated by `VirtualPrinterEntryPoint.isAvailable` |
| `ui/printer/UniversalPrintHubViewModel.kt` | FULLY IMPLEMENTED | RBAC enforced on all mutations |
| `ui/printer/PrinterDetailsAndAdvanced.kt` | FULLY IMPLEMENTED | Advanced driver override, paper width, copies `1..5`, clear completed |
| `data/pdf/DocumentGenerator.kt` | FULLY IMPLEMENTED (PdfDoc JNI BLOCKED) | `planListPages()` pure Kotlin tested; native `PdfDocument` blocked in Robolectric JVM |
| `app/src/debug/java/com/example/printer/virtual/` | MISSING | To be created in this task |
| `app/src/release/java/com/example/printer/virtual/` | MISSING | To be created (no-op stub guaranteeing compile-time isolation) |
| `app/src/test/resources/printer/fixtures/` | MISSING | Independent golden fixtures to be created |
| Virtual Printer Parsers (ESC/POS, TSPL, ZPL, CPCL) | MISSING | To be created under `src/debug/` |
| Local Virtual TCP Server (`127.0.0.1`) | MISSING | To be created under `src/debug/` |

## 4. Notable Gaps / Honest Notes
1. **No physical printers or Android emulator exist in this environment.** All real RFCOMM/BLE GATT/USB OTG/OS Print Spooler/thermal paper tests remain `PHYSICAL HARDWARE UNVERIFIED` / `BLOCKED`.
2. **Production encoders are raster-only** for Bengali fidelity (`Hind Siliguri` + `StaticLayout`). The virtual command parsers will support ALL emitted raster commands plus standard text/barcode/QR/alignment/style commands so both current production payloads and golden fixtures can be validated — while clearly flagging unknown/unsupported commands.
3. **Debug/Release isolation** will use separate Gradle source sets (`src/debug/` and `src/release/`), ensuring zero debug UI, fake transports, failure injection, or local TCP servers exist in Release builds.
