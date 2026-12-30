package com.example.printer.transport

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterCapabilityDetector
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterIdentifierMasker
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocolResolver
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

class UsbPrinterTransport(private val context: Context) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.USB_OTG
    private val usbManager: UsbManager?
        get() = context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private var connection: UsbDeviceConnection? = null
    private var usbInterface: UsbInterface? = null
    private var bulkOutEndpoint: UsbEndpoint? = null
    private var state = TransportConnectionState.DISCONNECTED
    private val cancelled = AtomicBoolean(false)

    private fun isPrinterClassDevice(device: UsbDevice): Boolean {
        for (i in 0 until device.interfaceCount) {
            if (device.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_PRINTER) return true
        }
        return false
    }

    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> =
        withContext(Dispatchers.IO) {
            val manager = usbManager ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "USB Host সুবিধা পাওয়া যায়নি।")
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
            cancelled.set(false)
            val manager = usbManager ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND)
            )
            val dev = manager.deviceList.values.firstOrNull { it.deviceName == printer.deviceIdentifier }
                ?: return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND))

            if (!manager.hasPermission(dev)) {
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_IMMUTABLE
                } else 0
                val pi = PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
                    flags
                )
                runCatching { manager.requestPermission(dev, pi) }
                return@withContext TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED, "USB প্রিন্টারের অনুমতি অনুমোদন করে পুনরায় যুক্ত করুন।")
                )
            }

            disconnect()
            var selectedIface: UsbInterface? = null
            var selectedOut: UsbEndpoint? = null
            for (i in 0 until dev.interfaceCount) {
                val iface = dev.getInterface(i)
                if (iface.interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                    for (e in 0 until iface.endpointCount) {
                        val ep = iface.getEndpoint(e)
                        if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                            ep.direction == UsbConstants.USB_DIR_OUT
                        ) {
                            selectedIface = iface
                            selectedOut = ep
                            break
                        }
                    }
                }
            }
            if (selectedIface == null || selectedOut == null) {
                state = TransportConnectionState.ERROR
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_PROTOCOL))
            }
            val conn = manager.openDevice(dev) ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(TroubleshootCode.DEVICE_BUSY)
            )
            if (!conn.claimInterface(selectedIface, true)) {
                conn.close()
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.DEVICE_BUSY))
            }
            connection = conn
            usbInterface = selectedIface
            bulkOutEndpoint = selectedOut
            state = TransportConnectionState.CONNECTED
            TransportResult.ok(Unit)
        }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        runCatching {
            usbInterface?.let { connection?.releaseInterface(it) }
            connection?.close()
        }
        connection = null
        usbInterface = null
        bulkOutEndpoint = null
        state = TransportConnectionState.DISCONNECTED
    }

    override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> =
        withContext(Dispatchers.IO) {
            val conn = connection
            val endpoint = bulkOutEndpoint
            if (conn == null || endpoint == null) {
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED))
            }
            state = TransportConnectionState.BUSY
            val chunkSize = 4096
            var offset = 0
            while (offset < data.size) {
                if (cancelled.get()) {
                    state = TransportConnectionState.CONNECTED
                    return@withContext TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.PARTIAL_PRINT, "প্রেরিত: $offset / ${data.size} বাইট")
                    )
                }
                val chunk = data.copyOfRange(offset, minOf(offset + chunkSize, data.size))
                val sent = conn.bulkTransfer(endpoint, chunk, chunk.size, timeoutMs.toInt().coerceAtLeast(1000))
                if (sent < 0) {
                    state = TransportConnectionState.ERROR
                    return@withContext TransportResult.fail(
                        PrinterDiagnostic(
                            if (offset > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.INCOMPLETE_TRANSMISSION,
                            "USB ট্রান্সফার ব্যর্থ ($offset / ${data.size} বাইট)"
                        )
                    )
                }
                offset += sent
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

    companion object {
        const val ACTION_USB_PERMISSION = "com.example.printer.USB_PERMISSION"
    }
}
