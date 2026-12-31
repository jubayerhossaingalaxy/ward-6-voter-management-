package com.example.printer.engine

import com.example.printer.data.PrinterProfileRepository
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterCapabilityDetector
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.driver.PrinterDriverFactory
import com.example.printer.transport.PrintTransportManager
import com.example.printer.transport.TransportResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class DiscoverySummary(
    val printers: List<DiscoveredPrinter>,
    val diagnostics: List<PrinterDiagnostic>
)

class PrinterDiscoveryEngine(
    private val transportManager: PrintTransportManager,
    private val driverFactory: PrinterDriverFactory,
    private val profileRepository: PrinterProfileRepository
) {
    suspend fun discoverAll(
        enabledTransports: Set<PrinterTransportType> = PrinterTransportType.entries.toSet()
    ): DiscoverySummary = coroutineScope {
        val savedProfiles = profileRepository.getProfilesOnce().associateBy { it.deviceIdentifier }
        val results = transportManager.all()
            .filter { it.transportType in enabledTransports }
            .map { transport ->
                async {
                    runCatching { transport.discover() }.getOrElse { err ->
                        TransportResult.fail(
                            PrinterDiagnostic(
                                TroubleshootCode.PRINTER_NOT_FOUND,
                                "${transport.transportType.labelBn} স্ক্যান ব্যর্থ: ${err.message.orEmpty()}"
                            )
                        )
                    }
                }
            }
            .awaitAll()

        val diagnostics = results.mapNotNull { it.diagnostic }
        val rawPrinters = results.flatMap { it.value.orEmpty() }
            .distinctBy { "${it.transport.name}:${it.deviceIdentifier}" }

        val enriched = rawPrinters.map { printer ->
            val saved = savedProfiles[printer.deviceIdentifier]
            val (caps, compat) = PrinterCapabilityDetector.detect(
                identity = printer.identity,
                transport = printer.transport,
                protocol = printer.protocol,
                savedProfile = saved
            )
            val withCaps = printer.copy(
                capabilities = caps,
                compatibility = compat,
                isPairedOrSaved = printer.isPairedOrSaved || saved != null
            )
            val driverChoice = driverFactory.selectBestDriver(withCaps)
            withCaps.copy(
                recommendedDriverId = saved?.driverId ?: driverChoice.driverId,
                candidateDriverIds = driverChoice.candidates,
                notesBn = withCaps.notesBn.ifBlank { driverChoice.explanationBn }
            )
        }.sortedBy { it.compatibility.ordinal }

        DiscoverySummary(printers = enriched, diagnostics = diagnostics)
    }
}
