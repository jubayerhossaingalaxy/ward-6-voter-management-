package com.example.printer.domain

import android.net.Uri

enum class PrinterTransportType(val labelBn: String) {
    BLUETOOTH_CLASSIC("Bluetooth Classic"),
    BLUETOOTH_BLE("Bluetooth LE"),
    USB_OTG("USB OTG"),
    WIFI_NETWORK("Wi-Fi নেটওয়ার্ক"),
    ANDROID_SYSTEM_PRINT("Android সিস্টেম প্রিন্ট")
}

enum class PrinterProtocol(val labelBn: String) {
    ESC_POS("ESC/POS"),
    TSPL("TSPL লেবেল"),
    ZPL("ZPL লেবেল"),
    CPCL("CPCL লেবেল"),
    IPP_PDF("IPP / PDF"),
    RAW_JETDIRECT("Raw TCP (9100)"),
    SYSTEM_PRINT_SERVICE("Android Print Service"),
    MANUFACTURER_SDK("নির্মাতার SDK / অ্যাপ"),
    UNKNOWN("অশনাক্তকৃত")
}

/**
 * Exactly 8 honesty-first compatibility statuses required by spec.
 */
enum class CompatibilityLevel(val labelBn: String, val explanationBn: String) {
    FULLY_VERIFIED(
        "সম্পূর্ণ যাচাইকৃত",
        "যাচাইকৃত ট্রান্সপোর্ট, প্রোটোকল এবং সফল টেস্ট প্রিন্টসহ সংরক্ষিত।"
    ),
    PROTOCOL_COMPATIBLE(
        "প্রোটোকল সামঞ্জস্যপূর্ণ",
        "পরিচিত প্রোটোকল/সার্ভিস আইডি শনাক্ত হয়েছে; ব্যবহারের আগে টেস্ট প্রিন্ট করুন।"
    ),
    PARTIALLY_SUPPORTED(
        "আংশিক সমর্থিত",
        "বেসিক প্রিন্টিং সম্ভব, তবে কিছু ফিচার (কাটার/স্ট্যাটাস/রিসোলিউশন) সীমিত হতে পারে।"
    ),
    SYSTEM_PRINT_SUPPORTED(
        "সিস্টেম প্রিন্ট সমর্থিত",
        "Android সিস্টেম প্রিন্ট সার্ভিস বা IPP এর মাধ্যমে প্রিন্ট করা যাবে।"
    ),
    MANUFACTURER_DRIVER_REQUIRED(
        "নির্মাতার ড্রাইভার প্রয়োজন",
        "এই প্রিন্টারে নির্মাতার নিজস্ব প্রিন্ট অ্যাপ বা SDK প্রয়োজন।"
    ),
    MANUAL_CONFIGURATION_REQUIRED(
        "ম্যানুয়াল সেটিং প্রয়োজন",
        "স্বয়ংক্রিয় শনাক্তকরণ অসম্পূর্ণ; Advanced Settings থেকে প্রোফাইল নির্বাচন করুন।"
    ),
    UNSUPPORTED(
        "অসমর্থিত",
        "এই ডিভাইসের জন্য কোনো যাচাইকৃত ট্রান্সপোর্ট বা নিরাপদ প্রোটোকল পাওয়া যায়নি।"
    ),
    UNKNOWN(
        "অজানা",
        "অজানা প্রিন্টার; নিরাপদ থাকতে কোনো কমান্ড পাঠানো হবে না।"
    )
}

enum class BengaliRenderingMode(val labelBn: String) {
    BITMAP_RASTER("বাংলা বিটম্যাপ রাস্টার (ESC/POS)"),
    LABEL_BITMAP("লেবেল বিটম্যাপ (TSPL/ZPL/CPCL)"),
    ANDROID_PDF_VECTOR("Android PDF ও Hind Siliguri ফন্ট"),
    PLAIN_ASCII_ONLY("শুধু ASCII (বাংলা ইমেজ রূপান্তর প্রয়োজন)")
}

enum class PrintDocumentType(val labelBn: String) {
    PDF("PDF নথি"),
    PNG("PNG ছবি"),
    JPEG("JPEG ছবি"),
    WEBP("WebP ছবি"),
    PLAIN_TEXT("সাধারণ টেক্সট"),
    BENGALI_TEXT("বাংলা টেক্সট"),
    MIXED_BN_EN("বাংলা-ইংরেজি মিশ্র টেক্সট"),
    ADMIN_REPORT("প্রশাসনিক রিপোর্ট")
}

