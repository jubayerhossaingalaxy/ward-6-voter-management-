package com.example.printer.engine

import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.driver.PrinterDriverFactory
import com.example.printer.transport.PrintTransportManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ActiveConnectionState(
    val printer: DiscoveredPrinter? = null,
    val driverId: String? = null,
    val isDirectSocketConnected: Boolean = false,
    val isSystemPrintMode: Boolean = false,
    val statusTextBn: String = "কোনো প্রিন্টার সংযুক্ত নেই",
    val lastDiagnostic: PrinterDiagnostic? = null
)

class PrinterConnectionManager(
    private val transportManager: PrintTransportManager,
    private val driverFactory: PrinterDriverFactory
) {
    private val connectionMutex = Mutex()
    private val _connectionState = MutableStateFlow(ActiveConnectionState())
    val connectionState: StateFlow<ActiveConnectionState> = _connectionState.asStateFlow()

    suspend fun connect(
        printer: DiscoveredPrinter,
        overrideDriverId: String? = null
    ): Result<ActiveConnectionState> = connectionMutex.withLock {
        if (printer.transport != PrinterTransportType.ANDROID_SYSTEM_PRINT &&
            (printer.compatibility == CompatibilityLevel.UNSUPPORTED ||
                printer.compatibility == CompatibilityLevel.UNKNOWN ||
                printer.protocol == PrinterProtocol.UNKNOWN)
        ) {
            val diag = PrinterDiagnostic(
                TroubleshootCode.UNSUPPORTED_PROTOCOL,
                "অজানা বা অসমর্থিত ডিভাইসে সরাসরি সংযোগ করা যাবে না; Android সিস্টেম প্রিন্ট ব্যবহার করুন।"
            )
            _connectionState.value = ActiveConnectionState(
                printer = printer,
                driverId = "driver_android_system_print",
                isDirectSocketConnected = false,
                statusTextBn = diag.code.titleBn,
                lastDiagnostic = diag
            )
            return@withLock Result.failure(IllegalStateException(diag.detail))
        }

        val selectedDriverId = overrideDriverId
            ?: printer.recommendedDriverId
            ?: driverFactory.selectBestDriver(printer).driverId
        val driver = driverFactory.resolveDriver(selectedDriverId)
            ?: return@withLock Result.failure(IllegalStateException("ড্রাইভার পাওয়া যায়নি: $selectedDriverId"))

        if (printer.transport == PrinterTransportType.ANDROID_SYSTEM_PRINT) {
            val state = ActiveConnectionState(
                printer = printer,
                driverId = driver.driverId,
                isDirectSocketConnected = false, // Honesty rule: OS Print is NOT a direct socket
                isSystemPrintMode = true,
                statusTextBn = "Android সিস্টেম প্রিন্ট প্রস্তুত (সরাসরি সকেট সংযোগ নয়)"
            )
            _connectionState.value = state
            return@withLock Result.success(state)
        }

        val res = driver.connect(printer)
        return@withLock if (res.isSuccess) {
            val state = ActiveConnectionState(
                printer = printer,
                driverId = driver.driverId,
                isDirectSocketConnected = true,
                isSystemPrintMode = false,
                statusTextBn = "${printer.displayName} সংযুক্ত (${driver.driverNameBn})"
            )
            _connectionState.value = state
            Result.success(state)
        } else {
            val diag = res.diagnostic ?: PrinterDiagnostic(TroubleshootCode.CONNECTION_TIMEOUT)
            _connectionState.value = ActiveConnectionState(
                printer = printer,
                driverId = driver.driverId,
                isDirectSocketConnected = false,
                statusTextBn = diag.code.titleBn,
                lastDiagnostic = diag
            )
            Result.failure(IllegalStateException(diag.code.explanationBn))
        }
    }

    suspend fun reconnectLast(): Result<ActiveConnectionState> = connectionMutex.withLock {
        val current = _connectionState.value.printer
            ?: return@withLock Result.failure(IllegalStateException("পুনঃসংযোগের জন্য কোনো প্রিন্টার নেই।"))
        if (current.transport == PrinterTransportType.ANDROID_SYSTEM_PRINT) {
            return@withLock Result.success(_connectionState.value)
        }
        val driverId = _connectionState.value.driverId
            ?: return@withLock Result.failure(IllegalStateException("পুনঃসংযোগের জন্য ড্রাইভার নেই।"))
        val driver = driverFactory.resolveDriver(driverId)
            ?: return@withLock Result.failure(IllegalStateException("ড্রাইভার পাওয়া যায়নি: $driverId"))
        val res = driver.recoverConnection(current)
        return@withLock if (res.isSuccess) {
            val updated = _connectionState.value.copy(
                isDirectSocketConnected = true,
                statusTextBn = "${current.displayName} পুনরায় সংযুক্ত",
                lastDiagnostic = null
            )
            _connectionState.value = updated
            Result.success(updated)
        } else {
            val diag = res.diagnostic ?: PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED)
            _connectionState.value = _connectionState.value.copy(
                isDirectSocketConnected = false,
                statusTextBn = diag.code.titleBn,
                lastDiagnostic = diag
            )
            Result.failure(IllegalStateException(diag.code.explanationBn))
        }
    }

    suspend fun disconnect() = connectionMutex.withLock {
        transportManager.disconnectAll()
        _connectionState.value = ActiveConnectionState()
    }
}
