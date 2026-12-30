package com.example.printer.driver

import android.content.Context
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrinterCapabilities
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterProtocol
import com.example.printer.renderer.RenderedPrintPayload

data class DriverOperationResult<T>(
    val data: T? = null,
    val diagnostic: PrinterDiagnostic? = null,
    val messageBn: String = ""
) {
    val isSuccess: Boolean get() = diagnostic == null
}

/**
 * Capability-based PrinterDriver plugin contract (all 9 required methods).
 */
interface PrinterDriver {
    val driverId: String
    val driverNameBn: String
    val driverVersion: String
    val protocol: PrinterProtocol

    fun supportsDevice(printer: DiscoveredPrinter): Boolean
    suspend fun inspectCapabilities(printer: DiscoveredPrinter): PrinterCapabilities
    suspend fun connect(printer: DiscoveredPrinter): DriverOperationResult<Unit>
    suspend fun disconnect()
    suspend fun testPrint(printer: DiscoveredPrinter): DriverOperationResult<String>
    suspend fun renderDocument(
        input: PrintDocumentInput,
        capabilities: PrinterCapabilities
    ): DriverOperationResult<RenderedPrintPayload>
    suspend fun submitPrintJob(
        printer: DiscoveredPrinter,
        payload: RenderedPrintPayload,
        input: PrintDocumentInput,
        activityContext: Context? = null
    ): DriverOperationResult<String>
    suspend fun cancelPrintJob(jobId: String): DriverOperationResult<Unit>
    suspend fun recoverConnection(printer: DiscoveredPrinter): DriverOperationResult<Unit>
}