enum class PrintJobState(val labelBn: String) {
    QUEUED("কিউতে আছে"),
    RENDERING("রেন্ডার হচ্ছে"),
    CONNECTING("সংযোগ হচ্ছে"),
    PRINTING("প্রিন্ট হচ্ছে"),
    COMPLETED("সম্পন্ন"),
    FALLBACK_OPENED("বিকল্প প্রিন্ট মাধ্যমে খোলা"),
    RETRY_PENDING("পুনঃচেষ্টার অপেক্ষায়"),
    CANCELLED("বাতিল"),
    FAILED("ব্যর্থ")
}

enum class FallbackRoute(val priority: Int, val labelBn: String, val descriptionBn: String) {
    ANDROID_SYSTEM_PRINT(
        1,
        "Android সিস্টেম প্রিন্ট সার্ভিস",
        "ইনস্টল থাকা Mopria / নির্মাতার সিস্টেম প্রিন্ট সার্ভিস ব্যবহার করুন।"
    ),
    MANUFACTURER_SHARE_APP(
        2,
        "নির্মাতার প্রিন্ট অ্যাপ (শেয়ার)",
        "নিরাপদ FileProvider এর মাধ্যমে সমর্থিত নির্মাতা অ্যাপে PDF পাঠান।"
    ),
    VERIFIED_DIRECT_DRIVER(
        3,
        "যাচাইকৃত ডাইরেক্ট ড্রাইভার",
        "যাচাইকৃত ESC/POS, TSPL, ZPL বা CPCL ড্রাইভার দিয়ে সরাসরি প্রিন্ট।"
    ),
    MANUAL_PROFILE_SELECTION(
        4,
        "ম্যানুয়াল প্রিন্টার প্রোফাইল",
        "কাগজের মাপ ও প্রোটোকল ম্যানুয়ালি বেছে পুনরায় চেষ্টা করুন।"
    ),
    SAVE_AS_PDF(
        5,
        "PDF হিসেবে সংরক্ষণ",
        "প্রিন্টার না থাকলেও স্থানীয়ভাবে A4 PDF তৈরি করে সংরক্ষণ করুন।"
    )
}

/**
 * Exactly 14 diagnostic/troubleshooting codes required by spec.
 */
