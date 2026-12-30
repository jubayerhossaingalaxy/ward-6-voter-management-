package com.example.printer.domain

/**
 * Passive, non-destructive printer identity resolver.
 * Never probes unknown devices with arbitrary bytes.
 */
object PrinterIdentityResolver {

    fun resolve(
        rawName: String,
        transport: PrinterTransportType,
        usbVendorId: Int? = null,
        usbProductId: Int? = null,
        serviceUuids: List<String> = emptyList(),
        hostAddress: String? = null,
        port: Int? = null,
        macPrefix: String? = null,
        packageName: String? = null
    ): PrinterIdentity {
        val base = PrinterIdentity(
            rawName = rawName.ifBlank { "অজানা প্রিন্টার" },
            usbVendorId = usbVendorId,
            usbProductId = usbProductId,
            serviceUuids = serviceUuids.map { it.lowercase() },
            hostAddress = hostAddress,
            port = port,
            macPrefix = macPrefix?.uppercase(),
            packageName = packageName
        )

        val matched = PrinterCompatibilityDatabase.matchSignature(base)
        val usbBrand = when (usbVendorId) {
            0x04B8 -> "Epson"
            0x0519 -> "Star Micronics"
            0x1504 -> "Bixolon"
            0x0A5F -> "Zebra"
            0x1203 -> "TSC"
            0x03F0 -> "HP"
            0x04A9 -> "Canon"
            0x04F9 -> "Brother"
            0x0483, 0x0416, 0x1FC9 -> "POS Thermal (Generic MCU)"
            else -> null
        }

        val inferredBrand = matched?.brand ?: usbBrand ?: when {
            transport == PrinterTransportType.ANDROID_SYSTEM_PRINT -> "Android সিস্টেম প্রিন্ট"
            rawName.contains("hp", ignoreCase = true) -> "HP"
            rawName.contains("canon", ignoreCase = true) -> "Canon"
            rawName.contains("brother", ignoreCase = true) -> "Brother"
            rawName.contains("epson", ignoreCase = true) -> "Epson"
            rawName.contains("zebra", ignoreCase = true) -> "Zebra"
            rawName.contains("bixolon", ignoreCase = true) -> "Bixolon"
            rawName.contains("xprinter", ignoreCase = true) -> "Xprinter"
            else -> null
        }

        val inferredModel = matched?.modelPattern ?: rawName.takeIf { it.isNotBlank() }

        return base.copy(
            manufacturer = inferredBrand,
            model = inferredModel
        )
    }
}
