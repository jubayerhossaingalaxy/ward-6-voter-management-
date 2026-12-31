# Physical Printer Hardware Test Results — ৬ নং ওয়ার্ড ভোটার অনুসন্ধান

**Environment:** Cloud Linux build container — **NO physical printers, NO Android emulator, NO USB OTG, NO Bluetooth radio, NO ADB.**
**Honesty Policy:** No simulated, mock, or Robolectric result is marked as a hardware PASS.

| Hardware Test Category | Status | Reason | Required Hardware to Execute |
|---|---|---|---|
| Bluetooth Classic Thermal (58mm / 80mm) | **BLOCKED** | No physical BT printer or Android phone with BT radio | Android phone + Xprinter XP-58/XP-80 or Epson TM-P20 |
| Bluetooth LE (BLE) Thermal Printer | **BLOCKED** | No BLE GATT printer available | BLE thermal printer advertising 0x18F0 / 0xE7810A71 / ISSC UUID |
| USB OTG Thermal Printer | **BLOCKED** | No USB host / OTG cable / printer | Android phone + USB OTG adapter + ESC/POS USB printer |
| Wi-Fi / LAN Thermal Printer (Port 9100) | **BLOCKED** | No local LAN printer in container (loopback TCP server PASS separately) | Router + Wi-Fi/Ethernet ESC/POS printer on port 9100 |
| Wi-Fi / IPP A4 Printer (Mopria / HP / Epson / Canon / Brother) | **BLOCKED** | No physical A4 printer / Android OS Print Spooler UI | Android phone + Mopria-compatible A4 printer |
| ESC/POS Physical Print Output & Auto-Cut | **BLOCKED** | No physical thermal head or cutter | 58mm/80mm ESC/POS printer with auto-cut |
| TSPL Label Physical Print | **BLOCKED** | No physical label printer | TSC TE200 / TTP-244 |
| ZPL II Label Physical Print | **BLOCKED** | No physical Zebra printer | Zebra ZD420 / ZD220 / ZQ320 |
| CPCL Mobile Label Physical Print | **BLOCKED** | No physical CPCL printer | Honeywell RP2 / RP4 / Zebra ZQ520 |
| Physical Bengali Raster Readability Inspection | **BLOCKED** | Cannot visually inspect thermal paper in cloud container | Physical paper output from 203 dpi thermal printer |
| Real USB Permission Dialog & Cable Detach Recovery | **BLOCKED** | Requires real Android OS USB host dialog | Android 12+ phone + USB OTG printer |
| Real BLE MTU Negotiation & `onCharacteristicWrite` ACK | **BLOCKED** | Requires real BLE GATT stack | Android phone + BLE printer |
