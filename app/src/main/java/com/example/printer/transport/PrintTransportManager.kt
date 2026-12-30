package com.example.printer.transport

import android.content.Context
import com.example.printer.domain.PrinterTransportType

class PrintTransportManager(context: Context) {
    private val appContext = context.applicationContext

    val bluetoothClassic: BluetoothClassicTransport = BluetoothClassicTransport(appContext)
    val bluetoothBle: BluetoothBleTransport = BluetoothBleTransport(appContext)
    val usb: UsbPrinterTransport = UsbPrinterTransport(appContext)
    val network: NetworkPrinterTransport = NetworkPrinterTransport(appContext)
    val systemPrint: AndroidSystemPrintTransport = AndroidSystemPrintTransport(appContext)

    private val transports: Map<PrinterTransportType, PrintTransport> = mapOf(
        PrinterTransportType.BLUETOOTH_CLASSIC to bluetoothClassic,
        PrinterTransportType.BLUETOOTH_BLE to bluetoothBle,
        PrinterTransportType.USB_OTG to usb,
        PrinterTransportType.WIFI_NETWORK to network,
        PrinterTransportType.ANDROID_SYSTEM_PRINT to systemPrint
    )

    fun get(type: PrinterTransportType): PrintTransport =
        transports[type] ?: systemPrint

    fun all(): List<PrintTransport> = transports.values.toList()

    suspend fun disconnectAll() {
        transports.values.forEach { runCatching { it.disconnect() } }
    }
}
