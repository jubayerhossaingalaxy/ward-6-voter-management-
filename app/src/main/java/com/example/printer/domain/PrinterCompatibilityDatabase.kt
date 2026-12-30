package com.example.printer.domain

/**
 * Curated capability reference database for common printer families.
 * HONESTY RULE: Every entry is marked NOT_PHYSICALLY_TESTED until physically validated
 * on real hardware and logged in docs/qa/PRINTER_COMPATIBILITY_REPORT.md.
 */
data class KnownPrinterSignature(
    val brand: String,
    val modelPattern: String,
    val nameKeywords: List<String>,
    val usbVendorIds: Set<Int> = emptySet(),
    val macOuiPrefixes: Set<String> = emptySet(),
    val protocol: PrinterProtocol,
    val preferredTransports: Set<PrinterTransportType>,
    val paperWidthMm: Int,
    val printableWidthPx: Int,
    val dpi: Int = 203,
    val supportsAutoCut: Boolean = false,
    val supportsStatusQuery: Boolean = false,
    val supportsPdfNative: Boolean = false,
    val supportsLabelCommands: Boolean = false,
    val supportedCommands: List<String>,
    val bengaliMode: BengaliRenderingMode,
    val baseCompatibility: CompatibilityLevel,
    val notesBn: String,
    val physicalTestStatus: PhysicalTestStatus = PhysicalTestStatus.NOT_PHYSICALLY_TESTED
)

object PrinterCompatibilityDatabase {

    const val SPP_UUID = "00001101-0000-1000-8000-00805f9b34fb"

    // Well-documented BLE thermal printer GATT service UUIDs (lower-case).
    val KNOWN_BLE_PRINTER_SERVICES: Set<String> = setOf(
        "000018f0-0000-1000-8000-00805f9b34fb", // Common documented POS BLE service
        "e7810a71-73ae-499d-8c15-faa9aef0c3f2", // Documented ESC/POS BLE service
        "49535343-fe7d-4ae5-8fa9-9fafd205e455"  // Microchip transparent UART used by some receipt printers
    )

    val KNOWN_BLE_WRITE_CHARACTERISTICS: Set<String> = setOf(
        "00002af1-0000-1000-8000-00805f9b34fb",
        "bef8d6c9-9c21-4c9e-b632-bd58c1009f9f",
        "49535343-8841-43f4-a8d4-ecbe34729bb3"
    )

