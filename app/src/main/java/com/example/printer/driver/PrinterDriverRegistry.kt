package com.example.printer.driver

import android.content.Context
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.DriverSelectionResult
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.renderer.UniversalPrintRenderer
import com.example.printer.transport.PrintTransportManager

/**
 * Capability-based plugin registry of verified drivers.
 * New manufacturer SDK integrations can be registered dynamically via register().
 */
class PrinterDriverRegistry {
    private val drivers = linkedMapOf<String, PrinterDriver>()

    fun register(driver: PrinterDriver) {
        drivers[driver.driverId] = driver
    }

    fun getById(driverId: String): PrinterDriver? = drivers[driverId]

    fun all(): List<PrinterDriver> = drivers.values.toList()

    fun candidatesFor(printer: DiscoveredPrinter): List<PrinterDriver> =
        drivers.values.filter { it.supportsDevice(printer) }
}

class PrinterDriverFactory(
    context: Context,
    transportManager: PrintTransportManager,
    renderer: UniversalPrintRenderer
) {
    val registry: PrinterDriverRegistry = PrinterDriverRegistry().apply {
        register(EscPosDriver(transportManager, renderer, PrinterTransportType.BLUETOOTH_CLASSIC))
        register(EscPosDriver(transportManager, renderer, PrinterTransportType.BLUETOOTH_BLE))
        register(EscPosDriver(transportManager, renderer, PrinterTransportType.USB_OTG))
        register(EscPosDriver(transportManager, renderer, PrinterTransportType.WIFI_NETWORK))
        register(TsplDriver(transportManager, renderer))
        register(ZplDriver(transportManager, renderer))
        register(CpclDriver(transportManager, renderer))
        register(ManufacturerShareDriver(context.applicationContext, renderer))
        register(AndroidSystemPrintDriver(context.applicationContext, renderer))
    }

    fun selectBestDriver(printer: DiscoveredPrinter): DriverSelectionResult {
        val candidates = registry.candidatesFor(printer)
        val systemFallback = registry.getById("driver_android_system_print")

        if (printer.compatibility == CompatibilityLevel.UNSUPPORTED ||
            printer.compatibility == CompatibilityLevel.UNKNOWN ||
            printer.protocol == PrinterProtocol.UNKNOWN
        ) {
            return DriverSelectionResult(
                driverId = systemFallback?.driverId ?: "driver_android_system_print",
                protocol = printer.protocol,
                compatibility = printer.compatibility,
                candidates = listOfNotNull(systemFallback?.driverId),
                explanationBn = "অজানা বা অসমর্থিত প্রোটোকলে কোনো ঝুঁকিপূর্ণ কমান্ড পাঠানো হবে না; Android সিস্টেম প্রিন্ট বা PDF বিকল্প নির্বাচন করা হয়েছে।"
            )
        }

        val chosen = candidates.firstOrNull { it.protocol == printer.protocol }
            ?: candidates.firstOrNull()
            ?: systemFallback!!

        return DriverSelectionResult(
            driverId = chosen.driverId,
            protocol = chosen.protocol,
            compatibility = printer.compatibility,
            candidates = (candidates.map { it.driverId } + listOfNotNull(systemFallback?.driverId)).distinct(),
            explanationBn = "${chosen.driverNameBn} স্বয়ংক্রিয়ভাবে নির্বাচন করা হয়েছে।"
        )
    }

    fun resolveDriver(driverId: String): PrinterDriver? = registry.getById(driverId)
}
