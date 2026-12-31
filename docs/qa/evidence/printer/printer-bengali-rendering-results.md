# Bengali Printing & Rendering Results — ৬ নং ওয়ার্ড ভোটার অনুসন্ধান

## Architecture
- **Thermal / Label Printers (`ESC/POS`, `TSPL`, `ZPL`, `CPCL`):** Bengali text is NEVER sent as raw codepage bytes (which corrupts conjuncts on printers lacking Bengali ROM fonts). Instead, text is shaped via Android `StaticLayout` + bundled `res/font/hind_siliguri.ttf`, rendered into an ARGB `Bitmap`, converted via Floyd-Steinberg dithering to 1-bit MSB-first monochrome raster bytes, and emitted as raster graphics (`GS v 0`, `BITMAP`, `^GFA`, `EG`).
- **A4 / IPP / System Print:** Uses Android `PdfDocument` + bundled `Hind Siliguri` font with line-boundary pagination (`computeLineBoundaryPages()`).

## Automated Verification Results (`./gradlew :app:testDebugUnitTest`)
| Bengali Test Case | Result | Evidence |
|---|---|---|
| Conjuncts (`ক্ষ`, `ত্র`, `জ্ঞ`, `শ্র`, `ন্ত্র`, `স্ত্র`) | **PASS (JVM)** | `UniversalPrinterEngineTest`, `PrinterProtocolAndBengaliTest` |
| Vowel signs & phalas (`প্রিন্ট`, `ক্রেতা`, `স্বাক্ষর`, `বিদ্যালয়`) | **PASS (JVM)** | `UniversalPrinterEngineTest` |
| ZWJ (`U+200D`, e.g., `র‍্যাপ`) & ZWNJ (`U+200C`) preserved while ESC/GS/NUL/DEL/CR stripped | **PASS (JVM)** | `PrinterProtocolAndBengaliTest.normalizeBengali_stripsControlInjectionWhilePreservingZwjZwnjAndConjuncts` |
| Bengali digits (`০১২৩৪৫৬৭৮৯`) | **PASS (JVM)** | `UniversalPrinterEngineTest`, `PrinterProtocolAndBengaliTest` |
| Mixed Bengali + English wrapping | **PASS (JVM)** | `UniversalPrinterEngineTest` |
| Line-boundary PDF pagination (zero mid-glyph horizontal cuts) | **PASS (JVM)** | `PrinterProtocolAndBengaliTest.lineBoundaryPagination_neverSlicesLinesAndCoversAllLinesExactlyOnce` |
| 58mm (`384px`, `48B`), 80mm (`576px`, `72B`), A4 (`595px`) target widths | **PASS (JVM)** | `PrinterProtocolAndBengaliTest.targetWidthPx_handles58mm80mmAndA4Accurately` |
| Physical 203 dpi thermal paper legibility & ink/heat density | **BLOCKED** | Requires real physical printer output |
| On-device `PdfDocument` rendering of Hind Siliguri A4 PDF | **BLOCKED** | Robolectric JVM lacks native `PdfDocument` stub |
