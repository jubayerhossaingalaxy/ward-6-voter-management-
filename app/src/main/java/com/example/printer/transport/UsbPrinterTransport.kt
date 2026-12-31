package com.example.printer.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterCapabilityDetector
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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * USB OTG Printer transport with:
 * - Package-scoped permission action & FLAG_MUTABLE PendingIntent on Android 12+
 * - BroadcastReceiver registration helpers for permission grant & device detach cleanup
 * - FEATURE_USB_HOST check, outer interface loop break, bounded zero-write retry guard (prevents infinite loop)
 * - Mutex/volatile thread safety and max payload cap
 */
class UsbPrinterTransport(
    private val context: Context,
    private val onPermissionResult: ((granted: Boolean, deviceName: String?) -> Unit)? = null,
    private val onDeviceDetached: ((deviceName: String?) -> Unit)? = null
) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.USB_OTG

    private val usbPermissionAction: String = "${context.packageName}.USB_PERMISSION"
    private val usbManager: UsbManager?
        get() = context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val ioMutex = Mutex()
    @Volatile private var connection: UsbDeviceConnection? = null
    @Volatile private var usbInterface: UsbInterface? = null
    @Volatile private var bulkOutEndpoint: UsbEndpoint? = null
    @Volatile private var connectedDeviceName: String? = null
    @Volatile private var state: TransportConnectionState = TransportConnectionState.DISCONNECTED
    private val cancelled = AtomicBoolean(false)
    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }
            when (intent.action) {
                usbPermissionAction -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    onPermissionResult?.invoke(granted, device?.deviceName)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    if (device?.deviceName == connectedDeviceName) {
                        closeConnectionUnlocked()
                        state = TransportConnectionState.DISCONNECTED
                    }
                    onDeviceDetached?.invoke(device?.deviceName)
                }
            }
        }
    }

    fun registerReceivers() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(usbPermissionAction)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        runCatching {
            ContextCompat.registerReceiver(context, usbReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    fun unregisterReceivers() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(usbReceiver) }
        receiverRegistered = false
    }

    private fun isPrinterClassDevice(device: UsbDevice): Boolean {
        for (i in 0 until device.interfaceCount) {
            if (device.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_PRINTER) return true
        }
        return false
    }

    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> =
        withContext(Dispatchers.IO) {
            if (!PrinterPermissions.hasUsbHostFeature(context)) {
                return@withContext TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "এই ডিভাইসে USB Host (OTG) সুবিধা নেই।")
                )
            }
            val manager = usbManager ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "USB Host সার্ভিস পাওয়া যায়নি।")
            )
            val printers = manager.deviceList.values
                .filter { isPrinterClassDevice(it) }
                .map { dev ->
                    val rawName = listOfNotNull(dev.manufacturerName, dev.productName)
                        .joinToString(" ")
                        .ifBlank { "USB প্রিন্টার (${dev.vendorId}:${dev.productId})" }
                    val identity = PrinterIdentityResolver.resolve(
                        rawName = rawName,
                        transport = transportType,
                        usbVendorId = dev.vendorId,
                        usbProductId = dev.productId
                    )
                    val protocol = PrinterProtocolResolver.resolve(identity, transportType)
                    val (caps, compat) = PrinterCapabilityDetector.detect(identity, transportType, protocol)
                    DiscoveredPrinter(
                        id = "usb_${dev.vendorId}_${dev.productId}_${dev.deviceId}",
                        displayName = rawName,
                        deviceIdentifier = dev.deviceName,
                        maskedIdentifier = PrinterIdentifierMasker.mask(dev.deviceName, transportType),
                        transport = transportType,
                        identity = identity,
                        protocol = protocol,
                        compatibility = compat,
                        capabilities = caps
                    )
                }
            TransportResult.ok(printers)
        }

    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                cancelled.set(false)
                if (!PrinterPermissions.hasUsbHostFeature(context)) {
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "USB Host (OTG) অনুপলব্ধ।")
                    )
                }
                val manager = usbManager ?: return@withLock TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND)
                )
                val dev = manager.deviceList.values.firstOrNull { it.deviceName == printer.deviceIdentifier }
                    ?: return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND))

                if (!manager.hasPermission(dev)) {
                    // Android 12+ REQUIRES FLAG_MUTABLE so the OS can populate EXTRA_DEVICE & EXTRA_PERMISSION_GRANTED
                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    } else {
                        PendingIntent.FLAG_UPDATE_CURRENT
                    }
                    val pi = PendingIntent.getBroadcast(
                        context,
                        dev.deviceId,
                        Intent(usbPermissionAction).setPackage(context.packageName),
                        flags
                    )
                    runCatching { manager.requestPermission(dev, pi) }
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(
                            TroubleshootCode.PERMISSION_DENIED,
                            "USB প্রিন্টারের অনুমতি অনুমোদন করে পুনরায় যুক্ত করুন।"
                        )
                    )
                }

                closeConnectionUnlocked()
                var selectedIface: UsbInterface? = null
                var selectedOut: UsbEndpoint? = null
                outer@ for (i in 0 until dev.interfaceCount) {
                    val iface = dev.getInterface(i)
                    if (iface.interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                        for (e in 0 until iface.endpointCount) {
                            val ep = iface.getEndpoint(e)
                            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                                ep.direction == UsbConstants.USB_DIR_OUT
                            ) {
                                selectedIface = iface
                                selectedOut = ep
                                break@outer
                            }
                        }
                    }
                }
                if (selectedIface == null || selectedOut == null) {
                    state = TransportConnectionState.ERROR
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_PROTOCOL))
                }
                val conn = manager.openDevice(dev) ?: return@withLock TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.DEVICE_BUSY)
                )
                if (!conn.claimInterface(selectedIface, true)) {
                    conn.close()
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.DEVICE_BUSY))
                }
                connection = conn
                usbInterface = selectedIface
                bulkOutEndpoint = selectedOut
                connectedDeviceName = dev.deviceName
                state = TransportConnectionState.CONNECTED
                TransportResult.ok(Unit)
            }
        }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            closeConnectionUnlocked()
            state = TransportConnectionState.DISCONNECTED
        }
    }

    private fun closeConnectionUnlocked() {
        val iface = usbInterface
        val conn = connection
        usbInterface = null
        bulkOutEndpoint = null
        connection = null
        connectedDeviceName = null
        runCatching {
            if (iface != null) conn?.releaseInterface(iface)
            conn?.close()
        }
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
                val conn = connection
                val endpoint = bulkOutEndpoint
                if (conn == null || endpoint == null) {
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED))
                }
                state = TransportConnectionState.BUSY
                val chunkSize = 4096
                val perChunkTimeout = timeoutMs.toInt().coerceIn(1_000, 10_000)
                var offset = 0
                var zeroWriteStreak = 0

                while (offset < data.size) {
                    if (cancelled.get()) {
                        state = TransportConnectionState.CONNECTED
                        return@withLock TransportResult.fail(
                            PrinterDiagnostic(TroubleshootCode.PARTIAL_PRINT, "প্রেরিত: $offset / ${data.size} বাইট")
                        )
                    }
                    val chunk = data.copyOfRange(offset, minOf(offset + chunkSize, data.size))
                    val sent = conn.bulkTransfer(endpoint, chunk, chunk.size, perChunkTimeout)
                    if (sent < 0) {
                        state = TransportConnectionState.ERROR
                        return@withLock TransportResult.fail(
                            PrinterDiagnostic(
                                if (offset > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.INCOMPLETE_TRANSMISSION,
                                "USB ট্রান্সফার ব্যর্থ ($offset / ${data.size} বাইট)"
                            )
                        )
                    }
                    if (sent == 0) {
                        zeroWriteStreak++
                        if (zeroWriteStreak >= MAX_CONSECUTIVE_ZERO_WRITES) {
                            state = TransportConnectionState.ERROR
                            return@withLock TransportResult.fail(
                                PrinterDiagnostic(
                                    if (offset > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.DEVICE_BUSY,
                                    "USB প্রিন্টার সাড়া দিচ্ছে না (0 বাইট প্রেরিত, $offset / ${data.size})"
                                )
                            )
                        }
                        continue
                    }
                    zeroWriteStreak = 0
                    offset += sent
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
    }

    companion object {
        const val MAX_CONSECUTIVE_ZERO_WRITES = 5
    }
}
