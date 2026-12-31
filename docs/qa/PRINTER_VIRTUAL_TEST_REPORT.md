# Complete Virtual Printer System Report — `৬ নং ওয়ার্ড ভোটার অনুসন্ধান`

**Creator:** `মোঃ শাকিল`
**Date:** 2026-12-31
**Debug Build / Tests:** `compile_applet` **PASS** | `:app:testDebugUnitTest` **29 classes, 152 tests, 0 failures, 0 errors, 0 skipped**
**Release Build Check:** `:app:compileReleaseKotlin` **PASS** (compile-time isolated no-op stub)

---

## Executive Summary
Because no physical printers or Android emulators exist in this environment, we implemented a **complete, deterministic, debug-isolated Virtual Printer System** under `app/src/debug/java/com/example/printer/virtual/` (with a pure no-op stub under `app/src/release/java/com/example/printer/virtual/`). It plugs directly into the **real production `UniversalPrinterManager`**, real `UniversalPrintRenderer`, real `EscPosDriver`/`TsplDriver`/`ZplDriver`/`CpclDriver`, real `PrinterProtocolValidator`, and real `PrintJobCoordinator` — zero production encoders were replaced with mocks.

**Real defects caught and fixed by this system:**
1. `TsplCommandParser` quoted-string regex returned font `"3"` instead of text `"WARD 6 OFFICE"` → fixed with `findAll(line).lastOrNull()`.
2. `ZplCommandParser` greedy `[A-Z]{1,3}` tokenizer swallowed `"W"` from `^FDWARD 6 OFFICE` → fixed with explicit longest-first opcode alternation.
3. Robolectric default `LEGACY` graphics mode silently produced blank 0% black-bit rasters; enabling `@GraphicsMode(GraphicsMode.Mode.NATIVE)` produced real HarfBuzz/Skia Bengali glyphs decoded straight from raw captured bytes into legible PNG previews (`clipped=false`).
4. Added `pauseQueue()`, `resumeQueue()`, `isQueuePaused`, and `retryJob(jobId)` cleanly to `PrintJobCoordinator` and `UniversalPrinterManager` without breaking any existing tests.

---

## Acceptance Scenarios A–J Summary
| Scenario | Description | Classification | Evidence |
|---|---|---|---|
| A | 58mm Bengali receipt (ESC/POS, virtual BT) | VIRTUAL PRINTER PASS | `scenario_a_58mm_bn_receipt.{bin,summary.txt,preview.png}` |
| B | 80mm Bengali receipt (ESC/POS + `GS V`, virtual BT) | VIRTUAL PRINTER PASS | `scenario_b_80mm_bn_receipt.{bin,summary.txt,preview.png}` |
| C | TSPL label (`100×38mm`, inverted binary bitmap) | VIRTUAL PRINTER PASS | `scenario_c_tspl_label.{txt,summary.txt,preview.png}` |
| D | ZPL II label (`^GFA` over real loopback TCP) | LOCAL TCP TEST PASS / VIRTUAL PRINTER PASS | `scenario_d_zpl_label.{txt,summary.txt,preview.png}` |
| E | CPCL mobile label (`EG` hex + `FORM` + `PRINT`) | VIRTUAL PRINTER PASS | `scenario_e_cpcl_label.{txt,summary.txt,preview.png}` |
| F | Local TCP ESC/POS 80mm (real `127.0.0.1` socket) | LOCAL TCP TEST PASS | `scenario_f_local_tcp_escpos.{bin,summary.txt,preview.png}` |
| G | Transient `BUSY` failure + automatic retry recovery | INTEGRATION TEST PASS | `VirtualBengaliAndAcceptanceScenariosTest` |
| H | Interrupted `PARTIAL_WRITE` → `PARTIAL_PRINT` (no auto-retry) | INTEGRATION TEST PASS | `VirtualBengaliAndAcceptanceScenariosTest` |
| I | Virtual PDF print workflow (valid PDF pass-through) | PARTIAL (pass-through PASS; native `PdfDocument`/spooler BLOCKED) | `virtual-printer-sample.pdf` |
| J | 1,000-record pagination (`6.96ms`) & 30-line BN thermal render (`216.89ms`, `103,065B`, 3 slices) | UNIT/INTEGRATION TEST PASS | `bengali-pdf-performance-matrix.md` |

---

