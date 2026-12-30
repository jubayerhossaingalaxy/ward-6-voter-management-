# Universal Print Hub — Compatibility & Test Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান (Ward 6 Voter Search)  
**App Creator:** মোঃ শাকিল  
**Module:** Universal Print Hub (`com.example.printer.*` & `com.example.ui.printer.*`)  
**Honesty Rule:** No physical printer model is listed as tested unless tested on actual hardware.

## Automated Software Verification (`PASS` / `PENDING`)

| Area | Automated Verification | Status |
| --- | --- | --- |
| Identity & Protocol Resolution | `UniversalPrinterEngineTest.identityAndProtocolResolvers_classifyKnownAndRejectUnknownDevicesSafely` | `PASS` |
| Compatibility Statuses (8 levels) | `UniversalPrinterEngineTest.compatibilityEnums_haveExactRequiredCountsAndNoFabricatedPhysicalTests` | `PASS` |
| Driver Registry & Safe Fallback (9 drivers) | `UniversalPrinterEngineTest.driverFactory_selectsVerifiedDriverAndNeverSendsRawCommandsToUnknownPrinter` | `PASS` |
| Bengali Thermal Rendering (58mm / 80mm / Dithering / ESC/POS `GS v 0` / TSPL / ZPL / CPCL) | `UniversalPrinterEngineTest.renderer_bengaliTextDitheringAndEscPosTsplZplCpclEncodersWork` | `PASS` |
| 5-Step Fallback Chain | `UniversalPrinterEngineTest.fallbackManager_preservesExactFiveStepOrder` | `PASS` |
| MAC/IP Identifier Masking | `UniversalPrinterEngineTest.identifierMasker_redactsBluetoothMacAndIpAddresses` | `PASS` |
| Room DB v2 (`printer_profiles`, `print_history`, `MIGRATION_1_2`) | `UniversalPrinterEngineTest.roomProfileRepository_persistsUniqueProfilesDefaultFlagAndHistory` | `PASS` |
| Universal Print Hub Compose UI | `UniversalPrinterEngineTest.printHubUi_rendersSimpleDashboardSwitchesTabsAndHidesAdvancedByDefault` | `PASS` |
| Live Bluetooth Classic / BLE / USB OTG / Wi-Fi / Physical Printer Output | Requires real Android device and physical printer hardware | `NOT PHYSICALLY TESTED` |

## Physical Printer Compatibility Matrix (Honest Record)

| Brand | Model | Firmware | Connection Type | Protocol | Paper Size | Test Date | Test Result | Known Limitations |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Epson | TM-T20 / TM-T82 / TM-M30 / TM-P20 / TM-P80 | N/A | BT Classic / USB / Wi-Fi | ESC/POS | 80mm (576px) | — | `NOT PHYSICALLY TESTED` | Signature-based (`PROTOCOL_COMPATIBLE`); run physical test print before relying on output. |
| Xprinter | XP-58 / XP-P300 / RPP02N | N/A | BT Classic / USB | ESC/POS | 58mm (384px) | — | `NOT PHYSICALLY TESTED` | Bidirectional status unavailable on most clones. |
| Xprinter | XP-80 / XP-N160 / POS-80 | N/A | BT Classic / USB / Wi-Fi | ESC/POS | 80mm (576px) | — | `NOT PHYSICALLY TESTED` | Run physical test print to verify cutter & density. |
| Star Micronics | TSP100 / mC-Print / SM-S | N/A | BT Classic / USB / Wi-Fi | ESC/POS / StarPRNT | 80mm (576px) | — | `NOT PHYSICALLY TESTED` | `PARTIALLY_SUPPORTED`; StarPRNT mode may require manufacturer app. |
| Bixolon | SRP-350 / SPP-R200 / SPP-R310 | N/A | BT Classic / USB / Wi-Fi | ESC/POS | 80mm (576px) | — | `NOT PHYSICALLY TESTED` | Signature-based (`PROTOCOL_COMPATIBLE`). |
| TSC | TE200 / TTP-244 / DA210 | N/A | BT Classic / USB / Wi-Fi | TSPL | 80mm label | — | `NOT PHYSICALLY TESTED` | Bengali rendered as `BITMAP` graphic. |
| Zebra | ZD420 / ZD220 / ZQ320 | N/A | BT Classic / USB / Wi-Fi | ZPL | 80mm label | — | `NOT PHYSICALLY TESTED` | Bengali rendered as `^GFA` graphic. |
| Honeywell / Datamax | RP2 / RP4 / CPCL Mobile | N/A | BT Classic / USB | CPCL | 80mm label | — | `NOT PHYSICALLY TESTED` | Bengali rendered as `EG` graphic. |
| HP / Canon / Brother / Epson (A4) | IPP / Mopria / Inkjet / Laser | N/A | Android System Print / Wi-Fi | IPP / PDF | A4 (210mm) | — | `NOT PHYSICALLY TESTED` | Routed through Android `PrintManager` & `FileProvider`. |
