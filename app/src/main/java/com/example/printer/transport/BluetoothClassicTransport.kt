package com.example.printer.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterCapabilityDetector
import com.example.printer.domain.PrinterCompatibilityDatabase
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterIdentifierMasker
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocolResolver
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bluetooth Classic SPP transport with Mutex/volatile lifecycle safety,
 * timeout socket closure, payload caps, and accurate error classification.
 * NOTE: Discovers Android-paired devices (`isPairedOrSaved = true`).
 */
class BluetoothClassicTransport(private val context: Context) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.BLUETOOTH_CLASSIC

    private val ioMutex = Mutex()
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var pendingSocket: BluetoothSocket? = null
    @Volatile private var connectedAddress: String? = null
    @Volatile private var currentState: TransportConnectionState = TransportConnectionState.DISCONNECTED
    private val cancelled = AtomicBoolean(false)

    private fun adapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> =
        withContext(Dispatchers.IO) {
            if (!PrinterPermissions.hasBluetoothConnectPermission(context)) {
                return@withContext TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED, "BLUETOOTH_CONNECT অনুপস্থিত")
                )
            }
            val bt = adapter() ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "ডিভাইসে Bluetooth নেই")
            )
            if (!bt.isEnabled) {
                return@withContext TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.BLUETOOTH_DISABLED)
                )
            }
            val bonded: Set<BluetoothDevice> = runCatching { bt.bondedDevices }.getOrDefault(emptySet())
            val discovered = bonded.map { device ->
                val rawName = runCatching { device.name }.getOrNull().orEmpty().ifBlank { "Bluetooth ডিভাইস" }
                val address = device.address.orEmpty()
                val uuids = runCatching { device.uuids?.map { it.uuid.toString().lowercase() }.orEmpty() }
                    .getOrDefault(emptyList())
                val identity = PrinterIdentityResolver.resolve(
                    rawName = rawName,
                    transport = transportType,
                    serviceUuids = uuids,
                    macPrefix = address.take(8)
                )
                val protocol = PrinterProtocolResolver.resolve(identity, transportType)
                val (caps, compat) = PrinterCapabilityDetector.detect(identity, transportType, protocol)
                DiscoveredPrinter(
                    id = "bt_classic_${address.hashCode()}",
                    displayName = rawName,
                    deviceIdentifier = address,
                    maskedIdentifier = PrinterIdentifierMasker.mask(address, transportType),
                    transport = transportType,
                    identity = identity,
                    protocol = protocol,
                    compatibility = compat,
                    capabilities = caps,
                    isPairedOrSaved = true,
                    notesBn = "পেয়ারকৃত Bluetooth ডিভাইস তালিকা থেকে শনাক্তকৃত।"
                )
            }
            TransportResult.ok(discovered)
        }

    @SuppressLint("MissingPermission")
    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                cancelled.set(false)
                if (!PrinterPermissions.hasBluetoothConnectPermission(context)) {
                    currentState = TransportConnectionState.ERROR
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED))
                }
                val bt = adapter() ?: return@withLock TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND)
                )
                if (!bt.isEnabled) {
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.BLUETOOTH_DISABLED))
                }
                closeSocketUnlocked()
                currentState = TransportConnectionState.CONNECTING
                val effectiveTimeoutMs = timeoutMs.coerceIn(1_000L, 20_000L)
                var newSocket: BluetoothSocket? = null

                val result = withTimeoutOrNull(effectiveTimeoutMs) {
                    runCatching {
                        val device = bt.getRemoteDevice(printer.deviceIdentifier)
                        val sppUuid = UUID.fromString(PrinterCompatibilityDatabase.SPP_UUID)
                        newSocket = device.createRfcommSocketToServiceRecord(sppUuid)
                        pendingSocket = newSocket
                        if (PrinterPermissions.hasBluetoothScanPermission(context)) {
                            runCatching { bt.cancelDiscovery() }
                        }
                        newSocket?.connect()
                        if (cancelled.get()) {
                            throw IOException("CANCELLED")
                        }
                        socket = newSocket
                        pendingSocket = null
                        connectedAddress = printer.deviceIdentifier
                        currentState = TransportConnectionState.CONNECTED
                    }
                }
                if (result == null) {
                    runCatching { newSocket?.close() }
                    pendingSocket = null
                    currentState = TransportConnectionState.ERROR
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.CONNECTION_TIMEOUT, "Bluetooth সংযোগ সময়সীমা শেষ (${effectiveTimeoutMs}ms)।")
                    )
                }
                result.fold(
                    onSuccess = { TransportResult.ok(Unit) },
                    onFailure = { e ->
                        runCatching { newSocket?.close() }
                        pendingSocket = null
                        currentState = TransportConnectionState.ERROR
                        val code = classifyBluetoothError(e)
                        TransportResult.fail(PrinterDiagnostic(code, e.message.orEmpty()))
                    }
                )
            }
        }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            closeSocketUnlocked()
            currentState = TransportConnectionState.DISCONNECTED
        }
    }

    private fun closeSocketUnlocked() {
        runCatching { pendingSocket?.close() }
        pendingSocket = null
        runCatching { socket?.close() }
        socket = null
        connectedAddress = null
    }

    override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                if (data.isEmpty()) {
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.INCOMPLETE_TRANSMISSION, "প্রিন্ট ডেটা খালি।")
                    )
                }
                if (data.size > PrinterPermissions.MAX_PRINT_PAYLOAD_BYTES) {
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE, "প্রিন্ট ডেটা সর্বোচ্চ সীমার চেয়ে বড়।")
                    )
                }
                val active = socket
                if (active == null || !active.isConnected) {
                    currentState = TransportConnectionState.DISCONNECTED
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED))
                }
                if (cancelled.get()) {
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED, "কাজটি বাতিল করা হয়েছে।")
                    )
                }
                currentState = TransportConnectionState.BUSY
                var written = 0
                val chunkSize = 1024
                val effectiveTimeoutMs = timeoutMs.coerceIn(1_000L, 30_000L)
                val outcome = withTimeoutOrNull(effectiveTimeoutMs) {
                    runCatching {
                        val out = active.outputStream
                        var offset = 0
                        while (offset < data.size) {
                            if (cancelled.get()) throw IOException("CANCELLED")
                            val len = minOf(chunkSize, data.size - offset)
                            out.write(data, offset, len)
                            offset += len
                            written = offset
                        }
                        out.flush()
                    }
                }
                val stillConnected = runCatching { active.isConnected }.getOrDefault(false)
                currentState = if (stillConnected) TransportConnectionState.CONNECTED else TransportConnectionState.DISCONNECTED
                if (outcome == null) {
                    runCatching { active.close() }
                    socket = null
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(
                            if (written > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.CONNECTION_TIMEOUT,
                            "প্রেরিত: $written / ${data.size} বাইট"
                        )
                    )
                }
                outcome.fold(
                    onSuccess = { TransportResult.ok(written) },
                    onFailure = { e ->
                        if (!stillConnected) {
                            runCatching { active.close() }
                            socket = null
                        }
                        val code = if (written > 0) TroubleshootCode.PARTIAL_PRINT else classifyBluetoothError(e)
                        TransportResult.fail(PrinterDiagnostic(code, e.message.orEmpty()))
                    }
                )
            }
        }

    override suspend fun status(): TransportStatus {
        val connected = runCatching { socket?.isConnected == true }.getOrDefault(false)
        return TransportStatus(
            state = if (connected) currentState else TransportConnectionState.DISCONNECTED,
            supportsBidirectionalStatus = false,
            paperPresent = null
        )
    }

    override suspend fun recover(printer: DiscoveredPrinter): TransportResult<Unit> {
        disconnect()
        return connect(printer, defaultTimeoutMs)
    }

    override fun cancel() {
        cancelled.set(true)
        runCatching { pendingSocket?.close() }
        runCatching { socket?.close() }
    }

    private fun classifyBluetoothError(e: Throwable): TroubleshootCode {
        val msg = e.message.orEmpty().lowercase()
        return when {
            msg == "cancelled" -> TroubleshootCode.PRINTER_DISCONNECTED
            e is SecurityException -> TroubleshootCode.PERMISSION_DENIED
            e is IllegalArgumentException -> TroubleshootCode.PRINTER_NOT_FOUND
            msg.contains("read failed") || msg.contains("socket closed") || msg.contains("broken pipe") ->
                TroubleshootCode.PRINTER_DISCONNECTED
            msg.contains("busy") || msg.contains("in use") -> TroubleshootCode.DEVICE_BUSY
            else -> TroubleshootCode.CONNECTION_TIMEOUT
        }
    }
}