enum class TroubleshootCode(
    val titleBn: String,
    val explanationBn: String,
    val recoveryActionBn: String
) {
    BLUETOOTH_DISABLED(
        "Bluetooth বন্ধ আছে",
        "Bluetooth প্রিন্টার খুঁজতে ফোনের Bluetooth চালু থাকা প্রয়োজন।",
        "ফোনের সেটিংস থেকে Bluetooth চালু করে পুনরায় অনুসন্ধান করুন।"
    ),
    PERMISSION_DENIED(
        "অনুমতি পাওয়া যায়নি",
        "প্রিন্টার খুঁজতে বা যুক্ত হতে প্রয়োজনীয় Android অনুমতি দেওয়া হয়নি।",
        "অনুমতি প্রদান করুন বা অ্যাপ সেটিংস থেকে Bluetooth অনুমতি সক্রিয় করুন।"
    ),
    PRINTER_NOT_FOUND(
        "প্রিন্টার পাওয়া যায়নি",
        "নির্বাচিত মাধ্যমে কোনো সমর্থিত প্রিন্টার শনাক্ত হয়নি।",
        "প্রিন্টারের পাওয়ার চালু ও পেয়ারিং/USB/Wi-Fi সংযোগ নিশ্চিত করুন।"
    ),
    UNSUPPORTED_PROTOCOL(
        "অসমর্থিত প্রোটোকল",
        "অজানা প্রোটোকলে কোনো ঝুঁকিপূর্ণ কমান্ড পাঠানো হয়নি।",
        "Android সিস্টেম প্রিন্ট বা PDF সংরক্ষণ বিকল্প ব্যবহার করুন।"
    ),
    WRONG_DRIVER(
        "অসামঞ্জস্যপূর্ণ ড্রাইভার",
        "নির্বাচিত ড্রাইভার এই প্রিন্টারের সক্ষমতার সাথে মিলছে না।",
        "ড্রাইভার নির্বাচন স্ক্রিন থেকে যাচাইকৃত বিকল্প ড্রাইভার বেছে নিন।"
    ),
    CONNECTION_TIMEOUT(
        "সংযোগের সময় শেষ",
        "প্রিন্টার থেকে নির্ধারিত সময়ের মধ্যে সাড়া পাওয়া যায়নি।",
        "প্রিন্টার কাছাকাছি রাখুন, অন্য ফোনের সংযোগ বিচ্ছিন্ন করে পুনরায় চেষ্টা করুন।"
    ),
    DEVICE_BUSY(
        "প্রিন্টার ব্যস্ত",
        "প্রিন্টারটি বর্তমানে অন্য একটি কাজ বা সংযোগে ব্যস্ত আছে।",
        "কয়েক সেকেন্ড অপেক্ষা করে প্রিন্ট কিউ থেকে পুনরায় পাঠান।"
    ),
    OUT_OF_PAPER(
        "কাগজ শেষ",
        "প্রিন্টারের স্ট্যাটাস রেসপন্স অনুযায়ী কাগজ অনুপস্থিত।",
        "নতুন রোল/কাগজ লাগিয়ে কভার বন্ধ করে পুনরায় প্রিন্ট করুন।"
    ),
    PRINTER_DISCONNECTED(
        "প্রিন্টার বিচ্ছিন্ন",
        "প্রিন্ট চলার সময় সংযোগ বিচ্ছিন্ন হয়ে গেছে।",
        "সংযোগ পুনঃস্থাপন করুন; পুনরায় সংযুক্ত হলে আবার চেষ্টা করুন।"
    ),
    UNSUPPORTED_IMAGE(
        "অসমর্থিত ছবির ফরম্যাট",
        "এই প্রিন্টার বা ড্রাইভার নির্বাচিত ছবির মোড সমর্থন করে না।",
        "মনোক্রোম রাস্টার বা PDF হিসেবে সংরক্ষণ বিকল্প ব্যবহার করুন।"
    ),
    UNSUPPORTED_PAPER_SIZE(
        "অসমর্থিত কাগজের মাপ",
        "নির্বাচিত কাগজের প্রস্থ এই প্রিন্টারের সীমার বাইরে।",
        "58mm, 80mm অথবা A4 নির্বাচন করুন।"
    ),
    INCOMPLETE_TRANSMISSION(
        "অসম্পূর্ণ ডেটা প্রেরণ",
        "সব বাইট প্রিন্টারে পৌঁছানোর আগেই ট্রান্সমিশন থেমে গেছে।",
        "কাছাকাছি এনে বা USB সংযোগ দিয়ে পুনরায় প্রিন্ট করুন।"
    ),
    PARTIAL_PRINT(
        "আংশিক প্রিন্ট হয়েছে",
        "নথির কিছু অংশ প্রিন্ট হওয়ার পর ত্রুটি ঘটেছে।",
        "প্রিন্ট আউটপুট পরীক্ষা করে বাকি অংশ পুনরায় পাঠান।"
    ),
    UNKNOWN_PRINT_RESULT(
        "প্রিন্ট ফলাফল অজানা",
        "এই প্রিন্টার দ্বিমুখী স্ট্যাটাস রিপোর্ট করে না; তাই ফলাফল নিশ্চিত করা যায়নি।",
        "প্রিন্টারের কাগজ হাতে পরীক্ষা করুন (মিথ্যা সফলতা দেখানো হয়নি)।"
    )
}

enum class PhysicalTestStatus(val labelBn: String) {
    NOT_PHYSICALLY_TESTED("শারীরিক পরীক্ষা হয়নি"),
    LAB_VERIFIED_REAL_HARDWARE("ফিজিক্যাল ডিভাইসে যাচাইকৃত")
}

data class PrinterCapabilities(
    val paperWidthMm: Int = 58,
    val printableWidthPx: Int = 384,
    val dpi: Int = 203,
    val supportsMonochromeRaster: Boolean = true,
    val supportsColor: Boolean = false,
    val supportsAutoCut: Boolean = false,
    val supportsStatusQuery: Boolean = false,
    val supportsLabelCommands: Boolean = false,
    val supportsPdfNative: Boolean = false,
    val supportedCommands: List<String> = emptyList(),
    val bengaliRenderingMode: BengaliRenderingMode = BengaliRenderingMode.BITMAP_RASTER
)

