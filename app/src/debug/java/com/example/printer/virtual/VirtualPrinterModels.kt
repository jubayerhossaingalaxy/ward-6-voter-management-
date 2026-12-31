package com.example.printer.virtual

import android.graphics.Bitmap
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType

/**
 * Debug-only data models for the deterministic Virtual Printer Environment.
 * Lives exclusively under app/src/debug/ and is absent from release builds.
 */
enum class VirtualPrinterStatus(val label: String) {
    IDLE("IDLE"),
    CONNECTING("CONNECTING"),
    READY("READY"),
    PRINTING("PRINTING"),
    PAUSED("PAUSED"),
    BUSY("BUSY"),
    OFFLINE("OFFLINE"),
    ERROR("ERROR"),
    DISCONNECTED("DISCONNECTED")
}

enum class FailureInjectionMode(val label: String, val category: String) {
    NONE("None (Normal)", "None"),
    OFFLINE("Printer Offline", "Connection"),
    BUSY("Printer Busy", "Connection"),
    CONNECTION_REFUSED("Connection Refused", "Connection"),
    CONNECTION_TIMEOUT("Connection Timeout", "Connection"),
    PERMISSION_DENIED("Permission Denied", "Connection"),
    PRINTER_NOT_FOUND("Printer Not Found", "Connection"),
    UNSUPPORTED_PROTOCOL("Unsupported Protocol", "Connection"),
    BT_ADAPTER_DISABLED("Bluetooth Adapter Disabled", "Connection"),
    USB_DETACHED("USB Device Detached", "Connection"),
    USB_NON_PRINTER_CLASS("USB Non-Printer Class", "Connection"),
    ZERO_BYTES_WRITTEN("Zero Bytes Written", "Transmission"),
    PARTIAL_WRITE("Partial Byte Write", "Transmission"),
    MID_TX_DISCONNECT("Mid-Transmission Disconnect", "Transmission"),
    CORRUPTED_PAYLOAD("Corrupted Payload Bytes", "Transmission"),
    JOB_INTERRUPTED("Job Interrupted / Cancelled", "Queue"),
    OVERSIZED_PAYLOAD("Oversized Payload Rejected", "Rendering")
}

data class FailureInjectionConfig(
    val mode: FailureInjectionMode = FailureInjectionMode.NONE,
    val partialWriteBytes: Int = 64,
    val latencyMs: Long = 0L,
    /** Number of consecutive attempts to fail (0 = fail every time while active). */
    val failAttemptCount: Int = 0
) {
    val isActive: Boolean get() = mode != FailureInjectionMode.NONE
}

data class ParsedCommand(
    val opcode: String,
    val name: String,
    val params: Map<String, String> = emptyMap(),
    val byteOffset: Int = 0,
    val rawLength: Int = 0,
    val supported: Boolean = true,
    val warning: String? = null
)

data class DecodedRasterImage(
    val widthPx: Int,
    val heightPx: Int,
    val widthBytes: Int,
    val packedBits: ByteArray,
    val bitmap: Bitmap? = null,
    val sourceCommand: String = ""
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedRasterImage) return false
        return widthPx == other.widthPx &&
            heightPx == other.heightPx &&
            widthBytes == other.widthBytes &&
            sourceCommand == other.sourceCommand &&
            packedBits.contentEquals(other.packedBits)
    }

    override fun hashCode(): Int {
        var result = widthPx
        result = 31 * result + heightPx
        result = 31 * result + widthBytes
        result = 31 * result + packedBits.contentHashCode()
        result = 31 * result + sourceCommand.hashCode()
        return result
    }
}

data class ParsedCommandStream(
    val protocol: PrinterProtocol,
    val commands: List<ParsedCommand>,
    val warnings: List<String> = emptyList(),
    val decodedRasters: List<DecodedRasterImage> = emptyList(),
    val textLines: List<String> = emptyList(),
    val barcodes: List<String> = emptyList(),
    val qrCodes: List<String> = emptyList(),
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val labelWidthMm: Int? = null,
    val labelHeightMm: Int? = null,
    val gapMm: Int? = null,
    val copies: Int = 1,
    val isValid: Boolean = true,
    val errorSummary: String? = null
) {
    val supportedCount: Int get() = commands.count { it.supported }
    val unsupportedCount: Int get() = commands.count { !it.supported }
}

