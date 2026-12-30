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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class BluetoothClassicTransport(private val context: Context) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.BLUETOOTH_CLASSIC
    private var socket: BluetoothSocket? = null
    private var connectedAddress: String? = null
    private val cancelled = AtomicBoolean(false)
    private var currentState = TransportConnectionState.DISCONNECTED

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
                    isPairedOrSaved = true
                )
            }
            TransportResult.ok(discovered)
        }

    @SuppressLint("MissingPermission")
    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> =
        withContext(Dispatchers.IO) {
            cancelled.set(false)
            if (!PrinterPermissions.hasBluetoothConnectPermission(context)) {
                currentState = TransportConnectionState.ERROR
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED))
            }
            val bt = adapter() ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND)
            )
            if (!bt.isEnabled) {
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.BLUETOOTH_DISABLED))
            }
            disconnect()
            currentState = TransportConnectionState.CONNECTING
            val result = withTimeoutOrNull(timeoutMs) {
                runCatching {
                    val device = bt.getRemoteDevice(printer.deviceIdentifier)
                    val sppUuid = UUID.fromString(PrinterCompatibilityDatabase.SPP_UUID)
                    val newSocket = device.createRfcommSocketToServiceRecord(sppUuid)
                    if (PrinterPermissions.hasBluetoothScanPermission(context)) {
                        runCatching { bt.cancelDiscovery() }
                    }
                    newSocket.connect()
                    if (cancelled.get()) {
                        newSocket.close()
                        throw IOException("CANCELLED")
                    }
                    socket = newSocket
                    connectedAddress = printer.deviceIdentifier
                    currentState = TransportConnectionState.CONNECTED
                }
            }
            if (result == null) {
                currentState = TransportConnectionState.ERROR
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.CONNECTION_TIMEOUT))
            }
            result.fold(
                onSuccess = { TransportResult.ok(Unit) },
                onFailure = { e ->
                    currentState = TransportConnectionState.ERROR
                    TransportResult.fail(
                        PrinterDiagnostic(
                            if (e.message == "CANCELLED") TroubleshootCode.PRINTER_DISCONNECTED
                            else TroubleshootCode.CONNECTION_TIMEOUT,
                            e.message.orEmpty()
                        )
                    )
                }
            )
        }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        runCatching { socket?.close() }
        socket = null
        connectedAddress = null
        currentState = TransportConnectionState.DISCONNECTED
    }

    override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> =
        withContext(Dispatchers.IO) {
            val active = socket
            if (active == null || !active.isConnected) {
                currentState = TransportConnectionState.DISCONNECTED
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED))
            }
            currentState = TransportConnectionState.BUSY
            var written = 0
            val chunkSize = 1024
            val outcome = withTimeoutOrNull(timeoutMs) {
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
            currentState = if (active.isConnected) TransportConnectionState.CONNECTED else TransportConnectionState.DISCONNECTED
            if (outcome == null) {
                return@withContext TransportResult.fail(
                    PrinterDiagnostic(
                        if (written > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.INCOMPLETE_TRANSMISSION,
                        "প্রেরিত: $written / ${data.size} বাইট"
                    )
                )
            }
            outcome.fold(
                onSuccess = { TransportResult.ok(written) },
                onFailure = {
                    TransportResult.fail(
                        PrinterDiagnostic(
                            if (written > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.PRINTER_DISCONNECTED,
                            it.message.orEmpty()
                        )
                    )
                }
            )
        }

    override suspend fun status(): TransportStatus {
        val connected = socket?.isConnected == true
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
        runCatching { socket?.close() }
    }
}
