package com.example.printer.virtual

import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.transport.PrintTransport
import com.example.printer.transport.PrinterPermissions
import com.example.printer.transport.TransportConnectionState
import com.example.printer.transport.TransportResult
import com.example.printer.transport.TransportStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tracks lifecycle status transitions for all virtual printers.
 */
class VirtualPrinterStatusMonitor {
    private val _statuses = MutableStateFlow<Map<String, VirtualPrinterStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, VirtualPrinterStatus>> = _statuses.asStateFlow()

    fun update(printerId: String, status: VirtualPrinterStatus) {
        _statuses.update { it + (printerId to status) }
    }

    fun get(printerId: String): VirtualPrinterStatus =
        _statuses.value[printerId] ?: VirtualPrinterStatus.IDLE
}

/**
 * Deterministic Virtual Printer Registry (debug-only).
 * Stores virtual devices, active sessions, captured print outputs, PDF workflow records,
 * and connection/protocol logs.
 */
class VirtualPrinterRegistry(
    val statusMonitor: VirtualPrinterStatusMonitor = VirtualPrinterStatusMonitor()
) {
    private val _devices = MutableStateFlow<List<VirtualPrinterDevice>>(defaultDevices())
    val devices: StateFlow<List<VirtualPrinterDevice>> = _devices.asStateFlow()

    private val _captures = MutableStateFlow<List<PrintOutputCapture>>(emptyList())
    val captures: StateFlow<List<PrintOutputCapture>> = _captures.asStateFlow()

    private val _pdfRecords = MutableStateFlow<List<VirtualPdfRecord>>(emptyList())
    val pdfRecords: StateFlow<List<VirtualPdfRecord>> = _pdfRecords.asStateFlow()

    private val _logs = MutableStateFlow<List<VirtualConnectionLog>>(emptyList())
    val logs: StateFlow<List<VirtualConnectionLog>> = _logs.asStateFlow()

    private val _sessions = MutableStateFlow<List<VirtualPrinterSession>>(emptyList())
    val sessions: StateFlow<List<VirtualPrinterSession>> = _sessions.asStateFlow()

    private val _testResults = MutableStateFlow<List<VirtualPrinterTestResult>>(emptyList())
    val testResults: StateFlow<List<VirtualPrinterTestResult>> = _testResults.asStateFlow()

    private val failureCounters = ConcurrentHashMap<String, AtomicInteger>()

    fun log(level: String, source: String, message: String) {
        val entry = VirtualConnectionLog(level = level, source = source, message = message)
        _logs.update { (listOf(entry) + it).take(250) }
    }

    fun addDevice(device: VirtualPrinterDevice) {
        _devices.update { list -> (list + device).distinctBy { it.id } }
        statusMonitor.update(device.id, device.status)
        log("INFO", "Registry", "Added virtual printer: ${device.displayName} (${device.transport}/${device.protocol})")
    }

    fun removeDevice(printerId: String) {
        val removed = _devices.value.firstOrNull { it.id == printerId }
        _devices.update { it.filterNot { d -> d.id == printerId } }
        failureCounters.remove(printerId)
        if (removed != null) {
            log("INFO", "Registry", "Removed virtual printer: ${removed.displayName}")
        }
    }

    fun findDevice(printerId: String): VirtualPrinterDevice? =
        _devices.value.firstOrNull { it.id == printerId }

    fun findByIdentifier(deviceIdentifier: String, transport: PrinterTransportType): VirtualPrinterDevice? =
        _devices.value.firstOrNull { it.transport == transport && it.deviceIdentifier == deviceIdentifier }

    fun updateDevice(printerId: String, transform: (VirtualPrinterDevice) -> VirtualPrinterDevice) {
        _devices.update { list ->
            list.map { d ->
                if (d.id == printerId) {
                    val updated = transform(d)
                    statusMonitor.update(printerId, updated.status)
                    updated
                } else d
            }
        }
    }

    fun setFailureConfig(printerId: String, config: FailureInjectionConfig) {
        failureCounters[printerId] = AtomicInteger(0)
        updateDevice(printerId) { it.copy(failureConfig = config) }
        log(
            if (config.isActive) "WARN" else "INFO",
            "FailureInjection",
            "Printer $printerId failure mode set to ${config.mode.name} (attempts=${config.failAttemptCount})"
        )
    }

    /**
     * Evaluates whether a configured failure should fire on this attempt.
     * Supports transient recovery simulation when failAttemptCount > 0.
     */
    fun shouldInjectFailure(printerId: String): FailureInjectionConfig? {
        val device = findDevice(printerId) ?: return null
        val cfg = device.failureConfig
        if (!cfg.isActive) return null
        if (cfg.failAttemptCount <= 0) return cfg
        val count = failureCounters.getOrPut(printerId) { AtomicInteger(0) }.incrementAndGet()
        return if (count <= cfg.failAttemptCount) cfg else null
    }

    fun startSession(printerId: String, clientInfo: String? = null): VirtualPrinterSession {
        val s = VirtualPrinterSession(
            sessionId = "vs_${UUID.randomUUID().toString().take(8)}",
            printerId = printerId,
            connectedAtMs = System.currentTimeMillis(),
            lastClientInfo = clientInfo
        )
        _sessions.update { (listOf(s) + it).take(100) }
        return s
    }

    fun updateSession(sessionId: String, bytesDelta: Long, jobDone: Boolean = false) {
        _sessions.update { list ->
            list.map { s ->
                if (s.sessionId == sessionId) s.copy(
                    bytesReceived = s.bytesReceived + bytesDelta,
                    packetsReceived = s.packetsReceived + 1,
                    jobsCompleted = s.jobsCompleted + if (jobDone) 1 else 0
                ) else s
            }
        }
    }

    fun closeSession(sessionId: String) {
        _sessions.update { list ->
            list.map { s ->
                if (s.sessionId == sessionId) s.copy(disconnectedAtMs = System.currentTimeMillis()) else s
            }
        }
    }

    fun recordCapture(
        printer: VirtualPrinterDevice,
        rawBytes: ByteArray,
        expectedByteCount: Int = rawBytes.size,
        jobId: String? = null,
        corrupted: Boolean = false,
        notes: String = "",
        decodeBitmaps: Boolean = true
    ): PrintOutputCapture {
        val stream = VirtualProtocolParserRouter.parse(printer.protocol, rawBytes, decodeBitmaps)
        val previewBmp = if (decodeBitmaps) {
            VirtualPrinterOutputRenderer.buildCompositePreviewBitmap(stream, printer.paperWidthMm, printer.displayName)
        } else null
        val metrics = previewBmp?.let { VirtualPrinterOutputRenderer.computeMetrics(it) }
        val truncated = rawBytes.size < expectedByteCount
        val summary = VirtualPrinterOutputRenderer.buildTextSummary(stream, rawBytes.size, printer.paperWidthMm)
        val capture = PrintOutputCapture(
            captureId = "cap_${UUID.randomUUID().toString().take(8)}",
            jobId = jobId,
            printerId = printer.id,
            printerName = printer.displayName,
            transport = printer.transport,
            protocol = printer.protocol,
            rawBytes = rawBytes.copyOf(),
            expectedByteCount = expectedByteCount,
            sha256Hex = VirtualPrinterOutputRenderer.sha256Hex(rawBytes),
            hexPreview = VirtualPrinterOutputRenderer.formatHexDump(rawBytes),
            asciiPreview = VirtualPrinterOutputRenderer.formatAsciiPreview(rawBytes),
            parsedStream = stream,
            previewBitmap = previewBmp,
            renderedTextSummary = summary,
            renderMetrics = metrics,
            paperWidthMm = printer.paperWidthMm,
            truncated = truncated,
            corrupted = corrupted,
            notes = notes
        )
        _captures.update { (listOf(capture) + it).take(50) }
        updateDevice(printer.id) {
            it.copy(
                totalJobsReceived = it.totalJobsReceived + 1,
                totalBytesReceived = it.totalBytesReceived + rawBytes.size
            )
        }
        log(
            if (truncated || corrupted || !stream.isValid) "WARN" else "RX",
            printer.displayName,
            "Captured ${rawBytes.size}/$expectedByteCount bytes (${printer.protocol.name}, cmds=${stream.commands.size}, valid=${stream.isValid}, sha=${capture.sha256Hex.take(10)})"
        )
        return capture
    }

    fun recordPdfWorkflow(record: VirtualPdfRecord) {
        _pdfRecords.update { (listOf(record) + it).take(30) }
        log("INFO", "VirtualPDF", "Captured PDF workflow: ${record.fileName} (${record.pageSizeCode} ${record.orientationCode}, ${record.pageCount}p, ${record.byteSize}B)")
    }

    fun recordTestResult(result: VirtualPrinterTestResult) {
        _testResults.update { (listOf(result) + it).take(50) }
    }

    fun clearOutputs() {
        _captures.value = emptyList()
        _pdfRecords.value = emptyList()
        _logs.value = emptyList()
        _testResults.value = emptyList()
        log("INFO", "Registry", "Cleared captured virtual outputs and logs.")
    }

    companion object {
        fun defaultDevices(): List<VirtualPrinterDevice> = listOf(
            VirtualPrinterDevice(
                id = "vp_bt_escpos_58",
                displayName = "Virtual Thermal 58mm (BT)",
                transport = PrinterTransportType.BLUETOOTH_CLASSIC,
                protocol = PrinterProtocol.ESC_POS,
                deviceIdentifier = "00:11:22:33:44:58",
                paperWidthMm = 58,
                supportsAutoCut = false,
                supportsStatusQuery = false
            ),
            VirtualPrinterDevice(
                id = "vp_bt_escpos_80",
                displayName = "Virtual Thermal 80mm (BT)",
                transport = PrinterTransportType.BLUETOOTH_CLASSIC,
                protocol = PrinterProtocol.ESC_POS,
                deviceIdentifier = "00:11:22:33:44:80",
                paperWidthMm = 80,
                supportsAutoCut = true,
                supportsStatusQuery = true
            ),
            VirtualPrinterDevice(
                id = "vp_ble_escpos_58",
                displayName = "Virtual BLE Pocket 58mm",
                transport = PrinterTransportType.BLUETOOTH_BLE,
                protocol = PrinterProtocol.ESC_POS,
                deviceIdentifier = "AA:BB:CC:DD:EE:58",
                paperWidthMm = 58,
                supportsAutoCut = false,
                supportsStatusQuery = false
            ),
            VirtualPrinterDevice(
                id = "vp_usb_escpos_80",
                displayName = "Virtual USB OTG 80mm",
                transport = PrinterTransportType.USB_OTG,
                protocol = PrinterProtocol.ESC_POS,
                deviceIdentifier = "USB-VID04B8-PID0202",
                paperWidthMm = 80,
                supportsAutoCut = true,
                supportsStatusQuery = true,
                usbVendorId = 0x04B8,
                usbProductId = 0x0202,
                usbClass = 0x07
            ),
            VirtualPrinterDevice(
                id = "vp_tcp_escpos_80",
                displayName = "Virtual LAN TCP 80mm",
                transport = PrinterTransportType.WIFI_NETWORK,
                protocol = PrinterProtocol.ESC_POS,
                deviceIdentifier = "127.0.0.1:9100",
                paperWidthMm = 80,
                supportsAutoCut = true,
                supportsStatusQuery = false,
                port = 9100
            ),
            VirtualPrinterDevice(
                id = "vp_tspl_label_100",
                displayName = "Virtual TSPL Label 100mm",
                transport = PrinterTransportType.BLUETOOTH_CLASSIC,
                protocol = PrinterProtocol.TSPL,
                deviceIdentifier = "00:11:22:33:77:01",
                paperWidthMm = 100,
                supportsAutoCut = false,
                supportsStatusQuery = false
            ),
            VirtualPrinterDevice(
                id = "vp_zpl_label_100",
                displayName = "Virtual ZPL II Label 100mm",
                transport = PrinterTransportType.WIFI_NETWORK,
                protocol = PrinterProtocol.ZPL,
                deviceIdentifier = "127.0.0.1:9101",
                paperWidthMm = 100,
                supportsAutoCut = false,
                supportsStatusQuery = false,
                port = 9101
            ),
            VirtualPrinterDevice(
                id = "vp_cpcl_label_58",
                displayName = "Virtual CPCL Mobile 58mm",
                transport = PrinterTransportType.BLUETOOTH_CLASSIC,
                protocol = PrinterProtocol.CPCL,
                deviceIdentifier = "00:11:22:33:88:01",
                paperWidthMm = 58,
                supportsAutoCut = false,
                supportsStatusQuery = false
            ),
            VirtualPrinterDevice(
                id = "vp_system_pdf",
                displayName = "Virtual System Print (PDF)",
                transport = PrinterTransportType.ANDROID_SYSTEM_PRINT,
                protocol = PrinterProtocol.SYSTEM_PRINT_SERVICE,
                deviceIdentifier = "virtual_system_pdf",
                paperWidthMm = 210,
                supportsAutoCut = false,
                supportsStatusQuery = true
            )
        )
    }
}