data class PrinterIdentity(
    val rawName: String,
    val manufacturer: String? = null,
    val model: String? = null,
    val usbVendorId: Int? = null,
    val usbProductId: Int? = null,
    val serviceUuids: List<String> = emptyList(),
    val hostAddress: String? = null,
    val port: Int? = null,
    val macPrefix: String? = null,
    val packageName: String? = null
)

data class DiscoveredPrinter(
    val id: String,
    val displayName: String,
    val deviceIdentifier: String,
    val maskedIdentifier: String,
    val transport: PrinterTransportType,
    val identity: PrinterIdentity,
    val protocol: PrinterProtocol = PrinterProtocol.UNKNOWN,
    val compatibility: CompatibilityLevel = CompatibilityLevel.UNKNOWN,
    val capabilities: PrinterCapabilities = PrinterCapabilities(),
    val recommendedDriverId: String? = null,
    val candidateDriverIds: List<String> = emptyList(),
    val isPairedOrSaved: Boolean = false,
    val physicalTestStatus: PhysicalTestStatus = PhysicalTestStatus.NOT_PHYSICALLY_TESTED,
    val notesBn: String = ""
)

data class VerifiedPrinterProfile(
    val id: Long = 0,
    val displayName: String,
    val brand: String,
    val model: String,
    val deviceIdentifier: String,
    val maskedIdentifier: String,
    val transport: PrinterTransportType,
    val protocol: PrinterProtocol,
    val driverId: String,
    val driverVersion: String,
    val paperWidthMm: Int,
    val printableWidthPx: Int,
    val dpi: Int,
    val supportedCommands: List<String>,
    val supportsImageRaster: Boolean,
    val bengaliRenderingMode: BengaliRenderingMode,
    val verificationStatus: CompatibilityLevel,
    val isDefault: Boolean = false,
    val lastSuccessfulTestAt: Long? = null
)

data class PrintDocumentInput(
    val id: String,
    val title: String,
    val type: PrintDocumentType,
    val textContent: String = "",
    val uri: Uri? = null,
    val localFilePath: String? = null,
    val copies: Int = 1,
    val preferredPaperWidthMm: Int? = null,
    val isUserConfirmedExternalShare: Boolean = false
)

data class PrintJob(
    val jobId: String,
    val documentTitle: String,
    val documentType: PrintDocumentType,
    val printerId: String?,
    val printerName: String,
    val transport: PrinterTransportType?,
    val protocol: PrinterProtocol,
    val driverId: String,
    val routeUsed: FallbackRoute,
    val state: PrintJobState,
    val pageCount: Int = 0,
    val progressPercent: Int = 0,
    val diagnostic: PrinterDiagnostic? = null,
    val messageBn: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class PrinterDiagnostic(
    val code: TroubleshootCode,
    val detail: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class DriverSelectionResult(
    val driverId: String,
    val protocol: PrinterProtocol,
    val compatibility: CompatibilityLevel,
    val candidates: List<String>,
    val explanationBn: String
)

object PrinterIdentifierMasker {
    fun mask(rawIdentifier: String, transport: PrinterTransportType): String {
        val clean = rawIdentifier.trim()
        if (clean.isEmpty()) return "অজানা"
        return when (transport) {
            PrinterTransportType.BLUETOOTH_CLASSIC,
            PrinterTransportType.BLUETOOTH_BLE -> {
                val parts = clean.split(":")
                if (parts.size == 6) {
                    "${parts[0]}:${parts[1]}:**:**:${parts[4]}:${parts[5]}"
                } else {
                    "BT-***-${clean.takeLast(4)}"
                }
            }
            PrinterTransportType.WIFI_NETWORK -> {
                val lastDot = clean.lastIndexOf('.')
                if (lastDot > 0) "LAN-***.${clean.substring(lastDot + 1)}" else "NET-${clean.takeLast(4)}"
            }
            PrinterTransportType.USB_OTG -> "USB-${clean.takeLast(8)}"
            PrinterTransportType.ANDROID_SYSTEM_PRINT -> "SYS-PRINT"
        }
    }
}
