package com.example.printer.domain

/**
 * Computes conservative capability profile and honesty-first compatibility level.
 */
object PrinterCapabilityDetector {

    fun detect(
        identity: PrinterIdentity,
        transport: PrinterTransportType,
        protocol: PrinterProtocol,
        savedProfile: VerifiedPrinterProfile? = null
    ): Pair<PrinterCapabilities, CompatibilityLevel> {
        if (savedProfile != null && savedProfile.verificationStatus == CompatibilityLevel.FULLY_VERIFIED) {
            return PrinterCapabilities(
                paperWidthMm = savedProfile.paperWidthMm,
                printableWidthPx = savedProfile.printableWidthPx,
                dpi = savedProfile.dpi,
                supportsMonochromeRaster = savedProfile.supportsImageRaster,
                supportsPdfNative = savedProfile.protocol == PrinterProtocol.IPP_PDF ||
                    savedProfile.protocol == PrinterProtocol.SYSTEM_PRINT_SERVICE,
                supportsLabelCommands = savedProfile.protocol in setOf(
                    PrinterProtocol.TSPL, PrinterProtocol.ZPL, PrinterProtocol.CPCL
                ),
                supportedCommands = savedProfile.supportedCommands,
                bengaliRenderingMode = savedProfile.bengaliRenderingMode
            ) to CompatibilityLevel.FULLY_VERIFIED
        }

        val sig = PrinterCompatibilityDatabase.matchSignature(identity)
        if (sig != null && protocol != PrinterProtocol.UNKNOWN) {
            val caps = PrinterCapabilities(
                paperWidthMm = sig.paperWidthMm,
                printableWidthPx = sig.printableWidthPx,
                dpi = sig.dpi,
                supportsMonochromeRaster = !sig.supportsPdfNative,
                supportsColor = sig.supportsPdfNative,
                supportsAutoCut = sig.supportsAutoCut,
                supportsStatusQuery = sig.supportsStatusQuery,
                supportsLabelCommands = sig.supportsLabelCommands,
                supportsPdfNative = sig.supportsPdfNative,
                supportedCommands = sig.supportedCommands,
                bengaliRenderingMode = sig.bengaliMode
            )
            return caps to sig.baseCompatibility
        }

        return when (protocol) {
            PrinterProtocol.SYSTEM_PRINT_SERVICE, PrinterProtocol.IPP_PDF -> {
                PrinterCapabilities(
                    paperWidthMm = 210,
                    printableWidthPx = 595,
                    dpi = 300,
                    supportsMonochromeRaster = false,
                    supportsColor = true,
                    supportsPdfNative = true,
                    supportedCommands = listOf("Android PrintDocumentAdapter", "PDF"),
                    bengaliRenderingMode = BengaliRenderingMode.ANDROID_PDF_VECTOR
                ) to CompatibilityLevel.SYSTEM_PRINT_SUPPORTED
            }
            PrinterProtocol.ESC_POS -> {
                val is80 = identity.rawName.contains("80")
                PrinterCapabilities(
                    paperWidthMm = if (is80) 80 else 58,
                    printableWidthPx = if (is80) 576 else 384,
                    dpi = 203,
                    supportsMonochromeRaster = true,
                    supportedCommands = listOf("ESC @", "GS v 0"),
                    bengaliRenderingMode = BengaliRenderingMode.BITMAP_RASTER
                ) to if (transport == PrinterTransportType.BLUETOOTH_BLE) {
                    CompatibilityLevel.PARTIALLY_SUPPORTED
                } else {
                    CompatibilityLevel.PROTOCOL_COMPATIBLE
                }
            }
            PrinterProtocol.TSPL, PrinterProtocol.ZPL, PrinterProtocol.CPCL -> {
                PrinterCapabilities(
                    paperWidthMm = 80,
                    printableWidthPx = 576,
                    dpi = 203,
                    supportsMonochromeRaster = true,
                    supportsLabelCommands = true,
                    bengaliRenderingMode = BengaliRenderingMode.LABEL_BITMAP
                ) to CompatibilityLevel.PROTOCOL_COMPATIBLE
            }
            PrinterProtocol.RAW_JETDIRECT -> {
                PrinterCapabilities(
                    paperWidthMm = 80,
                    printableWidthPx = 576,
                    dpi = 203,
                    supportsMonochromeRaster = true,
                    bengaliRenderingMode = BengaliRenderingMode.BITMAP_RASTER
                ) to CompatibilityLevel.MANUAL_CONFIGURATION_REQUIRED
            }
            PrinterProtocol.MANUFACTURER_SDK -> {
                PrinterCapabilities(
                    paperWidthMm = 210,
                    printableWidthPx = 595,
                    dpi = 300,
                    supportsPdfNative = true,
                    bengaliRenderingMode = BengaliRenderingMode.ANDROID_PDF_VECTOR
                ) to CompatibilityLevel.MANUFACTURER_DRIVER_REQUIRED
            }
            PrinterProtocol.UNKNOWN -> {
                val isAudio = listOf("headphone", "speaker", "audio", "buds", "airpods", "watch")
                    .any { identity.rawName.lowercase().contains(it) }
                PrinterCapabilities(
                    paperWidthMm = 58,
                    printableWidthPx = 384,
                    dpi = 203,
                    supportsMonochromeRaster = false,
                    bengaliRenderingMode = BengaliRenderingMode.ANDROID_PDF_VECTOR
                ) to if (isAudio) CompatibilityLevel.UNSUPPORTED else CompatibilityLevel.UNKNOWN
            }
        }
    }
}