/**
 * Virtual Bluetooth Transport (supports both Classic SPP and BLE GATT test scenarios).
 */
class VirtualBluetoothTransport(
    override val transportType: PrinterTransportType,
    private val registry: VirtualPrinterRegistry,
    var adapterAvailable: Boolean = true,
    var adapterEnabled: Boolean = true,
    var permissionGranted: Boolean = true,
    private val bleMtuPayloadBytes: Int = 244
) : PrintTransport {

    private val mutex = Mutex()
    private val cancelled = AtomicBoolean(false)
    @Volatile private var activeDeviceId: String? = null
    @Volatile private var activeSessionId: String? = null
    @Volatile private var state: TransportConnectionState = TransportConnectionState.DISCONNECTED

    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> {
        if (!adapterAvailable) {
            return TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "Bluetooth adapter unavailable (virtual)."))
        }
        if (!adapterEnabled) {
            return TransportResult.fail(PrinterDiagnostic(TroubleshootCode.BLUETOOTH_DISABLED, "Bluetooth adapter disabled (virtual)."))
        }
        if (!permissionGranted) {
            return TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED, "Bluetooth permission denied (virtual)."))
        }
        val list = registry.devices.value
            .filter { it.transport == transportType }
            .map { it.toDiscoveredPrinter() }
        registry.log("INFO", "VirtualBT($transportType)", "Discovered ${list.size} virtual Bluetooth device(s).")
        return TransportResult.ok(list)
    }

    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> = mutex.withLock {
        cancelled.set(false)
        if (!adapterAvailable) return@withLock failConn(printer.id, TroubleshootCode.PRINTER_NOT_FOUND, "BT adapter unavailable")
        if (!adapterEnabled) return@withLock failConn(printer.id, TroubleshootCode.BLUETOOTH_DISABLED, "BT adapter disabled")
        if (!permissionGranted) return@withLock failConn(printer.id, TroubleshootCode.PERMISSION_DENIED, "BT permission denied")

        val device = registry.findDevice(printer.id)
            ?: registry.findByIdentifier(printer.deviceIdentifier, transportType)
            ?: return@withLock failConn(printer.id, TroubleshootCode.PRINTER_NOT_FOUND, "Virtual BT device not found")

        val injected = registry.shouldInjectFailure(device.id)
        if (injected != null && injected.latencyMs > 0) delay(injected.latencyMs.coerceAtMost(5_000L))
        if (cancelled.get()) return@withLock failConn(device.id, TroubleshootCode.PRINTER_DISCONNECTED, "Cancelled")

        when (injected?.mode) {
            FailureInjectionMode.BT_ADAPTER_DISABLED -> return@withLock failConn(device.id, TroubleshootCode.BLUETOOTH_DISABLED, "Injected BT disabled")
            FailureInjectionMode.PERMISSION_DENIED -> return@withLock failConn(device.id, TroubleshootCode.PERMISSION_DENIED, "Injected permission denied")
            FailureInjectionMode.OFFLINE,
            FailureInjectionMode.CONNECTION_REFUSED -> return@withLock failConn(device.id, TroubleshootCode.PRINTER_NOT_FOUND, "Injected ${injected.mode.label}")
            FailureInjectionMode.BUSY -> return@withLock failConn(device.id, TroubleshootCode.DEVICE_BUSY, "Injected busy")
            FailureInjectionMode.CONNECTION_TIMEOUT -> return@withLock failConn(device.id, TroubleshootCode.CONNECTION_TIMEOUT, "Injected timeout")
            FailureInjectionMode.PRINTER_NOT_FOUND -> return@withLock failConn(device.id, TroubleshootCode.PRINTER_NOT_FOUND, "Injected not found")
            FailureInjectionMode.UNSUPPORTED_PROTOCOL -> return@withLock failConn(device.id, TroubleshootCode.UNSUPPORTED_PROTOCOL, "Injected unsupported protocol")
            else -> Unit
        }

        activeDeviceId = device.id
        activeSessionId = registry.startSession(device.id, transportType.name).sessionId
        state = TransportConnectionState.CONNECTED
        registry.updateDevice(device.id) { it.copy(isConnected = true, status = VirtualPrinterStatus.READY, lastError = null) }
        registry.log("INFO", "VirtualBT", "Connected to ${device.displayName} (${device.deviceIdentifier})")
        TransportResult.ok(Unit)
    }

    override suspend fun disconnect() = mutex.withLock {
        activeSessionId?.let { registry.closeSession(it) }
        activeDeviceId?.let { id ->
            registry.updateDevice(id) { it.copy(isConnected = false, status = VirtualPrinterStatus.DISCONNECTED) }
            registry.log("INFO", "VirtualBT", "Disconnected from $id")
        }
        activeDeviceId = null
        activeSessionId = null
        state = TransportConnectionState.DISCONNECTED
    }

    override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> = mutex.withLock {
        if (data.isEmpty()) return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.INCOMPLETE_TRANSMISSION, "Empty payload"))
        if (data.size > PrinterPermissions.MAX_PRINT_PAYLOAD_BYTES) {
            return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE, "Payload exceeds 16 MB cap"))
        }
        val devId = activeDeviceId ?: return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED, "Not connected"))
        val device = registry.findDevice(devId) ?: return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED, "Device removed"))

        state = TransportConnectionState.BUSY
        registry.updateDevice(devId) { it.copy(status = VirtualPrinterStatus.PRINTING) }

        val injected = registry.shouldInjectFailure(devId)
        if (injected != null && injected.latencyMs > 0) delay(injected.latencyMs.coerceAtMost(5_000L))
        if (cancelled.get() || injected?.mode == FailureInjectionMode.JOB_INTERRUPTED) {
            state = TransportConnectionState.CONNECTED
            registry.updateDevice(devId) { it.copy(status = VirtualPrinterStatus.ERROR, lastError = "Interrupted") }
            return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.INCOMPLETE_TRANSMISSION, "Job interrupted (injected)"))
        }

        // Simulate BLE MTU chunking for realistic framing logs
        if (transportType == PrinterTransportType.BLUETOOTH_BLE) {
            val chunkCount = (data.size + bleMtuPayloadBytes - 1) / bleMtuPayloadBytes
            registry.log("TX", "VirtualBLE", "Framing ${data.size}B into $chunkCount GATT chunk(s) (MTU payload=$bleMtuPayloadBytes)")
        }

        when (injected?.mode) {
            FailureInjectionMode.OVERSIZED_PAYLOAD -> {
                state = TransportConnectionState.CONNECTED
                registry.updateDevice(devId) { it.copy(status = VirtualPrinterStatus.ERROR, lastError = "Oversized payload") }
                return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE, "Oversized payload rejected (injected)"))
            }
            FailureInjectionMode.ZERO_BYTES_WRITTEN -> {
                state = TransportConnectionState.CONNECTED
                registry.updateDevice(devId) { it.copy(status = VirtualPrinterStatus.ERROR, lastError = "Zero bytes written") }
                return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.INCOMPLETE_TRANSMISSION, "0 bytes written (injected)"))
            }
            FailureInjectionMode.PARTIAL_WRITE -> {
                val cut = injected.partialWriteBytes.coerceIn(1, (data.size - 1).coerceAtLeast(1))
                val partial = data.copyOfRange(0, cut)
                registry.recordCapture(device, partial, expectedByteCount = data.size, notes = "Simulated PARTIAL_WRITE ($cut/${data.size})")
                activeSessionId?.let { registry.updateSession(it, cut.toLong()) }
                state = TransportConnectionState.CONNECTED
                registry.updateDevice(devId) { it.copy(status = VirtualPrinterStatus.ERROR, lastError = "Partial write $cut/${data.size}") }
                return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PARTIAL_PRINT, "Partial write: $cut/${data.size} bytes (injected)"))
            }
            FailureInjectionMode.MID_TX_DISCONNECT -> {
                val cut = (data.size / 2).coerceAtLeast(1)
                registry.recordCapture(device, data.copyOfRange(0, cut), expectedByteCount = data.size, notes = "Simulated MID_TX_DISCONNECT")
                activeDeviceId = null
                activeSessionId?.let { registry.closeSession(it) }
                activeSessionId = null
                state = TransportConnectionState.DISCONNECTED
                registry.updateDevice(devId) { it.copy(isConnected = false, status = VirtualPrinterStatus.DISCONNECTED, lastError = "Disconnected mid-tx") }
                return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PARTIAL_PRINT, "Disconnected after $cut/${data.size} bytes (injected)"))
            }
            FailureInjectionMode.CORRUPTED_PAYLOAD -> {
                val corrupted = data.copyOf()
                if (corrupted.size > 4) corrupted[corrupted.size / 2] = (corrupted[corrupted.size / 2].toInt() xor 0xFF).toByte()
                registry.recordCapture(device, corrupted, expectedByteCount = data.size, corrupted = true, notes = "Simulated CORRUPTED_PAYLOAD (bit flip)")
                state = TransportConnectionState.CONNECTED
                registry.updateDevice(devId) { it.copy(status = VirtualPrinterStatus.READY) }
                return@withLock TransportResult.ok(data.size)
            }
            else -> Unit
        }

        registry.recordCapture(device, data, expectedByteCount = data.size)
        activeSessionId?.let { registry.updateSession(it, data.size.toLong(), jobDone = true) }
        state = TransportConnectionState.CONNECTED
        registry.updateDevice(devId) { it.copy(status = VirtualPrinterStatus.READY, lastError = null) }
        TransportResult.ok(data.size)
    }

    override suspend fun status(): TransportStatus {
        val dev = activeDeviceId?.let { registry.findDevice(it) }
        return TransportStatus(
            state = state,
            supportsBidirectionalStatus = dev?.supportsStatusQuery == true,
            paperPresent = if (dev?.supportsStatusQuery == true) dev.status != VirtualPrinterStatus.OFFLINE else null
        )
    }

    override suspend fun recover(printer: DiscoveredPrinter): TransportResult<Unit> {
        disconnect()
        return connect(printer, defaultTimeoutMs)
    }

    override fun cancel() {
        cancelled.set(true)
        registry.log("WARN", "VirtualBT", "Cancel requested on $transportType")
    }

    private fun failConn(devId: String, code: TroubleshootCode, detail: String): TransportResult<Unit> {
        state = TransportConnectionState.ERROR
        registry.updateDevice(devId) { it.copy(isConnected = false, status = VirtualPrinterStatus.ERROR, lastError = detail) }
        registry.log("ERROR", "VirtualBT", "Connect failed ($code): $detail")
        return TransportResult.fail(PrinterDiagnostic(code, detail))
    }
}

