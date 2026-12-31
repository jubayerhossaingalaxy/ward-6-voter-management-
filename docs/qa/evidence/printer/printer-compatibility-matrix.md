# Printer Compatibility Matrix — ৬ নং ওয়ার্ড ভোটার অনুসন্ধান

> **Honesty Rule:** Every entry below is **NOT_PHYSICALLY_TESTED** until verified on real printer hardware. JVM/Robolectric tests confirm protocol encoding, validation, and transport safety only.

| Brand / Family | Models | Transports | Protocol | Paper / Width | Bengali Mode | App Base Level | Physical Hardware Status |
|---|---|---|---|---|---|---|---|
| Epson | TM-T20 / T82 / M30 / P20 / P80 | BT Classic, USB OTG, Wi-Fi | ESC/POS | 80mm (576px) | `BITMAP_RASTER` | `PROTOCOL_COMPATIBLE` | **BLOCKED (Not Tested)** |
| Xprinter | XP-58 / XP-P300 / RPP02N | BT Classic, USB OTG | ESC/POS | 58mm (384px) | `BITMAP_RASTER` | `PROTOCOL_COMPATIBLE` | **BLOCKED (Not Tested)** |
| Xprinter | XP-80 / XP-N160 / POS-80 | BT Classic, USB OTG, Wi-Fi | ESC/POS | 80mm (576px) | `BITMAP_RASTER` | `PROTOCOL_COMPATIBLE` | **BLOCKED (Not Tested)** |
| Star Micronics | TSP100 / mC-Print / SM-S | BT Classic, USB OTG, Wi-Fi | ESC/POS | 80mm (576px) | `BITMAP_RASTER` | `PARTIALLY_SUPPORTED` | **BLOCKED (Not Tested)** |
| Bixolon | SRP-350 / SPP-R200 / R310 | BT Classic, USB OTG, Wi-Fi | ESC/POS | 80mm (576px) | `BITMAP_RASTER` | `PROTOCOL_COMPATIBLE` | **BLOCKED (Not Tested)** |
| TSC | TE200 / TTP-244 / DA210 | BT Classic, USB OTG, Wi-Fi | TSPL | 80mm (576px) | `LABEL_BITMAP` | `PROTOCOL_COMPATIBLE` | **BLOCKED (Not Tested)** |
| Zebra | ZD420 / ZD220 / ZQ320 | BT Classic, USB OTG, Wi-Fi | ZPL II (`^GFA`) | 80mm (576px) | `LABEL_BITMAP` | `PROTOCOL_COMPATIBLE` | **BLOCKED (Not Tested)** |
| Honeywell / Datamax | RP2 / RP4 / ZQ520 | BT Classic, USB OTG | CPCL (`EG`) | 80mm (576px) | `LABEL_BITMAP` | `PROTOCOL_COMPATIBLE` | **BLOCKED (Not Tested)** |
| HP / Canon / Brother / Epson A4 | IPP / Mopria / Laser / Inkjet | Android System Print, Wi-Fi IPP | `SYSTEM_PRINT_SERVICE` / `IPP_PDF` | A4 (210mm) | `ANDROID_PDF_VECTOR` | `SYSTEM_PRINT_SUPPORTED` | **BLOCKED (Not Tested)** |
| Unknown / Audio BT / Unverified BLE | Any non-matching device | BT Classic / BLE / USB | `UNKNOWN` | — | — | `UNSUPPORTED` / `UNKNOWN` | Safe-blocked (no raw commands sent) |
