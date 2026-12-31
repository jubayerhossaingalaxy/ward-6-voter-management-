package com.example.printer.driver

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrinterCapabilities
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.renderer.MonochromeRaster
import com.example.printer.renderer.RenderedPrintPayload
import com.example.printer.renderer.UniversalPrintRenderer
import com.example.printer.transport.PrintTransportManager
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Shared bitmap label driver implementation for TSPL, ZPL, and CPCL printers.
 */
abstract class BaseLabelPrinterDriver(
    private val transportManager: PrintTransportManager,
    protected val renderer: UniversalPrintRenderer,
    final override val protocol: PrinterProtocol,
    final override val driverId: String,
    final override val driverNameBn: String
) : PrinterDriver {

    override val driverVersion: String = "1.0.0"

    protected abstract fun encodeLabelPayload(rasters: List<MonochromeRaster>, paperWidthMm: Int): ByteArray

    override fun supportsDevice(printer: DiscoveredPrinter): Boolean =
        printer.protocol == protocol && printer.transport != PrinterTransportType.ANDROID_SYSTEM_PRINT

    override suspend fun inspectCapabilities(printer: DiscoveredPrinter): PrinterCapabilities =
        printer.capabilities

    override suspend fun connect(printer: DiscoveredPrinter): DriverOperationResult<Unit> {
        val res = transportManager.get(printer.transport).connect(printer)
        return if (res.isSuccess) DriverOperationResult(data = Unit, messageBn = "লেবেল প্রিন্টার সংযুক্ত।")
        else DriverOperationResult(diagnostic = res.diagnostic)
    }

    override suspend fun disconnect() = transportManager.disconnectAll()

    override suspend fun testPrint(printer: DiscoveredPrinter): DriverOperationResult<String> {
        val input = PrintDocumentInput(
            id = "label_test",
            title = "৬ নং ওয়ার্ড লেবেল টেস্ট",
            type = PrintDocumentType.MIXED_BN_EN,
            textContent = "নির্মাতা: মোঃ শাকিল\nপ্রোটোকল: ${protocol.labelBn}\nবাংলা সংখ্যা: ০১২৩৪৫৬৭৮৯"
        )
        val rendered = renderDocument(input, printer.capabilities)
        if (!rendered.isSuccess || rendered.data == null) return DriverOperationResult(diagnostic = rendered.diagnostic)
        return submitPrintJob(printer, rendered.data, input)
    }

    override suspend fun renderDocument(
        input: PrintDocumentInput,
        capabilities: PrinterCapabilities
    ): DriverOperationResult<RenderedPrintPayload> {
        return renderer.renderForThermal(input, capabilities).fold(
            onSuccess = { DriverOperationResult(data = it) },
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
            encodeLabelPayload(payload.rasterPages, printer.capabilities.paperWidthMm)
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
        val copies = input.copies.coerceIn(1, 5)
        val transport = transportManager.get(printer.transport)
        repeat(copies) { idx ->
            val res = transport.write(bytes)
            if (!res.isSuccess) {
                val diag = res.diagnostic ?: PrinterDiagnostic(TroubleshootCode.INCOMPLETE_TRANSMISSION)
                return DriverOperationResult(
                    diagnostic = if (idx > 0) {
                        diag.copy(
                            code = TroubleshootCode.PARTIAL_PRINT,
                            detail = "লেবেল কপি $idx / $copies সম্পন্ন হওয়ার পর ব্যর্থ: ${diag.detail}"
                        )
                    } else diag
                )
            }
        }
        return DriverOperationResult(
            data = "লেবেল ডেটা প্রেরিত (${bytes.size} বাইট, $copies কপি)",
            messageBn = "লেবেল প্রিন্ট ডেটা পাঠানো হয়েছে ($copies কপি)।"
        )
    }

    override suspend fun cancelPrintJob(jobId: String): DriverOperationResult<Unit> {
        transportManager.all().forEach { it.cancel() }
        return DriverOperationResult(data = Unit)
    }

    override suspend fun recoverConnection(printer: DiscoveredPrinter): DriverOperationResult<Unit> {
        val res = transportManager.get(printer.transport).recover(printer)
        return if (res.isSuccess) DriverOperationResult(data = Unit)
        else DriverOperationResult(diagnostic = res.diagnostic)
    }
}

class TsplDriver(tm: PrintTransportManager, r: UniversalPrintRenderer) : BaseLabelPrinterDriver(
    tm, r, PrinterProtocol.TSPL, "driver_tspl", "TSPL লেবেল বিটম্যাপ ড্রাইভার"
) {
    override fun encodeLabelPayload(rasters: List<MonochromeRaster>, paperWidthMm: Int): ByteArray =
        renderer.encodeTsplBitmap(rasters, paperWidthMm)
}

class ZplDriver(tm: PrintTransportManager, r: UniversalPrintRenderer) : BaseLabelPrinterDriver(
    tm, r, PrinterProtocol.ZPL, "driver_zpl", "ZPL II (^GFA) লেবেল ড্রাইভার"
) {
    override fun encodeLabelPayload(rasters: List<MonochromeRaster>, paperWidthMm: Int): ByteArray =
        renderer.encodeZplGraphic(rasters)
}

class CpclDriver(tm: PrintTransportManager, r: UniversalPrintRenderer) : BaseLabelPrinterDriver(
    tm, r, PrinterProtocol.CPCL, "driver_cpcl", "CPCL (EG) মোবাইল লেবেল ড্রাইভার"
) {
    override fun encodeLabelPayload(rasters: List<MonochromeRaster>, paperWidthMm: Int): ByteArray =
        renderer.encodeCpclGraphic(rasters)
}

class AndroidSystemPrintDriver(
    private val context: Context,
    private val renderer: UniversalPrintRenderer
) : PrinterDriver {
    override val driverId: String = "driver_android_system_print"
    override val driverNameBn: String = "Android সিস্টেম প্রিন্ট সার্ভিস (A4 PDF)"
    override val driverVersion: String = "1.0.0"
    override val protocol: PrinterProtocol = PrinterProtocol.SYSTEM_PRINT_SERVICE

    override fun supportsDevice(printer: DiscoveredPrinter): Boolean =
        printer.transport == PrinterTransportType.ANDROID_SYSTEM_PRINT ||
            printer.protocol == PrinterProtocol.IPP_PDF ||
            printer.protocol == PrinterProtocol.SYSTEM_PRINT_SERVICE

    override suspend fun inspectCapabilities(printer: DiscoveredPrinter): PrinterCapabilities =
        printer.capabilities

    override suspend fun connect(printer: DiscoveredPrinter): DriverOperationResult<Unit> =
        DriverOperationResult(data = Unit, messageBn = "Android প্রিন্ট ডায়ালগ প্রস্তুত (সরাসরি সকেট সংযোগ নয়)।")

    override suspend fun disconnect() = Unit

    override suspend fun testPrint(printer: DiscoveredPrinter): DriverOperationResult<String> =
        DriverOperationResult(data = "সিস্টেম প্রিন্ট ডায়ালগের মাধ্যমে টেস্ট PDF প্রিন্ট করুন।")

    override suspend fun renderDocument(
        input: PrintDocumentInput,
        capabilities: PrinterCapabilities
    ): DriverOperationResult<RenderedPrintPayload> {
        return renderer.renderToA4Pdf(input).fold(
            onSuccess = { DriverOperationResult(data = it, messageBn = "A4 বাংলা PDF প্রস্তুত।") },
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
        val file = payload.pdfFile ?: return DriverOperationResult(
            diagnostic = PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE, "PDF ফাইল তৈরি হয়নি।")
        )
        val host = activityContext ?: return DriverOperationResult(
            diagnostic = PrinterDiagnostic(TroubleshootCode.UNKNOWN_PRINT_RESULT, "PDF সংরক্ষিত হয়েছে: ${file.name}")
        )
        val printManager = host.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return DriverOperationResult(diagnostic = PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND))
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                try {
                    FileInputStream(file).use { ins ->
                        FileOutputStream(destination.fileDescriptor).use { outs -> ins.copyTo(outs) }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(
            input.title,
            adapter,
            PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
        )
        return DriverOperationResult(
            data = "সিস্টেম প্রিন্ট ডায়ালগ খোলা হয়েছে।",
            messageBn = "Android প্রিন্ট স্পুলার খোলা হয়েছে (কাগজের প্রিন্ট নিশ্চিত করতে ডায়ালগ সম্পন্ন করুন)।"
        )
    }

    override suspend fun cancelPrintJob(jobId: String): DriverOperationResult<Unit> =
        DriverOperationResult(data = Unit)

    override suspend fun recoverConnection(printer: DiscoveredPrinter): DriverOperationResult<Unit> =
        DriverOperationResult(data = Unit)
}

class ManufacturerShareDriver(
    private val context: Context,
    private val renderer: UniversalPrintRenderer
) : PrinterDriver {
    override val driverId: String = "driver_manufacturer_share"
    override val driverNameBn: String = "নির্মাতার প্রিন্ট অ্যাপ (নিরাপদ শেয়ার)"
    override val driverVersion: String = "1.0.0"
    override val protocol: PrinterProtocol = PrinterProtocol.MANUFACTURER_SDK

    override fun supportsDevice(printer: DiscoveredPrinter): Boolean =
        printer.protocol == PrinterProtocol.MANUFACTURER_SDK && printer.identity.packageName != null

    override suspend fun inspectCapabilities(printer: DiscoveredPrinter): PrinterCapabilities =
        printer.capabilities

    override suspend fun connect(printer: DiscoveredPrinter): DriverOperationResult<Unit> =
        DriverOperationResult(data = Unit, messageBn = "নির্মাতার অ্যাপে শেয়ার করার জন্য প্রস্তুত।")

    override suspend fun disconnect() = Unit

    override suspend fun testPrint(printer: DiscoveredPrinter): DriverOperationResult<String> =
        DriverOperationResult(data = "শেয়ার অ্যাপে PDF খুলে টেস্ট প্রিন্ট করুন।")

    override suspend fun renderDocument(
        input: PrintDocumentInput,
        capabilities: PrinterCapabilities
    ): DriverOperationResult<RenderedPrintPayload> {
        return renderer.renderToA4Pdf(input).fold(
            onSuccess = { DriverOperationResult(data = it) },
            onFailure = { DriverOperationResult(diagnostic = PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE, it.message.orEmpty())) }
        )
    }

    override suspend fun submitPrintJob(
        printer: DiscoveredPrinter,
        payload: RenderedPrintPayload,
        input: PrintDocumentInput,
        activityContext: Context?
    ): DriverOperationResult<String> {
        if (!input.isUserConfirmedExternalShare) {
            return DriverOperationResult(
                diagnostic = PrinterDiagnostic(
                    TroubleshootCode.PERMISSION_DENIED,
                    "বাইরের প্রিন্ট অ্যাপে নথি পাঠাতে ব্যবহারকারীর স্পষ্ট সম্মতি প্রয়োজন।"
                )
            )
        }
        val pkg = printer.identity.packageName
        if (pkg == null || pkg !in com.example.printer.domain.PrinterCompatibilityDatabase.KNOWN_MANUFACTURER_PACKAGES.values) {
            return DriverOperationResult(
                diagnostic = PrinterDiagnostic(
                    TroubleshootCode.UNSUPPORTED_PROTOCOL,
                    "অজানা বা অননুমোদিত নির্মাতার অ্যাপে নথি শেয়ার করা যাবে না।"
                )
            )
        }
        val file = payload.pdfFile ?: return DriverOperationResult(
            diagnostic = PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE)
        )
        val targetContext = activityContext ?: context
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage(pkg)
            if (activityContext == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { targetContext.startActivity(Intent.createChooser(intent, "নির্মাতার প্রিন্ট অ্যাপ নির্বাচন করুন")) }
            .onFailure {
                return DriverOperationResult(
                    diagnostic = PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, it.message.orEmpty())
                )
            }
        return DriverOperationResult(data = "নির্মাতার প্রিন্ট অ্যাপে পাঠানো হয়েছে।")
    }

    override suspend fun cancelPrintJob(jobId: String): DriverOperationResult<Unit> =
        DriverOperationResult(data = Unit)

    override suspend fun recoverConnection(printer: DiscoveredPrinter): DriverOperationResult<Unit> =
        DriverOperationResult(data = Unit)
}
