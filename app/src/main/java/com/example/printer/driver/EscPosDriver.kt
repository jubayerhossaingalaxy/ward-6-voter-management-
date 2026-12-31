package com.example.printer.driver

import android.content.Context
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrinterCapabilities
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.renderer.RenderedPrintPayload
import com.example.printer.renderer.UniversalPrintRenderer
import com.example.printer.transport.PrintTransportManager

/**
 * Verified ESC/POS driver supporting Classic SPP, verified BLE, USB OTG, and TCP 9100.
 * Always renders Bengali text into 1-bit monochrome GS v 0 raster graphics.
 */
class EscPosDriver(
    private val transportManager: PrintTransportManager,
    private val renderer: UniversalPrintRenderer,
    private val supportedTransport: PrinterTransportType
) : PrinterDriver {

    override val driverId: String = "driver_escpos_${supportedTransport.name.lowercase()}"
    override val driverNameBn: String = "ESC/POS রাস্টার (${supportedTransport.labelBn})"
    override val driverVersion: String = "1.0.0"
    override val protocol: PrinterProtocol = PrinterProtocol.ESC_POS

    override fun supportsDevice(printer: DiscoveredPrinter): Boolean {
        val protoOk = printer.protocol == PrinterProtocol.ESC_POS ||
            (supportedTransport == PrinterTransportType.WIFI_NETWORK && printer.protocol == PrinterProtocol.RAW_JETDIRECT)
        return printer.transport == supportedTransport && protoOk
    }

    override suspend fun inspectCapabilities(printer: DiscoveredPrinter): PrinterCapabilities =
        printer.capabilities

    override suspend fun connect(printer: DiscoveredPrinter): DriverOperationResult<Unit> {
        val res = transportManager.get(supportedTransport).connect(printer)
        return if (res.isSuccess) {
            DriverOperationResult(data = Unit, messageBn = "${printer.displayName} এর সাথে সংযোগ সফল।")
        } else {
            DriverOperationResult(diagnostic = res.diagnostic)
        }
    }

    override suspend fun disconnect() {
        transportManager.get(supportedTransport).disconnect()
    }

    override suspend fun testPrint(printer: DiscoveredPrinter): DriverOperationResult<String> {
        val sampleInput = PrintDocumentInput(
            id = "test_print",
            title = "৬ নং ওয়ার্ড টেস্ট প্রিন্ট",
            type = PrintDocumentType.MIXED_BN_EN,
            textContent = "নির্মাতা: মোঃ শাকিল\nযুক্তাক্ষর পরীক্ষা: ক্ষ ত্র জ্ঞ শ্র ন্ত্র স্ত্র\nকার ও ফলা: প্রিন্ট, ক্রেতা, স্বাক্ষর\nবাংলা সংখ্যা: ০১২৩৪৫৬৭৮৯\nMixed: Ward 6 — 123 ABC\nড্রাইভার: ESC/POS Raster (${printer.capabilities.paperWidthMm}mm)"
        )
        val rendered = renderDocument(sampleInput, printer.capabilities)
        if (!rendered.isSuccess || rendered.data == null) {
            return DriverOperationResult(diagnostic = rendered.diagnostic)
        }
        return submitPrintJob(printer, rendered.data, sampleInput)
    }

    override suspend fun renderDocument(
        input: PrintDocumentInput,
        capabilities: PrinterCapabilities
    ): DriverOperationResult<RenderedPrintPayload> {
        return renderer.renderForThermal(input, capabilities).fold(
            onSuccess = { DriverOperationResult(data = it, messageBn = "${it.pageCount}টি পৃষ্ঠা রাস্টারে রূপান্তরিত।") },
            onFailure = {
                DriverOperationResult(
                    diagnostic = PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE, it.message.orEmpty())
                )
            }
        )
    }

    override suspend fun submitPrintJob(
        printer: DiscoveredPrinter,
        payload: RenderedPrintPayload,
        input: PrintDocumentInput,
        activityContext: Context?
    ): DriverOperationResult<String> {
        val bytes = runCatching {
            renderer.encodeEscPosRaster(payload.rasterPages, autoCut = printer.capabilities.supportsAutoCut)
        }.getOrElse {
            return DriverOperationResult(
                diagnostic = PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE, it.message.orEmpty())
            )
        }
        com.example.printer.renderer.PrinterProtocolValidator.validate(protocol, bytes).onFailure {
            return DriverOperationResult(
                diagnostic = PrinterDiagnostic(TroubleshootCode.WRONG_DRIVER, it.message.orEmpty())
            )
        }
        val transport = transportManager.get(supportedTransport)
        val copies = input.copies.coerceIn(1, 5)
        repeat(copies) { copyIdx ->
            val writeRes = transport.write(bytes)
            if (!writeRes.isSuccess) {
                val diag = writeRes.diagnostic ?: PrinterDiagnostic(TroubleshootCode.INCOMPLETE_TRANSMISSION)
                return DriverOperationResult(
                    diagnostic = if (copyIdx > 0) {
                        diag.copy(
                            code = TroubleshootCode.PARTIAL_PRINT,
                            detail = "কপি $copyIdx / $copies সম্পন্ন হওয়ার পর ব্যর্থ: ${diag.detail}"
                        )
                    } else diag
                )
            }
        }
        val statusMsg = if (!printer.capabilities.supportsStatusQuery) {
            "ডেটা প্রেরিত হয়েছে (${bytes.size} বাইট, $copies কপি)। এই প্রিন্টার স্ট্যাটাস রিপোর্ট করে না — অনুগ্রহ করে প্রিন্ট আউটপুট পরীক্ষা করুন।"
        } else {
            "সফলভাবে প্রিন্ট ডেটা প্রেরিত (${bytes.size} বাইট, $copies কপি)।"
        }
        return DriverOperationResult(data = statusMsg, messageBn = statusMsg)
    }

    override suspend fun cancelPrintJob(jobId: String): DriverOperationResult<Unit> {
        transportManager.get(supportedTransport).cancel()
        return DriverOperationResult(data = Unit, messageBn = "প্রিন্ট কাজ বাতিল করা হয়েছে।")
    }

    override suspend fun recoverConnection(printer: DiscoveredPrinter): DriverOperationResult<Unit> {
        val res = transportManager.get(supportedTransport).recover(printer)
        return if (res.isSuccess) {
            DriverOperationResult(data = Unit, messageBn = "পুনঃসংযোগ সফল হয়েছে।")
        } else {
            DriverOperationResult(diagnostic = res.diagnostic)
        }
    }
}
