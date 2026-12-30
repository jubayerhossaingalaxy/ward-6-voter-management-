package com.example.printer.engine

import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.FallbackRoute
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType

/**
 * Deterministic 5-step fallback order required by specification:
 * 1. Existing Android Print Service
 * 2. Compatible manufacturer print application via sharing
 * 3. Verified supported direct printer driver
 * 4. Manual printer profile selection
 * 5. Save as PDF
 */
object PrintFallbackManager {

    val orderedRoutes: List<FallbackRoute> = listOf(
        FallbackRoute.ANDROID_SYSTEM_PRINT,
        FallbackRoute.MANUFACTURER_SHARE_APP,
        FallbackRoute.VERIFIED_DIRECT_DRIVER,
        FallbackRoute.MANUAL_PROFILE_SELECTION,
        FallbackRoute.SAVE_AS_PDF
    )

    fun resolveFallbackChain(
        selectedPrinter: DiscoveredPrinter?,
        availablePrinters: List<DiscoveredPrinter>
    ): List<FallbackRoute> {
        val routes = mutableListOf<FallbackRoute>()
        val hasSystemService = availablePrinters.any {
            it.transport == PrinterTransportType.ANDROID_SYSTEM_PRINT &&
                it.protocol == PrinterProtocol.SYSTEM_PRINT_SERVICE
        }
        val hasManufacturerApp = availablePrinters.any {
            it.protocol == PrinterProtocol.MANUFACTURER_SDK && it.identity.packageName != null
        }
        val hasVerifiedDirect = selectedPrinter != null &&
            selectedPrinter.compatibility in setOf(
                CompatibilityLevel.FULLY_VERIFIED,
                CompatibilityLevel.PROTOCOL_COMPATIBLE,
                CompatibilityLevel.PARTIALLY_SUPPORTED
            ) && selectedPrinter.transport != PrinterTransportType.ANDROID_SYSTEM_PRINT

        if (hasSystemService) routes.add(FallbackRoute.ANDROID_SYSTEM_PRINT)
        if (hasManufacturerApp) routes.add(FallbackRoute.MANUFACTURER_SHARE_APP)
        if (hasVerifiedDirect) routes.add(FallbackRoute.VERIFIED_DIRECT_DRIVER)
        routes.add(FallbackRoute.MANUAL_PROFILE_SELECTION)
        routes.add(FallbackRoute.SAVE_AS_PDF)
        return routes.sortedBy { it.priority }
    }

    fun recommendedRouteFor(printer: DiscoveredPrinter?): FallbackRoute {
        if (printer == null) return FallbackRoute.SAVE_AS_PDF
        return when (printer.compatibility) {
            CompatibilityLevel.FULLY_VERIFIED,
            CompatibilityLevel.PROTOCOL_COMPATIBLE,
            CompatibilityLevel.PARTIALLY_SUPPORTED -> {
                if (printer.transport == PrinterTransportType.ANDROID_SYSTEM_PRINT) {
                    FallbackRoute.ANDROID_SYSTEM_PRINT
                } else {
                    FallbackRoute.VERIFIED_DIRECT_DRIVER
                }
            }
            CompatibilityLevel.SYSTEM_PRINT_SUPPORTED -> FallbackRoute.ANDROID_SYSTEM_PRINT
            CompatibilityLevel.MANUFACTURER_DRIVER_REQUIRED -> FallbackRoute.MANUFACTURER_SHARE_APP
            CompatibilityLevel.MANUAL_CONFIGURATION_REQUIRED -> FallbackRoute.MANUAL_PROFILE_SELECTION
            CompatibilityLevel.UNSUPPORTED,
            CompatibilityLevel.UNKNOWN -> FallbackRoute.ANDROID_SYSTEM_PRINT
        }
    }
}