/**
 * Virtual USB OTG Transport modeling VID/PID/interface/endpoint checks,
 * permission flow, non-printer USB class rejection, detach mid-job, partial/zero writes.
 */
class VirtualUsbTransport(
    private val registry: VirtualPrinterRegistry,
    var usbHostSupported: Boolean = true,
    var permissionGranted: Boolean = true
) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.USB_OTG

    private val mutex = Mutex()
    private val cancelled = AtomicBoolean(false)
    @Volatile private var activeDeviceId: String? = null
    @Volatile private var activeSessionId: String? = null
    @Volatile private var state: TransportConnectionState = TransportConnectionState.DISCONNECTED

    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> {
        if (!usbHostSupported) {
            return TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "USB host feature unavailable (virtual)."))
        }
        val list = registry.devices.value
            .filter { it.transport == PrinterTransportType.USB_OTG }
            .map { it.toDiscoveredPrinter() }
        registry.log("INFO", "VirtualUSB", "Discovered ${list.size} virtual USB device(s).")
        return TransportResult.ok(list)
    }

    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> = mutex.withLock {
        cancelled.set(false)
        if (!usbHostSupported) return@withLock failUsb(printer.id, TroubleshootCode.PRINTER_NOT_FOUND, "USB Host unavailable")
        if (!permissionGranted) return@withLock failUsb(printer.id, TroubleshootCode.PERMISSION_DENIED, "USB permission denied")

        val device = registry.findDevice(printer.id)
            ?: registry.findByIdentifier(printer.deviceIdentifier, PrinterTransportType.USB_OTG)
            ?: return@withLock failUsb(printer.id, TroubleshootCode.PRINTER_NOT_FOUND, "USB device not attached")

        val injected = registry.shouldInjectFailure(device.id)
        if (injected?.mode == FailureInjectionMode.USB_NON_PRINTER_CLASS || (device.usbClass != null && device.usbClass != 0x07)) {
            return@withLock failUsb(device.id, TroubleshootCode.UNSUPPORTED_PROTOCOL, "Non-printer USB interface class rejected")
        }
        if (injected?.mode == FailureInjectionMode.USB_DETACHED) {
            return@withLock failUsb(device.id, TroubleshootCode.PRINTER_DISCONNECTED, "USB device detached (injected)")
        }
        if (injected?.mode == FailureInjectionMode.PERMISSION_DENIED) {
            return@withLock failUsb(device.id, TroubleshootCode.PERMISSION_DENIED, "USB permission denied (injected)")
        }
        if (injected?.mode == FailureInjectionMode.BUSY) {
            return@withLock failUsb(device.id, TroubleshootCode.DEVICE_BUSY, "USB endpoint busy (injected)")
        }
        if (injected?.mode == FailureInjectionMode.CONNECTION_TIMEOUT) {
            return@withLock failUsb(device.id, TroubleshootCode.CONNECTION_TIMEOUT, "USB claimInterface timeout (injected)")
        }

        activeDeviceId = device.id
        activeSessionId = registry.startSession(device.id, "USB VID=${device.usbVendorId} PID=${device.usbProductId}").sessionId
        state = TransportConnectionState.CONNECTED
        registry.updateDevice(device.id) { it.copy(isConnected = true, status = VirtualPrinterStatus.READY, lastError = null) }
        registry.log("INFO", "VirtualUSB", "Claimed interface & bulk-OUT endpoint on ${device.displayName}")
        TransportResult.ok(Unit)
    }

    override suspend fun disconnect() = mutex.withLock {
        activeSessionId?.let { registry.closeSession(it) }
        activeDeviceId?.let { id ->
            registry.updateDevice(id) { it.copy(isConnected = false, status = VirtualPrinterStatus.DISCONNECTED) }
        }
        activeDeviceId = null
        activeSessionId = null
        state = TransportConnectionState.DISCONNECTED
    }

    override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> = mutex.withLock {
        if (data.isEmpty()) return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.INCOMPLETE_TRANSMISSION, "Empty payload"))
        if (data.size > PrinterPermissions.MAX_PRINT_PAYLOAD_BYTES) {
            return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE, "Payload exceeds 16 MB cap"))
        }
        val devId = activeDeviceId ?: return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED, "USB not connected"))
        val device = registry.findDevice(devId) ?: return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED, "USB detached"))

        val injected = registry.shouldInjectFailure(devId)
        if (cancelled.get() || injected?.mode == FailureInjectionMode.USB_DETACHED) {
            activeDeviceId = null
            state = TransportConnectionState.DISCONNECTED
            registry.updateDevice(devId) { it.copy(isConnected = false, status = VirtualPrinterStatus.DISCONNECTED, lastError = "USB detached") }
            return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED, "USB detached mid-transfer"))
        }
        if (injected?.mode == FailureInjectionMode.ZERO_BYTES_WRITTEN) {
            return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.INCOMPLETE_TRANSMISSION, "Repeated zero-byte bulkTransfer (5/5)"))
        }
        if (injected?.mode == FailureInjectionMode.PARTIAL_WRITE) {
            val cut = injected.partialWriteBytes.coerceIn(1, (data.size - 1).coerceAtLeast(1))
            registry.recordCapture(device, data.copyOfRange(0, cut), expectedByteCount = data.size, notes = "USB partial bulkTransfer $cut/${data.size}")
            return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PARTIAL_PRINT, "USB partial write $cut/${data.size}"))
        }

        registry.recordCapture(device, data, expectedByteCount = data.size)
        activeSessionId?.let { registry.updateSession(it, data.size.toLong(), jobDone = true) }
        TransportResult.ok(data.size)
    }

    override suspend fun status(): TransportStatus =
        TransportStatus(state = state, supportsBidirectionalStatus = true, paperPresent = state == TransportConnectionState.CONNECTED)

    override suspend fun recover(printer: DiscoveredPrinter): TransportResult<Unit> {
        disconnect()
        return connect(printer, defaultTimeoutMs)
    }

    override fun cancel() {
        cancelled.set(true)
    }

    private fun failUsb(devId: String, code: TroubleshootCode, detail: String): TransportResult<Unit> {
        state = TransportConnectionState.ERROR
        registry.updateDevice(devId) { it.copy(isConnected = false, status = VirtualPrinterStatus.ERROR, lastError = detail) }
        registry.log("ERROR", "VirtualUSB", "Connect failed ($code): $detail")
        return TransportResult.fail(PrinterDiagnostic(code, detail))
    }
}

