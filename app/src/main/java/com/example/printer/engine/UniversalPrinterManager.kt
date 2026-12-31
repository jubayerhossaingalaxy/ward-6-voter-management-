package com.example.printer.engine

import android.content.Context
import com.example.core.database.PrintHistoryEntity
import com.example.core.database.WardDatabase
import com.example.printer.data.PrinterProfileRepository
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.VerifiedPrinterProfile
import com.example.printer.driver.DriverOperationResult
import com.example.printer.driver.PrinterDriver
import com.example.printer.driver.PrinterDriverFactory
import com.example.printer.renderer.UniversalPrintRenderer
import com.example.printer.transport.PrintTransport
import com.example.printer.transport.PrintTransportManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Top-level façade for the Universal Plug & Play Printer Engine.
 */
class UniversalPrinterManager(
    context: Context,
    database: WardDatabase,
    allowLoopbackForTesting: Boolean = false,
    customTransports: Map<PrinterTransportType, PrintTransport> = emptyMap(),
    retryDelayMs: Long = 300L
) {
    private val appContext = context.applicationContext

    val profileRepository = PrinterProfileRepository(database)
    val transportManager = PrintTransportManager(appContext, allowLoopbackForTesting, customTransports)
    val renderer = UniversalPrintRenderer(appContext)
    val driverFactory = PrinterDriverFactory(appContext, transportManager, renderer)
    val discoveryEngine = PrinterDiscoveryEngine(transportManager, driverFactory, profileRepository)
    val connectionManager = PrinterConnectionManager(transportManager, driverFactory)
    val jobCoordinator = PrintJobCoordinator(driverFactory, profileRepository, retryDelayMs)

    val connectionState: StateFlow<ActiveConnectionState> = connectionManager.connectionState
    val jobQueue: StateFlow<List<PrintJob>> = jobCoordinator.queue
    val isQueuePaused: StateFlow<Boolean> = jobCoordinator.isQueuePaused
    val savedProfiles: Flow<List<VerifiedPrinterProfile>> = profileRepository.profiles
    val printHistory: Flow<List<PrintHistoryEntity>> = profileRepository.history

    fun allDrivers(): List<PrinterDriver> = driverFactory.registry.all()

    suspend fun discoverPrinters(
        enabledTransports: Set<PrinterTransportType> = PrinterTransportType.entries.toSet()
    ): DiscoverySummary = discoveryEngine.discoverAll(enabledTransports)

    suspend fun connectPrinter(
        printer: DiscoveredPrinter,
        overrideDriverId: String? = null
    ): Result<ActiveConnectionState> = connectionManager.connect(printer, overrideDriverId)

    suspend fun reconnect(): Result<ActiveConnectionState> = connectionManager.reconnectLast()

    suspend fun disconnect() = connectionManager.disconnect()

    suspend fun runTestPrint(printer: DiscoveredPrinter, overrideDriverId: String? = null): DriverOperationResult<String> {
        val driverId = overrideDriverId ?: printer.recommendedDriverId ?: driverFactory.selectBestDriver(printer).driverId
        val driver = driverFactory.resolveDriver(driverId)
            ?: driverFactory.resolveDriver("driver_android_system_print")!!
        return driver.testPrint(printer)
    }

    suspend fun renameProfile(id: Long, newName: String) = profileRepository.renameProfile(id, newName)

    suspend fun cancelJob(jobId: String) = jobCoordinator.cancelJob(jobId)

    fun pauseQueue() = jobCoordinator.pauseQueue()

    fun resumeQueue() = jobCoordinator.resumeQueue()

    suspend fun retryJob(jobId: String, activityContext: Context? = null): PrintJob? =
        jobCoordinator.retryJob(jobId, activityContext)

    fun clearCompletedJobs() = jobCoordinator.clearCompleted()

    suspend fun saveVerifiedProfile(
        printer: DiscoveredPrinter,
        driverId: String,
        paperWidthMm: Int = printer.capabilities.paperWidthMm,
        testSucceeded: Boolean = false
    ): Long {
        val driver = driverFactory.resolveDriver(driverId)
        val safePaperMm = paperWidthMm.coerceIn(48, 210)
        val printablePx = if (safePaperMm <= 58) 384 else if (safePaperMm <= 80) 576 else 595
        val status = if (testSucceeded) {
            CompatibilityLevel.FULLY_VERIFIED
        } else {
            printer.compatibility
        }
        return profileRepository.saveProfile(
            VerifiedPrinterProfile(
                displayName = printer.displayName.trim().ifBlank { "সংরক্ষিত প্রিন্টার" }.take(48),
                brand = printer.identity.manufacturer ?: "অজানা",
                model = printer.identity.model ?: printer.displayName,
                deviceIdentifier = printer.deviceIdentifier,
                maskedIdentifier = printer.maskedIdentifier,
                transport = printer.transport,
                protocol = driver?.protocol ?: printer.protocol,
                driverId = driverId,
                driverVersion = driver?.driverVersion ?: "1.0.0",
                paperWidthMm = safePaperMm,
                printableWidthPx = printablePx,
                dpi = printer.capabilities.dpi,
                supportedCommands = printer.capabilities.supportedCommands,
                supportsImageRaster = printer.capabilities.supportsMonochromeRaster,
                bengaliRenderingMode = printer.capabilities.bengaliRenderingMode,
                verificationStatus = status,
                lastSuccessfulTestAt = if (testSucceeded) System.currentTimeMillis() else null
            ),
            setAsDefault = testSucceeded
        )
    }

    suspend fun submitJob(
        input: PrintDocumentInput,
        printer: DiscoveredPrinter?,
        overrideDriverId: String? = null,
        availablePrinters: List<DiscoveredPrinter> = emptyList(),
        activityContext: Context? = null,
        actorUid: String = "local",
        savePdfOnly: Boolean = false
    ): PrintJob = jobCoordinator.enqueueAndExecute(
        input = input,
        printer = printer,
        overrideDriverId = overrideDriverId,
        availablePrinters = availablePrinters,
        activityContext = activityContext,
        actorUid = actorUid,
        savePdfOnly = savePdfOnly
    )
}