data class RenderMetrics(
    val widthPx: Int,
    val heightPx: Int,
    val nonWhitePixels: Int,
    val totalPixels: Int,
    val inkCoveragePercent: Float,
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
    val clippedEdgeDetected: Boolean
)

data class PrintOutputCapture(
    val captureId: String,
    val jobId: String?,
    val printerId: String,
    val printerName: String,
    val transport: PrinterTransportType,
    val protocol: PrinterProtocol,
    val timestampMs: Long = System.currentTimeMillis(),
    val rawBytes: ByteArray,
    val expectedByteCount: Int = rawBytes.size,
    val sha256Hex: String,
    val hexPreview: String,
    val asciiPreview: String,
    val parsedStream: ParsedCommandStream,
    val previewBitmap: Bitmap? = null,
    val renderedTextSummary: String = "",
    val renderMetrics: RenderMetrics? = null,
    val paperWidthMm: Int = 58,
    val truncated: Boolean = false,
    val corrupted: Boolean = false,
    val notes: String = ""
) {
    val receivedByteCount: Int get() = rawBytes.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PrintOutputCapture) return false
        return captureId == other.captureId
    }

    override fun hashCode(): Int = captureId.hashCode()
}

data class VirtualConnectionLog(
    val timestampMs: Long = System.currentTimeMillis(),
    val level: String, // INFO, WARN, ERROR, TX, RX
    val source: String,
    val message: String
)

data class VirtualPrinterSession(
    val sessionId: String,
    val printerId: String,
    val startedAtMs: Long = System.currentTimeMillis(),
    val connectedAtMs: Long? = null,
    val disconnectedAtMs: Long? = null,
    val bytesReceived: Long = 0L,
    val packetsReceived: Int = 0,
    val jobsCompleted: Int = 0,
    val lastClientInfo: String? = null
)

data class VirtualPrinterDevice(
    val id: String,
    val displayName: String,
    val transport: PrinterTransportType,
    val protocol: PrinterProtocol,
    val deviceIdentifier: String,
    val paperWidthMm: Int,
    val dpi: Int = 203,
    val supportsAutoCut: Boolean = false,
    val supportsStatusQuery: Boolean = true,
    val usbVendorId: Int? = null,
    val usbProductId: Int? = null,
    val usbClass: Int? = 7, // 0x07 = USB Printer Class
    val port: Int? = null,
    val status: VirtualPrinterStatus = VirtualPrinterStatus.IDLE,
    val isConnected: Boolean = false,
    val failureConfig: FailureInjectionConfig = FailureInjectionConfig(),
    val totalJobsReceived: Int = 0,
    val totalBytesReceived: Long = 0L,
    val lastError: String? = null
)

data class VirtualPdfRecord(
    val recordId: String,
    val title: String,
    val fileName: String,
    val filePath: String?,
    val pageCount: Int,
    val pageSizeCode: String,
    val orientationCode: String,
    val copies: Int,
    val byteSize: Long,
    val sha256Hex: String?,
    val timestampMs: Long = System.currentTimeMillis()
)