## Answers to All 26 Verification Questions
1. **What real printers were available?** None (zero BT, BLE, USB OTG, Wi-Fi/LAN, ESC/POS, TSPL, ZPL, or CPCL hardware).
2. **Was an Android emulator available?** No (`adb` binary exists, no emulator/device attached).
3. **Were production encoders replaced with mocks?** No — all virtual printers receive bytes directly from `UniversalPrintRenderer` via the real drivers and `PrinterProtocolValidator`.
4. **How is the Virtual Printer System isolated from Release builds?** Strict Gradle source-set split: full implementation in `app/src/debug/java/com/example/printer/virtual/`; pure no-op stub (`isAvailable = false`) in `app/src/release/java/com/example/printer/virtual/`. Verified by grep (0 debug symbols in `main`/`release`) and `:app:compileReleaseKotlin` PASS.
5. **What virtual printer types are registered by default?** 9 devices: 58mm BT ESC/POS, 80mm BT ESC/POS, 58mm BLE ESC/POS, 80mm USB OTG ESC/POS, 80mm Local TCP ESC/POS, 100mm TSPL, 100mm ZPL II (TCP), 58mm CPCL, and Virtual System Print PDF.
6. **Which ESC/POS commands are parsed?** `ESC @`, `ESC a`, `ESC E`, `ESC -`, `ESC d`, `ESC p`, `GS !`, `GS V`, `GS v 0` (bitmap decoder), `GS k`, `GS ( k`, `DLE EOT`, `LF`, `CR`, plain UTF-8 text; unknown/truncated sequences are explicitly flagged.
7. **Which TSPL commands are parsed?** `SIZE`, `GAP`, `OFFSET`, `DENSITY`, `SPEED`, `DIRECTION`, `CLS`, `TEXT`, `BARCODE`, `QRCODE`, `BITMAP` (binary inverted decoder), `PRINT`, `SET`; unknown commands flagged.
8. **Which ZPL II commands are parsed?** `^XA`, `^XZ`, `^FO`, `^FT`, `^FD`, `^FS`, `^PW`, `^LL`, `^A*`, `^BC`/`^BCN`, `^BQ`/`^BQN`, `^GF`/`^GFA` (hex bitmap decoder), `^PQ`; unknown commands flagged.
9. **Which CPCL commands are parsed?** `!`, `TEXT`/`T`, `BARCODE`/`B`, `B QR`, `EG` (hex bitmap decoder), `FORM`, `PRINT`; unknown commands flagged.
10. **Were independent golden test fixtures used?** Yes — 8 hand-authored fixtures under `app/src/test/resources/printer/fixtures/` (never generated by production encoders).
11. **Did production encoders round-trip 100% identically through the parsers?** Yes — 100.000% bit match for ESC/POS, TSPL, ZPL II, and CPCL.
12. **How are Virtual Bluetooth Classic & BLE tested?** Via `VirtualBluetoothTransport` covering adapter unavailable/disabled, permission denied, discovery, connect, write/SHA-256, disconnect, and BLE MTU chunk framing.
13. **How is Virtual USB OTG tested?** Via `VirtualUsbTransport` covering host unavailable, permission denied, non-printer USB class rejection (`0x08`), claim/bulk-OUT write, zero-byte write, detach mid-job, and recovery.
14. **Is the local virtual TCP server using real sockets?** Yes — `java.net.ServerSocket` bound strictly to `127.0.0.1` ephemeral port `0`, tested with the real `NetworkPrinterTransport(allowLoopbackForTesting = true)` plus 3 concurrent client sockets and simulated disconnect.
15. **Is loopback blocked in production mode?** Yes — `NetworkAddressValidator.parseAndValidate("127.0.0.1", 9100, allowLoopbackForTesting = false)` returns `Invalid`.
16. **Are Bengali conjuncts/matras/digits rendered properly?** Yes — verified visually via Robolectric `NATIVE` graphics mode (`Hind Siliguri` + `StaticLayout`) decoded from raw printer bytes into PNG previews (`clipped=false`).
17. **What failure injection modes are supported?** 16 active modes across Connection (`OFFLINE`, `BUSY`, `CONNECTION_REFUSED`, `CONNECTION_TIMEOUT`, `PERMISSION_DENIED`, `PRINTER_NOT_FOUND`, `UNSUPPORTED_PROTOCOL`, `BT_ADAPTER_DISABLED`, `USB_DETACHED`, `USB_NON_PRINTER_CLASS`), Transmission (`ZERO_BYTES_WRITTEN`, `PARTIAL_WRITE`, `MID_TX_DISCONNECT`, `CORRUPTED_PAYLOAD`), Queue (`JOB_INTERRUPTED`), and Rendering (`OVERSIZED_PAYLOAD`).
18. **Does `PARTIAL_PRINT` ever auto-retry?** No — verified `captureCount == before + 1` in Scenario H to prevent duplicate paper waste.
19. **Do queue pause, resume, cancel, and explicit retry work?** Yes — verified in `VirtualPrinterFailureInjectionAndSecurityTest` and exposed on `UniversalPrinterManager` / `VirtualPrinterDebugScreen`.
20. **Does the debug Virtual Printer Lab UI pass automated tests?** Yes — `VirtualPrinterDebugScreen` Compose Robolectric test renders controls, switches inspector tabs (`Commands`, `Raw / Hex`, `Queue/Logs`), and toggles queue pause state.
21. **Did any existing tests break?** No — all 129 baseline tests still pass (`29 classes, 152 tests, 0 failures`).
22. **Were any database schemas, auth, RBAC, or Firebase rules modified?** No.
23. **Are captured raw bytes, summaries, and PNG previews saved?** Yes — 18 artifact files under `docs/qa/evidence/printer/virtual/virtual-printer-output/`.
24. **What remains `BLOCKED` or `UNVERIFIED`?** Real physical BT/BLE/USB/Wi-Fi thermal/label printing, physical paper/cutter/density/head behavior, Android OS Print Spooler dialog, native `PdfDocument` JNI rendering on device, and release signing upload keystore.
25. **Can any physical printer compatibility be claimed as 100% verified?** No — all hardware paths are strictly labeled `PHYSICAL HARDWARE UNVERIFIED / BLOCKED`.
26. **What is the final status of the Virtual Printer System?** **Complete & Verified (Software/Virtual/Local-TCP)** — ready for hardware testing as soon as a real Android device and printer are available.

## Evidence Files
- `docs/qa/evidence/printer/virtual/audit-baseline.md`
- `docs/qa/evidence/printer/virtual/protocol-test-results.txt`
- `docs/qa/evidence/printer/virtual/transports-queue-security-results.txt`
- `docs/qa/evidence/printer/virtual/bengali-pdf-performance-matrix.md`
- `docs/qa/evidence/printer/virtual/virtual-printer-output/scenario_{a,b,c,d,e,f}_*`