/**
 * Real loopback TCP virtual printer server (binds strictly to 127.0.0.1 ephemeral port 0).
 * Accepts real sockets from production NetworkPrinterTransport(allowLoopbackForTesting = true).
 */
class LocalVirtualTcpPrinterServer(
    private val registry: VirtualPrinterRegistry,
    private val printerId: String = "vp_tcp_escpos_80"
) {
    private var serverSocket: ServerSocket? = null
    private var serverScope: CoroutineScope? = null
    private val running = AtomicBoolean(false)
    private val accepted = AtomicInteger(0)
    private val active = AtomicInteger(0)

    @Volatile var simulatedProtocol: PrinterProtocol = PrinterProtocol.ESC_POS
    @Volatile var simulatedDisconnectAfterBytes: Int = 0
    @Volatile var simulatedDelayMs: Long = 0L

    private val _status = MutableStateFlow(TcpServerStatus())
    val status: StateFlow<TcpServerStatus> = _status.asStateFlow()

    fun start(requestedPort: Int = 0): Result<Int> = runCatching {
        if (running.get()) {
            return@runCatching serverSocket?.localPort ?: error("Server already running without port")
        }
        val bound = ServerSocket(requestedPort, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = bound
        val localPort = bound.localPort
        running.set(true)
        accepted.set(0)
        active.set(0)

        registry.updateDevice(printerId) {
            it.copy(deviceIdentifier = "127.0.0.1:$localPort", port = localPort, status = VirtualPrinterStatus.READY, isConnected = true)
        }
        _status.value = TcpServerStatus(isRunning = true, host = "127.0.0.1", port = localPort)
        registry.log("INFO", "LocalTCP", "Listening on 127.0.0.1:$localPort (loopback only)")

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        serverScope = scope
        scope.launch {
            while (isActive && running.get()) {
                val client: Socket = try {
                    bound.accept()
                } catch (_: SocketException) {
                    break
                } catch (e: Exception) {
                    _status.update { it.copy(lastError = e.message) }
                    break
                }
                val connNum = accepted.incrementAndGet()
                val activeNow = active.incrementAndGet()
                _status.update { it.copy(acceptedConnections = connNum, activeConnections = activeNow) }
                launch { handleClient(client, connNum) }
            }
        }
        localPort
    }

    private suspend fun handleClient(client: Socket, connNum: Int) {
        val session = registry.startSession(printerId, "127.0.0.1:${client.port} (#$connNum)")
        val buffer = ByteArrayOutputStream()
        try {
            client.soTimeout = 5_000
            val input = client.getInputStream()
            val chunk = ByteArray(4096)
            var total = 0
            while (true) {
                val read = try {
                    input.read(chunk)
                } catch (_: java.net.SocketTimeoutException) {
                    if (total > 0) -1 else continue
                } catch (_: Exception) {
                    -1
                }
                if (read <= 0) break
                if (total == 0) {
                    // Once payload starts arriving, flush capture quickly if sender keeps socket open
                    runCatching { client.soTimeout = 350 }
                }
                if (simulatedDelayMs > 0) delay(simulatedDelayMs.coerceAtMost(2_000L))
                val limit = if (simulatedDisconnectAfterBytes > 0) {
                    minOf(read, (simulatedDisconnectAfterBytes - total).coerceAtLeast(0))
                } else read
                if (limit > 0) {
                    buffer.write(chunk, 0, limit)
                    total += limit
                }
                if (simulatedDisconnectAfterBytes > 0 && total >= simulatedDisconnectAfterBytes) {
                    registry.log("WARN", "LocalTCP", "Simulated disconnect after $total bytes on conn #$connNum")
                    break
                }
            }
            val raw = buffer.toByteArray()
            if (raw.isNotEmpty()) {
                val device = registry.findDevice(printerId) ?: VirtualPrinterDevice(
                    id = printerId,
                    displayName = "Virtual LAN TCP Server",
                    transport = PrinterTransportType.WIFI_NETWORK,
                    protocol = simulatedProtocol,
                    deviceIdentifier = "127.0.0.1:${serverSocket?.localPort ?: 0}",
                    paperWidthMm = 80,
                    port = serverSocket?.localPort
                )
                registry.recordCapture(
                    printer = device.copy(protocol = simulatedProtocol),
                    rawBytes = raw,
                    expectedByteCount = raw.size,
                    notes = "Received over real 127.0.0.1 TCP socket (#$connNum)"
                )
                registry.updateSession(session.sessionId, raw.size.toLong(), jobDone = true)
                _status.update { it.copy(totalBytesReceived = it.totalBytesReceived + raw.size) }
            }
        } finally {
            runCatching { client.close() }
            registry.closeSession(session.sessionId)
            val remaining = active.decrementAndGet().coerceAtLeast(0)
            _status.update { it.copy(activeConnections = remaining) }
        }
    }

    suspend fun stop() = withContext(Dispatchers.IO) {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverScope?.cancel()
        serverScope = null
        _status.update { it.copy(isRunning = false, activeConnections = 0) }
        registry.updateDevice(printerId) { it.copy(isConnected = false, status = VirtualPrinterStatus.DISCONNECTED) }
        registry.log("INFO", "LocalTCP", "Virtual TCP server stopped and port released.")
    }

    fun currentPort(): Int = serverSocket?.localPort ?: 0
}