data class VirtualPrinterTestResult(
    val scenarioId: String,
    val name: String,
    val status: String, // PASS, FAIL, PARTIAL, BLOCKED
    val details: String,
    val durationMs: Long,
    val captureId: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TcpServerStatus(
    val isRunning: Boolean = false,
    val host: String = "127.0.0.1",
    val port: Int = 0,
    val acceptedConnections: Int = 0,
    val activeConnections: Int = 0,
    val totalBytesReceived: Long = 0L,
    val lastError: String? = null
)

fun VirtualPrinterDevice.toDiscoveredPrinter(
    overrideHost: String? = null,
    overridePort: Int? = null
): DiscoveredPrinter {
    val host = overrideHost ?: if (transport == PrinterTransportType.WIFI_NETWORK) {
        deviceIdentifier.substringBefore(":")
    } else null
    val effectivePort = overridePort ?: port
    val resolvedId = if (host != null && effectivePort != null) "$host:$effectivePort" else deviceIdentifier
    val printablePx = when {
        paperWidthMm <= 58 -> 384
        paperWidthMm <= 80 -> 576
        paperWidthMm >= 200 -> 595
        else -> ((paperWidthMm * dpi) / 25.4f).toInt().coerceIn(240, 832)
    }
    val recommendedDriverId = when (protocol) {
        PrinterProtocol.ESC_POS, PrinterProtocol.RAW_JETDIRECT ->
            "driver_escpos_${transport.name.lowercase()}"
        PrinterProtocol.TSPL -> "driver_tspl"
        PrinterProtocol.ZPL -> "driver_zpl"
        PrinterProtocol.CPCL -> "driver_cpcl"
        else -> "driver_android_system_print"
    }
    val compat = if (protocol == PrinterProtocol.SYSTEM_PRINT_SERVICE || protocol == PrinterProtocol.IPP_PDF) {
        com.example.printer.domain.CompatibilityLevel.SYSTEM_PRINT_SUPPORTED
    } else {
        com.example.printer.domain.CompatibilityLevel.PROTOCOL_COMPATIBLE
    }
    val bengaliMode = when (protocol) {
        PrinterProtocol.TSPL, PrinterProtocol.ZPL, PrinterProtocol.CPCL ->
            com.example.printer.domain.BengaliRenderingMode.LABEL_BITMAP
        PrinterProtocol.SYSTEM_PRINT_SERVICE, PrinterProtocol.IPP_PDF ->
            com.example.printer.domain.BengaliRenderingMode.ANDROID_PDF_VECTOR
        else -> com.example.printer.domain.BengaliRenderingMode.BITMAP_RASTER
    }
    return DiscoveredPrinter(
        id = id,
        displayName = "[VIRTUAL] $displayName",
        deviceIdentifier = resolvedId,
        maskedIdentifier = com.example.printer.domain.PrinterIdentifierMasker.mask(
            host ?: resolvedId,
            transport
        ),
        transport = transport,
        identity = com.example.printer.domain.PrinterIdentity(
            rawName = displayName,
            manufacturer = "Virtual Lab",
            model = "${protocol.name}-${paperWidthMm}mm",
            usbVendorId = usbVendorId,
            usbProductId = usbProductId,
            hostAddress = host,
            port = effectivePort
        ),
        protocol = protocol,
        compatibility = compat,
        capabilities = com.example.printer.domain.PrinterCapabilities(
            paperWidthMm = paperWidthMm,
            printableWidthPx = printablePx,
            dpi = dpi,
            supportsMonochromeRaster = protocol != PrinterProtocol.SYSTEM_PRINT_SERVICE,
            supportsColor = false,
            supportsAutoCut = supportsAutoCut,
            supportsStatusQuery = supportsStatusQuery,
            supportsLabelCommands = protocol in setOf(PrinterProtocol.TSPL, PrinterProtocol.ZPL, PrinterProtocol.CPCL),
            supportsPdfNative = protocol == PrinterProtocol.SYSTEM_PRINT_SERVICE,
            bengaliRenderingMode = bengaliMode
        ),
        recommendedDriverId = recommendedDriverId,
        candidateDriverIds = listOf(recommendedDriverId, "driver_android_system_print"),
        isPairedOrSaved = true,
        physicalTestStatus = com.example.printer.domain.PhysicalTestStatus.NOT_PHYSICALLY_TESTED,
        notesBn = "ডিবাগ ভার্চুয়াল প্রিন্টার (ফিজিক্যাল হার্ডওয়্যার নয়)"
    )
}