    val KNOWN_SIGNATURES: List<KnownPrinterSignature> = listOf(
        KnownPrinterSignature(
            brand = "Epson",
            modelPattern = "TM-Series (TM-T20/T82/M30/P20/P80)",
            nameKeywords = listOf("tm-t", "tm-m", "tm-p", "epson tm"),
            usbVendorIds = setOf(0x04B8),
            protocol = PrinterProtocol.ESC_POS,
            preferredTransports = setOf(
                PrinterTransportType.BLUETOOTH_CLASSIC,
                PrinterTransportType.USB_OTG,
                PrinterTransportType.WIFI_NETWORK
            ),
            paperWidthMm = 80,
            printableWidthPx = 576,
            dpi = 203,
            supportsAutoCut = true,
            supportsStatusQuery = true,
            supportedCommands = listOf("ESC @", "GS v 0", "GS V", "DLE EOT"),
            bengaliMode = BengaliRenderingMode.BITMAP_RASTER,
            baseCompatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE,
            notesBn = "Epson TM পরিবার ESC/POS রাস্টার বাংলা সমর্থনের জন্য পরিচিত; ফিজিক্যাল টেস্ট প্রিন্ট আবশ্যক।"
        ),
        KnownPrinterSignature(
            brand = "Xprinter",
            modelPattern = "XP-58 / XP-P300 / RPP02N",
            nameKeywords = listOf("xp-58", "xp58", "mpt-ii", "pt-210", "rpp02", "pos-58", "mtp-2"),
            usbVendorIds = setOf(0x0483, 0x0416, 0x1FC9),
            protocol = PrinterProtocol.ESC_POS,
            preferredTransports = setOf(
                PrinterTransportType.BLUETOOTH_CLASSIC,
                PrinterTransportType.USB_OTG
            ),
            paperWidthMm = 58,
            printableWidthPx = 384,
            dpi = 203,
            supportsAutoCut = false,
            supportsStatusQuery = false,
            supportedCommands = listOf("ESC @", "GS v 0", "ESC d"),
            bengaliMode = BengaliRenderingMode.BITMAP_RASTER,
            baseCompatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE,
            notesBn = "58mm থার্মাল ESC/POS; স্ট্যাটাস রিটার্ন সীমিত হতে পারে।"
        ),
        KnownPrinterSignature(
            brand = "Xprinter",
            modelPattern = "XP-80 / XP-N160 / POS-80",
            nameKeywords = listOf("xp-80", "xp80", "xp-n160", "pos-80", "rp80", "gp-80"),
            usbVendorIds = setOf(0x0483, 0x0416, 0x1FC9),
            protocol = PrinterProtocol.ESC_POS,
            preferredTransports = setOf(
                PrinterTransportType.BLUETOOTH_CLASSIC,
                PrinterTransportType.USB_OTG,
                PrinterTransportType.WIFI_NETWORK
            ),
            paperWidthMm = 80,
            printableWidthPx = 576,
            dpi = 203,
            supportsAutoCut = true,
            supportsStatusQuery = false,
            supportedCommands = listOf("ESC @", "GS v 0", "GS V"),
            bengaliMode = BengaliRenderingMode.BITMAP_RASTER,
            baseCompatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE,
            notesBn = "80mm থার্মাল ESC/POS; ফিজিক্যাল টেস্ট প্রিন্ট করে যাচাই করুন।"
        ),
        KnownPrinterSignature(
            brand = "Star Micronics",
            modelPattern = "TSP100 / mC-Print / SM-S",
            nameKeywords = listOf("star", "tsp100", "tsp650", "mc-print", "sm-s230", "sm-l200"),
            usbVendorIds = setOf(0x0519),
            protocol = PrinterProtocol.ESC_POS,
            preferredTransports = setOf(
                PrinterTransportType.BLUETOOTH_CLASSIC,
                PrinterTransportType.USB_OTG,
                PrinterTransportType.WIFI_NETWORK
            ),
            paperWidthMm = 80,
            printableWidthPx = 576,
            dpi = 203,
            supportsAutoCut = true,
            supportsStatusQuery = true,
            supportedCommands = listOf("ESC @", "GS v 0"),
            bengaliMode = BengaliRenderingMode.BITMAP_RASTER,
            baseCompatibility = CompatibilityLevel.PARTIALLY_SUPPORTED,
            notesBn = "Star ডিভাইস StarPRNT মোডে থাকলে ESC/POS ইমুলেশন বা নির্মাতার অ্যাপ প্রয়োজন হতে পারে।"
        ),
        KnownPrinterSignature(
            brand = "Bixolon",
            modelPattern = "SRP-350 / SPP-R200 / SPP-R310",
            nameKeywords = listOf("bixolon", "srp-", "spp-r"),
            usbVendorIds = setOf(0x1504),
            protocol = PrinterProtocol.ESC_POS,
            preferredTransports = setOf(
                PrinterTransportType.BLUETOOTH_CLASSIC,
                PrinterTransportType.USB_OTG,
                PrinterTransportType.WIFI_NETWORK
            ),
            paperWidthMm = 80,
            printableWidthPx = 576,
            dpi = 203,
            supportsAutoCut = true,
            supportsStatusQuery = true,
            supportedCommands = listOf("ESC @", "GS v 0", "GS V"),
            bengaliMode = BengaliRenderingMode.BITMAP_RASTER,
            baseCompatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE,
            notesBn = "Bixolon ESC/POS মোডে বাংলা রাস্টার প্রিন্ট সমর্থন করে।"
        ),
        KnownPrinterSignature(
            brand = "TSC",
            modelPattern = "TE200 / TTP-244 / DA210",
            nameKeywords = listOf("tsc", "te200", "ttp-244", "da210"),
            usbVendorIds = setOf(0x1203),
            protocol = PrinterProtocol.TSPL,
            preferredTransports = setOf(
                PrinterTransportType.BLUETOOTH_CLASSIC,
                PrinterTransportType.USB_OTG,
                PrinterTransportType.WIFI_NETWORK
            ),
            paperWidthMm = 80,
            printableWidthPx = 576,
            dpi = 203,
            supportsLabelCommands = true,
            supportedCommands = listOf("SIZE", "GAP", "CLS", "BITMAP", "PRINT"),
            bengaliMode = BengaliRenderingMode.LABEL_BITMAP,
            baseCompatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE,
            notesBn = "TSPL লেবেল প্রিন্টার; বাংলা টেক্সট বিটম্যাপ হিসেবে প্রেরিত হবে।"
        ),
        KnownPrinterSignature(
            brand = "Zebra",
            modelPattern = "ZD420 / ZD220 / ZQ320",
            nameKeywords = listOf("zebra", "zd420", "zd220", "zq320", "gk420", "zt230"),
            usbVendorIds = setOf(0x0A5F),
            protocol = PrinterProtocol.ZPL,
            preferredTransports = setOf(
                PrinterTransportType.BLUETOOTH_CLASSIC,
                PrinterTransportType.USB_OTG,
                PrinterTransportType.WIFI_NETWORK
            ),
            paperWidthMm = 80,
            printableWidthPx = 576,
            dpi = 203,
            supportsLabelCommands = true,
            supportsStatusQuery = true,
            supportedCommands = listOf("^XA", "^FO", "^GFA", "^XZ"),
            bengaliMode = BengaliRenderingMode.LABEL_BITMAP,
            baseCompatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE,
            notesBn = "ZPL II প্রিন্টার; বাংলা ^GFA গ্রাফিক বিটম্যাপ হিসেবে রূপান্তরিত হয়।"
        ),
        KnownPrinterSignature(
            brand = "Honeywell / Datamax",
            modelPattern = "RP2 / RP4 / CPCL Mobile",
            nameKeywords = listOf("cpcl", "honeywell", "rp2", "rp4", "zq520", "il220"),
            protocol = PrinterProtocol.CPCL,
            preferredTransports = setOf(
                PrinterTransportType.BLUETOOTH_CLASSIC,
                PrinterTransportType.USB_OTG
            ),
            paperWidthMm = 80,
            printableWidthPx = 576,
            dpi = 203,
            supportsLabelCommands = true,
            supportedCommands = listOf("! 0 200 200", "EG", "PRINT"),
            bengaliMode = BengaliRenderingMode.LABEL_BITMAP,
            baseCompatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE,
            notesBn = "CPCL মোবাইল লেবেল প্রিন্টার; বাংলা EG গ্রাফিক ফরম্যাটে পাঠানো হবে।"
        ),
        KnownPrinterSignature(
            brand = "HP / Canon / Brother / Epson (A4)",
            modelPattern = "IPP / Mopria / Inkjet / Laser",
            nameKeywords = listOf("hp ", "canon", "brother", "laserjet", "deskjet", "ecotank", "mfc-", "dcp-", "ipp"),
            protocol = PrinterProtocol.IPP_PDF,
            preferredTransports = setOf(
                PrinterTransportType.ANDROID_SYSTEM_PRINT,
                PrinterTransportType.WIFI_NETWORK
            ),
            paperWidthMm = 210,
            printableWidthPx = 595,
            dpi = 300,
            supportsPdfNative = true,
            supportsStatusQuery = false,
            supportedCommands = listOf("Android PrintDocumentAdapter", "PDF"),
            bengaliMode = BengaliRenderingMode.ANDROID_PDF_VECTOR,
            baseCompatibility = CompatibilityLevel.SYSTEM_PRINT_SUPPORTED,
            notesBn = "Android সিস্টেম প্রিন্ট সার্ভিস বা Mopria এর মাধ্যমে A4 বাংলা PDF প্রিন্ট করুন।"
        )
    )

    val KNOWN_MANUFACTURER_PACKAGES: Map<String, String> = mapOf(
        "Epson iPrint" to "epson.print",
        "HP Smart" to "com.hp.printercontrol",
        "Brother iPrint&Scan" to "com.brother.mfc.brprint",
        "Canon PRINT" to "jp.co.canon.bsd.ad.pixmaprint",
        "Mopria Print Service" to "org.mopria.printplugin"
    )

    fun matchSignature(identity: PrinterIdentity): KnownPrinterSignature? {
        val lowerName = identity.rawName.lowercase()
        // 1. Exact USB Vendor ID match + keyword tie-breaker
        identity.usbVendorId?.let { vid ->
            val byVid = KNOWN_SIGNATURES.filter { vid in it.usbVendorIds }
            if (byVid.size == 1) return byVid.first()
            byVid.firstOrNull { sig -> sig.nameKeywords.any { lowerName.contains(it) } }?.let { return it }
            if (byVid.isNotEmpty()) return byVid.first()
        }
        // 2. Name keyword match
        return KNOWN_SIGNATURES.firstOrNull { sig ->
            sig.nameKeywords.any { keyword -> lowerName.contains(keyword) }
        }
    }
}
