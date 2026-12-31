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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Conservative BLE transport: discovers advertised printer services and ONLY writes to
 * documented, verified GATT characteristics — never blindly writes to unknown characteristics.
 */
class BluetoothBleTransport(private val context: Context) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.BLUETOOTH_BLE
    private var gatt: BluetoothGatt? = null
    private var verifiedWriteChar: BluetoothGattCharacteristic? = null
    private var state = TransportConnectionState.DISCONNECTED
    private val cancelled = AtomicBoolean(false)

    private fun adapter() =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    @SuppressLint("MissingPermission")
    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> =
        withContext(Dispatchers.IO) {
            if (!PrinterPermissions.hasBluetoothScanPermission(context) ||
                !PrinterPermissions.hasBluetoothConnectPermission(context)
            ) {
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
            delay(minOf(timeoutMs, 3_500L))
            runCatching { scanner.stopScan(callback) }
            TransportResult.ok(found.values.toList())
        }

    @SuppressLint("MissingPermission")
    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> =
        withContext(Dispatchers.IO) {
            cancelled.set(false)
            if (!PrinterPermissions.hasBluetoothConnectPermission(context)) {
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED))
            }
            val bt = adapter() ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND)
            )
            if (!bt.isEnabled) {
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.BLUETOOTH_DISABLED))
            }
            disconnect()
            state = TransportConnectionState.CONNECTING
            val deferred = CompletableDeferred<TransportResult<Unit>>()
            val device = bt.getRemoteDevice(printer.deviceIdentifier)
            gatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        g.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        state = TransportConnectionState.DISCONNECTED
                        if (!deferred.isCompleted) {
                            deferred.complete(TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED)))
                        }
                    }
                }

                override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        deferred.complete(TransportResult.fail(PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_PROTOCOL)))
                        return
                    }
                    val char = g.services
                        .filter { it.uuid.toString().lowercase() in PrinterCompatibilityDatabase.KNOWN_BLE_PRINTER_SERVICES }
                        .flatMap { it.characteristics }
                        .firstOrNull { it.uuid.toString().lowercase() in PrinterCompatibilityDatabase.KNOWN_BLE_WRITE_CHARACTERISTICS }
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
            }, BluetoothDevice.TRANSPORT_LE)

            withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: run {
                    disconnect()
                    TransportResult.fail(PrinterDiagnostic(TroubleshootCode.CONNECTION_TIMEOUT))
                }
        }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        runCatching { gatt?.close() }
        gatt = null
        verifiedWriteChar = null
        state = TransportConnectionState.DISCONNECTED
    }

    @SuppressLint("MissingPermission")
    override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> =
        withContext(Dispatchers.IO) {
            val activeGatt = gatt
            val characteristic = verifiedWriteChar
            if (activeGatt == null || characteristic == null) {
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED))
            }
            state = TransportConnectionState.BUSY
            val chunkSize = 180
            var offset = 0
            while (offset < data.size) {
                if (cancelled.get()) {
                    state = TransportConnectionState.CONNECTED
                    return@withContext TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.PARTIAL_PRINT, "প্রেরিত: $offset / ${data.size} বাইট")
                    )
                }
                val chunk = data.copyOfRange(offset, minOf(offset + chunkSize, data.size))
                // API 33 overload: the result is a BluetoothStatusCodes value, not a Boolean.
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activeGatt.writeCharacteristic(
                        characteristic,
                        chunk,
                        BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    ) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.value = chunk
                    @Suppress("DEPRECATION")
                    activeGatt.writeCharacteristic(characteristic)
                }
                if (!ok) {
                    state = TransportConnectionState.ERROR
                    return@withContext TransportResult.fail(
                        PrinterDiagnostic(
                            if (offset > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.INCOMPLETE_TRANSMISSION,
                            "প্রেরিত: $offset / ${data.size} বাইট"
                        )
                    )
                }
                offset += chunk.size
                delay(20L)
            }
            state = TransportConnectionState.CONNECTED
            TransportResult.ok(offset)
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
    }
}
