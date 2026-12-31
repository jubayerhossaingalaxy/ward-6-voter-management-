package com.example.printer.transport

import android.content.Context
import com.example.printer.domain.PrinterTransportType

class PrintTransportManager(
    context: Context,
    allowLoopbackForTesting: Boolean = false,
    customTransports: Map<PrinterTransportType, PrintTransport> = emptyMap()
) {
    private val appContext = context.applicationContext

    val bluetoothClassic: BluetoothClassicTransport = BluetoothClassicTransport(appContext)
    val bluetoothBle: BluetoothBleTransport = BluetoothBleTransport(appContext)
    val usb: UsbPrinterTransport = UsbPrinterTransport(appContext)
    val network: NetworkPrinterTransport = NetworkPrinterTransport(appContext, allowLoopbackForTesting)
    val systemPrint: AndroidSystemPrintTransport = AndroidSystemPrintTransport(appContext)

    private val transports: Map<PrinterTransportType, PrintTransport> = mapOf(
        PrinterTransportType.BLUETOOTH_CLASSIC to (customTransports[PrinterTransportType.BLUETOOTH_CLASSIC] ?: bluetoothClassic),
        PrinterTransportType.BLUETOOTH_BLE to (customTransports[PrinterTransportType.BLUETOOTH_BLE] ?: bluetoothBle),
        PrinterTransportType.USB_OTG to (customTransports[PrinterTransportType.USB_OTG] ?: usb),
        PrinterTransportType.WIFI_NETWORK to (customTransports[PrinterTransportType.WIFI_NETWORK] ?: network),
        PrinterTransportType.ANDROID_SYSTEM_PRINT to (customTransports[PrinterTransportType.ANDROID_SYSTEM_PRINT] ?: systemPrint)
    )

    fun get(type: PrinterTransportType): PrintTransport =
        transports[type] ?: systemPrint

    fun all(): List<PrintTransport> = transports.values.toList()

    suspend fun disconnectAll() {
        transports.values.forEach { runCatching { it.disconnect() } }
    }
}
