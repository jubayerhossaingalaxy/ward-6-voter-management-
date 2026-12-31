package com.example.printer.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterCapabilityDetector
import com.example.printer.domain.PrinterCompatibilityDatabase
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterIdentifierMasker
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocolResolver
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Conservative BLE transport:
 * - Discovers documented printer GATT services only
 * - Negotiates MTU and clamps packet size safely (default 20B payload for MTU 23)
 * - Synchronizes every write against `onCharacteristicWrite()` callback (no blind sleeps)
 * - Guards all CompletableDeferred completions and cleans up GATT safely on disconnect/cancel
 */
class BluetoothBleTransport(private val context: Context) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.BLUETOOTH_BLE

    private val ioMutex = Mutex()
    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var verifiedWriteChar: BluetoothGattCharacteristic? = null
    @Volatile private var state: TransportConnectionState = TransportConnectionState.DISCONNECTED
    @Volatile private var pendingWriteResult: CompletableDeferred<Int>? = null
    @Volatile private var pendingConnectResult: CompletableDeferred<TransportResult<Unit>>? = null
    private val negotiatedMtu = AtomicInteger(DEFAULT_BLE_MTU)
    private val cancelled = AtomicBoolean(false)

    private fun adapter() =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun computeSafePayloadSize(mtu: Int = negotiatedMtu.get()): Int =
        (mtu - 3).coerceIn(MIN_BLE_CHUNK_BYTES, MAX_BLE_CHUNK_BYTES)

    @SuppressLint("MissingPermission")
    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> =
        withContext(Dispatchers.IO) {
            if (!PrinterPermissions.hasAllBluetoothPermissions(context)) {
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED))
            }
            val bt = adapter() ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND)
            )
            if (!bt.isEnabled) {
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.BLUETOOTH_DISABLED))
            }
            val scanner = bt.bluetoothLeScanner ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "BLE স্ক্যানার অনুপলব্ধ")
            )
            val found = ConcurrentHashMap<String, DiscoveredPrinter>()
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val device = result.device ?: return
                    val address = device.address ?: return
                    val serviceUuids = result.scanRecord?.serviceUuids?.map { it.uuid.toString().lowercase() }.orEmpty()
                    val name = runCatching { device.name }.getOrNull()
                        ?: result.scanRecord?.deviceName
                        ?: "BLE ডিভাইস"
                    val hasKnownService = serviceUuids.any { it in PrinterCompatibilityDatabase.KNOWN_BLE_PRINTER_SERVICES }
                    val nameLooksLikePrinter = listOf("print", "pos", "xp-", "tm-", "mtp", "rpp", "zebra", "tsc")
                        .any { name.lowercase().contains(it) }
                    if (!hasKnownService && !nameLooksLikePrinter) return

                    val identity = PrinterIdentityResolver.resolve(
                        rawName = name,
                        transport = transportType,
                        serviceUuids = serviceUuids,
                        macPrefix = address.take(8)
                    )
                    val protocol = PrinterProtocolResolver.resolve(identity, transportType)
                    val (caps, compat) = PrinterCapabilityDetector.detect(identity, transportType, protocol)
                    found[address] = DiscoveredPrinter(
                        id = "bt_ble_${address.hashCode()}",
                        displayName = name,
                        deviceIdentifier = address,
                        maskedIdentifier = PrinterIdentifierMasker.mask(address, transportType),
                        transport = transportType,
                        identity = identity,
                        protocol = protocol,
                        compatibility = compat,
                        capabilities = caps
                    )
                }
            }
            runCatching { scanner.startScan(callback) }
            delay(timeoutMs.coerceIn(500L, 3_500L))
            runCatching { scanner.stopScan(callback) }
            TransportResult.ok(found.values.toList())
        }

    @SuppressLint("MissingPermission")
    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                cancelled.set(false)
                if (!PrinterPermissions.hasBluetoothConnectPermission(context)) {
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED))
                }
                val bt = adapter() ?: return@withLock TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND)
                )
                if (!bt.isEnabled) {
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.BLUETOOTH_DISABLED))
                }
                closeGattUnlocked()
                negotiatedMtu.set(DEFAULT_BLE_MTU)
                state = TransportConnectionState.CONNECTING
                val deferred = CompletableDeferred<TransportResult<Unit>>()
                pendingConnectResult = deferred

                val device = runCatching { bt.getRemoteDevice(printer.deviceIdentifier) }.getOrElse {
                    state = TransportConnectionState.ERROR
                    pendingConnectResult = null
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, it.message.orEmpty())
                    )
                }

                gatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
                    override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                        if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                            runCatching { g.requestMtu(REQUESTED_BLE_MTU) }
                            runCatching { g.discoverServices() }
                        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                            state = TransportConnectionState.DISCONNECTED
                            verifiedWriteChar = null
                            completeWriteCallback(BluetoothGatt.GATT_FAILURE)
                            if (!deferred.isCompleted) {
                                deferred.complete(
                                    TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED))
                                )
                            }
                        }
                    }

                    override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
                        if (status == BluetoothGatt.GATT_SUCCESS && mtu >= DEFAULT_BLE_MTU) {
                            negotiatedMtu.set(mtu)
                        }
                    }

                    override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                        if (deferred.isCompleted) return
                        if (status != BluetoothGatt.GATT_SUCCESS) {
                            state = TransportConnectionState.ERROR
                            deferred.complete(TransportResult.fail(PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_PROTOCOL)))
                            return
                        }
                        val char = g.services
                            .filter { it.uuid.toString().lowercase() in PrinterCompatibilityDatabase.KNOWN_BLE_PRINTER_SERVICES }
                            .flatMap { it.characteristics }
                            .firstOrNull {
                                it.uuid.toString().lowercase() in PrinterCompatibilityDatabase.KNOWN_BLE_WRITE_CHARACTERISTICS
                            }
                        if (char != null) {
                            verifiedWriteChar = char
                            state = TransportConnectionState.CONNECTED
                            deferred.complete(TransportResult.ok(Unit))
                        } else {
                            state = TransportConnectionState.ERROR
                            deferred.complete(
                                TransportResult.fail(
                                    PrinterDiagnostic(
                                        TroubleshootCode.UNSUPPORTED_PROTOCOL,
                                        "যাচাইকৃত BLE প্রিন্টার GATT ক্যারেক্টারিস্টিক পাওয়া যায়নি।"
                                    )
                                )
                            )
                        }
                    }

                    override fun onCharacteristicWrite(
                        g: BluetoothGatt,
                        characteristic: BluetoothGattCharacteristic,
                        status: Int
                    ) {
                        completeWriteCallback(status)
                    }
                }, BluetoothDevice.TRANSPORT_LE)

                val result = withTimeoutOrNull(timeoutMs.coerceIn(1_000L, 20_000L)) { deferred.await() }
                pendingConnectResult = null
                result ?: run {
                    closeGattUnlocked()
                    state = TransportConnectionState.ERROR
                    TransportResult.fail(PrinterDiagnostic(TroubleshootCode.CONNECTION_TIMEOUT))
                }
            }
        }

    private fun completeWriteCallback(status: Int) {
        pendingWriteResult?.let { ref ->
            if (!ref.isCompleted) ref.complete(status)
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            closeGattUnlocked()
            state = TransportConnectionState.DISCONNECTED
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGattUnlocked() {
        completeWriteCallback(BluetoothGatt.GATT_FAILURE)
        pendingWriteResult = null
        pendingConnectResult?.let {
            if (!it.isCompleted) it.complete(TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED)))
        }
        pendingConnectResult = null
        val old = gatt
        gatt = null
        verifiedWriteChar = null
        if (old != null) {
            runCatching { old.disconnect() }
            runCatching { old.close() }
        }
    }

    @SuppressLint("MissingPermission")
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
                val activeGatt = gatt
                val characteristic = verifiedWriteChar
                if (activeGatt == null || characteristic == null) {
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED))
                }
                state = TransportConnectionState.BUSY
                val chunkSize = computeSafePayloadSize()
                val writeType = if ((characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                }
                val perChunkTimeoutMs = (timeoutMs / 4L).coerceIn(1_500L, 5_000L)
                var offset = 0

                while (offset < data.size) {
                    if (cancelled.get()) {
                        state = TransportConnectionState.CONNECTED
                        return@withLock TransportResult.fail(
                            PrinterDiagnostic(TroubleshootCode.PARTIAL_PRINT, "প্রেরিত: $offset / ${data.size} বাইট")
                        )
                    }
                    val chunk = data.copyOfRange(offset, minOf(offset + chunkSize, data.size))
                    val writeAck = CompletableDeferred<Int>()
                    pendingWriteResult = writeAck

                    val dispatched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        activeGatt.writeCharacteristic(characteristic, chunk, writeType) == BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        characteristic.writeType = writeType
                        @Suppress("DEPRECATION")
                        characteristic.value = chunk
                        @Suppress("DEPRECATION")
                        activeGatt.writeCharacteristic(characteristic)
                    }
                    if (!dispatched) {
                        pendingWriteResult = null
                        state = TransportConnectionState.ERROR
                        return@withLock TransportResult.fail(
                            PrinterDiagnostic(
                                if (offset > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.INCOMPLETE_TRANSMISSION,
                                "BLE write শুরু করা যায়নি ($offset / ${data.size} বাইট)"
                            )
                        )
                    }
                    val gattStatus = withTimeoutOrNull(perChunkTimeoutMs) { writeAck.await() }
                    pendingWriteResult = null
                    if (gattStatus == null || gattStatus != BluetoothGatt.GATT_SUCCESS) {
                        state = TransportConnectionState.ERROR
                        val code = if (offset > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.INCOMPLETE_TRANSMISSION
                        return@withLock TransportResult.fail(
                            PrinterDiagnostic(code, "BLE write ACK ব্যর্থ (status=$gattStatus, $offset/${data.size} বাইট)")
                        )
                    }
                    offset += chunk.size
                }
                state = TransportConnectionState.CONNECTED
                TransportResult.ok(offset)
            }
        }

    override suspend fun status(): TransportStatus = TransportStatus(
        state = state,
        supportsBidirectionalStatus = false,
        paperPresent = null
    )

    override suspend fun recover(printer: DiscoveredPrinter): TransportResult<Unit> {
        disconnect()
        return connect(printer, defaultTimeoutMs)
    }

    override fun cancel() {
        cancelled.set(true)
        completeWriteCallback(BluetoothGatt.GATT_FAILURE)
        pendingConnectResult?.let {
            if (!it.isCompleted) it.complete(TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED)))
        }
    }

    companion object {
        const val DEFAULT_BLE_MTU = 23
        const val REQUESTED_BLE_MTU = 247
        const val MIN_BLE_CHUNK_BYTES = 20
        const val MAX_BLE_CHUNK_BYTES = 244
    }
}
