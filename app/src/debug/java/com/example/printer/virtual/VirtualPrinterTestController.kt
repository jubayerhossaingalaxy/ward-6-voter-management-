package com.example.printer.virtual

import android.content.Context
import com.example.core.database.WardDatabase
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrintJobState
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.engine.UniversalPrinterManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Debug-only controller connecting the VirtualPrinterRegistry, fake BT/USB transports,
 * and real LocalVirtualTcpPrinterServer directly into the REAL production UniversalPrinterManager.
 * Never replaces production encoders (ESC/POS, TSPL, ZPL, CPCL) or JobCoordinator with mocks!
 */
class VirtualPrinterTestController(
    context: Context,
    database: WardDatabase,
    retryDelayMs: Long = 50L
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val registry = VirtualPrinterRegistry()
    val btClassicTransport = VirtualBluetoothTransport(PrinterTransportType.BLUETOOTH_CLASSIC, registry)
    val bleTransport = VirtualBluetoothTransport(PrinterTransportType.BLUETOOTH_BLE, registry)
    val usbTransport = VirtualUsbTransport(registry)
    val tcpServer = LocalVirtualTcpPrinterServer(registry)

    /** Real production UniversalPrinterManager wired to loopback TCP + virtual BT/USB transports. */
    val printerManager = UniversalPrinterManager(
        context = appContext,
        database = database,
        allowLoopbackForTesting = true,
        customTransports = mapOf(
            PrinterTransportType.BLUETOOTH_CLASSIC to btClassicTransport,
            PrinterTransportType.BLUETOOTH_BLE to bleTransport,
            PrinterTransportType.USB_OTG to usbTransport
        ),
        retryDelayMs = retryDelayMs
    )

    val devices: StateFlow<List<VirtualPrinterDevice>> = registry.devices
    val captures: StateFlow<List<PrintOutputCapture>> = registry.captures
    val pdfRecords: StateFlow<List<VirtualPdfRecord>> = registry.pdfRecords
    val logs: StateFlow<List<VirtualConnectionLog>> = registry.logs
    val testResults: StateFlow<List<VirtualPrinterTestResult>> = registry.testResults
    val tcpStatus: StateFlow<TcpServerStatus> = tcpServer.status
    val jobQueue: StateFlow<List<PrintJob>> = printerManager.jobQueue
    val isQueuePaused: StateFlow<Boolean> = printerManager.isQueuePaused

    private val _selectedPrinterId = MutableStateFlow("vp_bt_escpos_58")
    val selectedPrinterId: StateFlow<String> = _selectedPrinterId.asStateFlow()

    private val _lastMessage = MutableStateFlow("Virtual Printer Lab ready (no physical hardware connected).")
    val lastMessage: StateFlow<String> = _lastMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun selectPrinter(printerId: String) {
        _selectedPrinterId.value = printerId
        registry.findDevice(printerId)?.let {
            _lastMessage.value = "Selected: ${it.displayName} (${it.protocol.name}, ${it.paperWidthMm}mm)"
        }
    }

    fun startTcpServer(): Result<Int> {
        val res = tcpServer.start(0)
        res.onSuccess { port ->
            _lastMessage.value = "Local virtual TCP server listening on 127.0.0.1:$port"
        }.onFailure { err ->
            _lastMessage.value = "TCP server start failed: ${err.message}"
        }
        return res
    }

    fun stopTcpServer() {
        scope.launch {
            tcpServer.stop()
            _lastMessage.value = "Local virtual TCP server stopped."
        }
    }

    fun addVirtualPrinter(
        name: String,
        transport: PrinterTransportType,
        protocol: PrinterProtocol,
        paperWidthMm: Int
    ) {
        val id = "vp_custom_${UUID.randomUUID().toString().take(6)}"
        val safeMm = paperWidthMm.coerceIn(48, 210)
        val identifier = when (transport) {
            PrinterTransportType.BLUETOOTH_CLASSIC, PrinterTransportType.BLUETOOTH_BLE ->
                "DE:AD:BE:EF:${(10..99).random()}:${(10..99).random()}"
            PrinterTransportType.USB_OTG -> "USB-VID04B8-PID${(1000..9999).random()}"
            PrinterTransportType.WIFI_NETWORK -> "127.0.0.1:${tcpServer.currentPort().takeIf { it > 0 } ?: 9100}"
            PrinterTransportType.ANDROID_SYSTEM_PRINT -> "virtual_pdf_$id"
        }
        val device = VirtualPrinterDevice(
            id = id,
            displayName = name.trim().ifBlank { "Custom Virtual ${protocol.name}" },
            transport = transport,
            protocol = protocol,
            deviceIdentifier = identifier,
            paperWidthMm = safeMm,
            supportsAutoCut = safeMm >= 80,
            port = if (transport == PrinterTransportType.WIFI_NETWORK) tcpServer.currentPort().takeIf { it > 0 } ?: 9100 else null
        )
        registry.addDevice(device)
        _selectedPrinterId.value = id
        _lastMessage.value = "Added virtual printer: ${device.displayName}"
    }

    fun removeSelectedPrinter() {
        val id = _selectedPrinterId.value
        registry.removeDevice(id)
        val next = registry.devices.value.firstOrNull()?.id.orEmpty()
        _selectedPrinterId.value = next
        _lastMessage.value = "Removed printer $id."
    }

    fun setFailureConfig(printerId: String, config: FailureInjectionConfig) {
        registry.setFailureConfig(printerId, config)
        _lastMessage.value = "Failure mode for $printerId: ${config.mode.label}"
    }

    fun connectSelected() {
        scope.launch {
            val device = currentDevice() ?: return@launch
            _isBusy.value = true
            val discovered = resolveDiscovered(device)
            val res = printerManager.connectPrinter(discovered)
            res.fold(
                onSuccess = { _lastMessage.value = "Connected: ${device.displayName}" },
                onFailure = { _lastMessage.value = "Connect failed: ${it.message}" }
            )
            _isBusy.value = false
        }
    }

    fun disconnectSelected() {
        scope.launch {
            printerManager.disconnect()
            _lastMessage.value = "Disconnected active printer."
        }
    }

    fun runTestPrint() {
        scope.launch {
            val device = currentDevice() ?: return@launch
            _isBusy.value = true
            val discovered = ensureConnectedIfTcp(device)
            val start = System.currentTimeMillis()
            val res = printerManager.runTestPrint(discovered)
            val ms = System.currentTimeMillis() - start
            if (device.transport == PrinterTransportType.WIFI_NETWORK) delay(450)
            registry.recordTestResult(
                VirtualPrinterTestResult(
                    scenarioId = "TEST_PRINT",
                    name = "Test Print (${device.protocol.name} ${device.paperWidthMm}mm)",
                    status = if (res.isSuccess) "PASS" else "FAIL",
                    details = res.data ?: res.diagnostic?.code?.name ?: "Unknown",
                    durationMs = ms,
                    captureId = registry.captures.value.firstOrNull()?.captureId
                )
            )
            _lastMessage.value = if (res.isSuccess) {
                "Test print sent to ${device.displayName} (${ms}ms)"
            } else {
                "Test print failed: ${res.diagnostic?.code?.name} — ${res.diagnostic?.detail}"
            }
            _isBusy.value = false
        }
    }

    fun printSampleBengaliDocument() = submitCustomSample(
        title = "৬ নং ওয়ার্ড ভোটার তথ্য স্লিপ",
        body = "নির্মাতা: মোঃ শাকিল\nযুক্তাক্ষর: ক্ষ ত্র জ্ঞ শ্র ন্ত্র স্ত্র ক্ত ম্ব\nকার ও ফলা: প্রিন্ট, ক্রেতা, স্বাক্ষর, বিদ্যালয়\nবাংলা সংখ্যা: ০১২৩৪৫৬৭৮৯\nEnglish: Ward 6 Office — No. 102",
        type = PrintDocumentType.MIXED_BN_EN,
        tag = "BN_DOC"
    )

    fun printSampleReceipt() = submitCustomSample(
        title = "রসিদ — ৬ নং ওয়ার্ড",
        body = "তারিখ: ৩১/১২/২০২৬\nক্রমিক: ০১২৩\nধরন: প্রশাসনিক স্লিপ\nমোট রেকর্ড: ১৫\nধন্যবাদ!",
        type = PrintDocumentType.ADMIN_REPORT,
        tag = "RECEIPT"
    )

    fun printSampleLabel() = submitCustomSample(
        title = "WARD-6 LABEL #01",
        body = "এলাকা: উত্তর পাড়া\nক্রমিক: ১০৫\nWard 6 — 0123456789",
        type = PrintDocumentType.MIXED_BN_EN,
        tag = "LABEL"
    )

    fun printPdfWorkflow() {
        scope.launch {
            val start = System.currentTimeMillis()
            val samplePdf = File(appContext.cacheDir, "virtual_printer_sample.pdf")
            val payload = "%PDF-1.4\n1 0 obj << /Type /Catalog >> endobj\n%%EOF\n".toByteArray(Charsets.US_ASCII)
            if (!samplePdf.exists()) samplePdf.writeBytes(payload)
            val input = PrintDocumentInput(
                id = "vpdf_${UUID.randomUUID().toString().take(6)}",
                title = "৬ নং ওয়ার্ড PDF প্রিন্ট পরীক্ষা",
                type = PrintDocumentType.PDF,
                localFilePath = samplePdf.absolutePath,
                preferredPaperWidthMm = 210
            )
            val job = printerManager.submitJob(input = input, printer = null, savePdfOnly = true)
            registry.recordPdfWorkflow(
                VirtualPdfRecord(
                    recordId = job.jobId,
                    title = input.title,
                    fileName = samplePdf.name,
                    filePath = samplePdf.absolutePath,
                    pageCount = job.pageCount.coerceAtLeast(1),
                    pageSizeCode = "A4",
                    orientationCode = "PORTRAIT",
                    copies = 1,
                    byteSize = samplePdf.length(),
                    sha256Hex = VirtualPrinterOutputRenderer.sha256Hex(samplePdf.readBytes())
                )
            )
            registry.recordTestResult(
                VirtualPrinterTestResult(
                    scenarioId = "PDF_WORKFLOW",
                    name = "Virtual PDF Workflow (A4)",
                    status = if (job.state == PrintJobState.FALLBACK_OPENED || job.state == PrintJobState.COMPLETED) "PASS" else "FAIL",
                    details = "State=${job.state.name}, pages=${job.pageCount} (on-device PrintManager dialog UNVERIFIED)",
                    durationMs = System.currentTimeMillis() - start
                )
            )
            _lastMessage.value = "PDF workflow captured: ${job.state.name} (${samplePdf.length()} bytes)"
        }
    }

    private fun submitCustomSample(title: String, body: String, type: PrintDocumentType, tag: String) {
        scope.launch {
            val device = currentDevice() ?: return@launch
            _isBusy.value = true
            val discovered = ensureConnectedIfTcp(device)
            val start = System.currentTimeMillis()
            val input = PrintDocumentInput(
                id = "${tag.lowercase()}_${UUID.randomUUID().toString().take(6)}",
                title = title,
                type = type,
                textContent = body,
                preferredPaperWidthMm = device.paperWidthMm
            )
            val job = printerManager.submitJob(input = input, printer = discovered)
            if (device.transport == PrinterTransportType.WIFI_NETWORK) delay(450)
            registry.recordTestResult(
                VirtualPrinterTestResult(
                    scenarioId = tag,
                    name = "$tag (${device.protocol.name} ${device.paperWidthMm}mm)",
                    status = if (job.state == PrintJobState.COMPLETED || job.state == PrintJobState.FALLBACK_OPENED) "PASS" else "FAIL",
                    details = "${job.state.name}: ${job.messageBn}",
                    durationMs = System.currentTimeMillis() - start,
                    captureId = registry.captures.value.firstOrNull()?.captureId
                )
            )
            _lastMessage.value = "Job ${job.state.name}: ${job.documentTitle}"
            _isBusy.value = false
        }
    }

    fun pauseQueue() {
        printerManager.pauseQueue()
        registry.log("WARN", "Queue", "Print queue PAUSED.")
        _lastMessage.value = "Print queue paused."
    }

    fun resumeQueue() {
        printerManager.resumeQueue()
        registry.log("INFO", "Queue", "Print queue RESUMED.")
        _lastMessage.value = "Print queue resumed."
    }

    fun cancelLatestActiveJob() {
        scope.launch {
            val active = jobQueue.value.firstOrNull {
                it.state in setOf(PrintJobState.QUEUED, PrintJobState.RENDERING, PrintJobState.CONNECTING, PrintJobState.PRINTING, PrintJobState.RETRY_PENDING)
            }
            if (active != null) {
                printerManager.cancelJob(active.jobId)
                _lastMessage.value = "Cancelled job ${active.jobId}"
            } else {
                _lastMessage.value = "No active job to cancel."
            }
        }
    }

    fun retryLatestFailedJob() {
        scope.launch {
            val failed = jobQueue.value.firstOrNull { it.state == PrintJobState.FAILED }
            if (failed != null) {
                _isBusy.value = true
                val retried = printerManager.retryJob(failed.jobId)
                _lastMessage.value = if (retried != null) "Retried job → ${retried.state.name}" else "No retry spec available for ${failed.jobId}"
                _isBusy.value = false
            } else {
                _lastMessage.value = "No failed job in queue."
            }
        }
    }

    fun clearOutputs() {
        registry.clearOutputs()
        printerManager.clearCompletedJobs()
        _lastMessage.value = "Cleared captured outputs and completed jobs."
    }

    private fun currentDevice(): VirtualPrinterDevice? =
        registry.findDevice(_selectedPrinterId.value) ?: registry.devices.value.firstOrNull()

    private fun resolveDiscovered(device: VirtualPrinterDevice): DiscoveredPrinter {
        return if (device.transport == PrinterTransportType.WIFI_NETWORK) {
            val port = tcpServer.currentPort().takeIf { it > 0 } ?: device.port ?: 9100
            tcpServer.simulatedProtocol = device.protocol
            device.toDiscoveredPrinter(overrideHost = "127.0.0.1", overridePort = port)
        } else {
            device.toDiscoveredPrinter()
        }
    }

    private suspend fun ensureConnectedIfTcp(device: VirtualPrinterDevice): DiscoveredPrinter {
        if (device.transport == PrinterTransportType.WIFI_NETWORK && !tcpServer.status.value.isRunning) {
            tcpServer.start(0)
        }
        val discovered = resolveDiscovered(device)
        if (device.transport != PrinterTransportType.ANDROID_SYSTEM_PRINT) {
            printerManager.connectPrinter(discovered)
        }
        return discovered
    }

    fun dispose() {
        scope.launch {
            tcpServer.stop()
            scope.cancel()
        }
    }
}
