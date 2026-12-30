package com.example.printer.domain

/**
 * Resolves printer protocol strictly from documented identifiers, signatures, and transports.
 * Never assumes every Bluetooth or BLE device speaks ESC/POS.
 */
object PrinterProtocolResolver {

    fun resolve(identity: PrinterIdentity, transport: PrinterTransportType): PrinterProtocol {
        if (transport == PrinterTransportType.ANDROID_SYSTEM_PRINT) {
            return PrinterProtocol.SYSTEM_PRINT_SERVICE
        }

        val signature = PrinterCompatibilityDatabase.matchSignature(identity)
        if (signature != null) {
            return signature.protocol
        }

        // BLE requires a documented printer GATT service UUID before assuming ESC/POS.
        if (transport == PrinterTransportType.BLUETOOTH_BLE) {
            val hasKnownBleService = identity.serviceUuids.any {
                it in PrinterCompatibilityDatabase.KNOWN_BLE_PRINTER_SERVICES
            }
            return if (hasKnownBleService) PrinterProtocol.ESC_POS else PrinterProtocol.UNKNOWN
        }

        // Network services with IPP/IPPS or explicit port 9100
        if (transport == PrinterTransportType.WIFI_NETWORK) {
            return when {
                identity.port == 631 -> PrinterProtocol.IPP_PDF
                identity.port == 9100 -> PrinterProtocol.RAW_JETDIRECT
                identity.rawName.contains("_ipp", ignoreCase = true) -> PrinterProtocol.IPP_PDF
                else -> PrinterProtocol.UNKNOWN
            }
        }

        // Bluetooth Classic: only classify as ESC/POS if SPP UUID explicitly advertised AND name doesn't indicate audio/other device
        if (transport == PrinterTransportType.BLUETOOTH_CLASSIC) {
            val lower = identity.rawName.lowercase()
            val clearlyNonPrinter = listOf("headphone", "speaker", "audio", "buds", "airpods", "watch", "car ", "tv")
                .any { lower.contains(it) }
            if (clearlyNonPrinter) return PrinterProtocol.UNKNOWN

            val hasSpp = identity.serviceUuids.any { it.equals(PrinterCompatibilityDatabase.SPP_UUID, ignoreCase = true) }
            val hasThermalHint = listOf("printer", "thermal", "pos", "receipt", "bt-", "mtp", "rpp")
                .any { lower.contains(it) }
            return if (hasSpp && hasThermalHint) PrinterProtocol.ESC_POS else PrinterProtocol.UNKNOWN
        }

        // USB OTG: Printer class already filtered by UsbPrinterTransport, still require signature or safe fallback
        return PrinterProtocol.UNKNOWN
    }
}
