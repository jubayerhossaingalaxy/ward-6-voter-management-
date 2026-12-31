package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.WardDatabase
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrintJobState
import com.example.printer.domain.PrinterCapabilities
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.engine.UniversalPrinterManager
import com.example.printer.transport.PrintTransport
import com.example.printer.transport.TransportConnectionState
import com.example.printer.transport.TransportResult
import com.example.printer.transport.TransportStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrintQueueAndCoordinatorTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private class FakeDirectTransport(
        override val transportType: PrinterTransportType,
        private val writeDelayMs: Long = 0L,
        private val failFirstWith: TroubleshootCode? = null,
        private val alwaysFailWith: TroubleshootCode? = null,
        private val throwOnDiscover: Boolean = false,
        private val discoverDevices: List<DiscoveredPrinter> = emptyList()
    ) : PrintTransport {
        val writeCount = AtomicInteger(0)
        val recoverCount = AtomicInteger(0)
        val maxConcurrentWrites = AtomicInteger(0)
        private val activeWrites = AtomicInteger(0)
        private val firstFailConsumed = AtomicBoolean(false)
        @Volatile private var connected = true

        override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> {
            if (throwOnDiscover) throw RuntimeException("Simulated discovery crash")
            return TransportResult.ok(discoverDevices)
        }

        override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> {
            connected = true
            return TransportResult.ok(Unit)
        }

        override suspend fun disconnect() {
            connected = false
        }

        override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> {
            val concurrent = activeWrites.incrementAndGet()
            maxConcurrentWrites.updateAndGet { maxOf(it, concurrent) }
            try {
                if (writeDelayMs > 0) delay(writeDelayMs)
                writeCount.incrementAndGet()
                alwaysFailWith?.let { return TransportResult.fail(PrinterDiagnostic(it)) }
                if (failFirstWith != null && firstFailConsumed.compareAndSet(false, true)) {
                    return TransportResult.fail(PrinterDiagnostic(failFirstWith))
                }
                return TransportResult.ok(data.size)
            } finally {
                activeWrites.decrementAndGet()
            }
        }

        override suspend fun status(): TransportStatus = TransportStatus(
            state = if (connected) TransportConnectionState.CONNECTED else TransportConnectionState.DISCONNECTED
        )

        override suspend fun recover(printer: DiscoveredPrinter): TransportResult<Unit> {
            recoverCount.incrementAndGet()
            connected = true
            return TransportResult.ok(Unit)
        }

        override fun cancel() = Unit
    }

    private fun thermalPrinter(transport: PrinterTransportType = PrinterTransportType.BLUETOOTH_CLASSIC) =
        DiscoveredPrinter(
            id = "fake_xp58",
            displayName = "XP-58 Fake Test",
            deviceIdentifier = "AA:BB:CC:DD:EE:01",
            maskedIdentifier = "AA:BB:**:**:EE:01",
            transport = transport,
            identity = PrinterIdentityResolver.resolve("XP-58", transport),
            protocol = PrinterProtocol.ESC_POS,
            compatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE,
            capabilities = PrinterCapabilities(paperWidthMm = 58, printableWidthPx = 384),
            recommendedDriverId = "driver_escpos_${transport.name.lowercase()}"
        )

    @Test
    fun queue_executesSequentiallyAndPreventsDuplicateActiveDocumentId() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java).allowMainThreadQueries().build()
        val fakeBt = FakeDirectTransport(PrinterTransportType.BLUETOOTH_CLASSIC, writeDelayMs = 40L)
        val mgr = UniversalPrinterManager(
            context = context,
            database = db,
            customTransports = mapOf(PrinterTransportType.BLUETOOTH_CLASSIC to fakeBt),
            retryDelayMs = 10L
        )
        try {
            val printer = thermalPrinter()
            val results = listOf(
                async {
                    mgr.submitJob(PrintDocumentInput("doc_A", "A", PrintDocumentType.BENGALI_TEXT, "ক"), printer)
                },
                async {
                    mgr.submitJob(PrintDocumentInput("doc_B", "B", PrintDocumentType.BENGALI_TEXT, "খ"), printer)
                },
                async {
                    // Duplicate doc_A while doc_A might still be active
                    mgr.submitJob(PrintDocumentInput("doc_A", "A-dup", PrintDocumentType.BENGALI_TEXT, "ক"), printer)
                }
            ).awaitAll()

            // Must NEVER overlap writes on shared transport!
            assertEquals(1, fakeBt.maxConcurrentWrites.get())
            assertTrue(results.count { it.state == PrintJobState.COMPLETED } >= 2)

            mgr.clearCompletedJobs()
            assertTrue(mgr.jobQueue.value.isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun queue_autoRetriesTransientDeviceBusyAndSucceeds() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java).allowMainThreadQueries().build()
        val fakeBt = FakeDirectTransport(
            PrinterTransportType.BLUETOOTH_CLASSIC,
            failFirstWith = TroubleshootCode.DEVICE_BUSY
        )
        val mgr = UniversalPrinterManager(
            context = context,
            database = db,
            customTransports = mapOf(PrinterTransportType.BLUETOOTH_CLASSIC to fakeBt),
            retryDelayMs = 10L
        )
        try {
            val job = mgr.submitJob(
                PrintDocumentInput("doc_retry", "রিসিট", PrintDocumentType.BENGALI_TEXT, "পুনঃচেষ্টা পরীক্ষা"),
                thermalPrinter()
            )
            assertEquals(PrintJobState.COMPLETED, job.state)
            assertEquals(2, fakeBt.writeCount.get())
            assertEquals(1, fakeBt.recoverCount.get())
        } finally {
            db.close()
        }
    }

    @Test
    fun queue_doesNotAutoRetryPartialPrintToPreventDuplicatePaperWaste() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java).allowMainThreadQueries().build()
        val fakeBt = FakeDirectTransport(
            PrinterTransportType.BLUETOOTH_CLASSIC,
            alwaysFailWith = TroubleshootCode.PARTIAL_PRINT
        )
        val mgr = UniversalPrinterManager(
            context = context,
            database = db,
            customTransports = mapOf(PrinterTransportType.BLUETOOTH_CLASSIC to fakeBt),
            retryDelayMs = 10L
        )
        try {
            val job = mgr.submitJob(
                PrintDocumentInput("doc_partial", "আংশিক", PrintDocumentType.BENGALI_TEXT, "পরীক্ষা"),
                thermalPrinter()
            )
            assertEquals(PrintJobState.FAILED, job.state)
            assertEquals(TroubleshootCode.PARTIAL_PRINT, job.diagnostic?.code)
            assertEquals(1, fakeBt.writeCount.get()) // Must NOT retry!
            assertEquals(0, fakeBt.recoverCount.get())
        } finally {
            db.close()
        }
    }

    @Test
    fun labelDriver_respectsCopiesCount() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java).allowMainThreadQueries().build()
        val fakeUsb = FakeDirectTransport(PrinterTransportType.USB_OTG)
        val mgr = UniversalPrinterManager(
            context = context,
            database = db,
            customTransports = mapOf(PrinterTransportType.USB_OTG to fakeUsb)
        )
        try {
            val tscPrinter = DiscoveredPrinter(
                id = "tsc_1",
                displayName = "TSC TE200",
                deviceIdentifier = "/dev/bus/usb/001/002",
                maskedIdentifier = "USB-001/002",
                transport = PrinterTransportType.USB_OTG,
                identity = PrinterIdentityResolver.resolve("TSC TE200", PrinterTransportType.USB_OTG, usbVendorId = 0x1203),
                protocol = PrinterProtocol.TSPL,
                compatibility = CompatibilityLevel.PROTOCOL_COMPATIBLE,
                capabilities = PrinterCapabilities(paperWidthMm = 80, printableWidthPx = 576, supportsLabelCommands = true),
                recommendedDriverId = "driver_tspl"
            )
            val job = mgr.submitJob(
                PrintDocumentInput("lbl_3", "লেবেল", PrintDocumentType.BENGALI_TEXT, "বাংলা লেবেল", copies = 3),
                tscPrinter
            )
            assertEquals(PrintJobState.COMPLETED, job.state)
            assertEquals(3, fakeUsb.writeCount.get())
        } finally {
            db.close()
        }
    }

    @Test
    fun discoveryEngine_isolatesCrashingTransportAndDeduplicatesResults() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java).allowMainThreadQueries().build()
        val dupPrinter = thermalPrinter()
        val crashingBt = FakeDirectTransport(PrinterTransportType.BLUETOOTH_CLASSIC, throwOnDiscover = true)
        val healthyUsb = FakeDirectTransport(
            PrinterTransportType.USB_OTG,
            discoverDevices = listOf(
                dupPrinter.copy(id = "u1", transport = PrinterTransportType.USB_OTG, deviceIdentifier = "usb-1"),
                dupPrinter.copy(id = "u2", transport = PrinterTransportType.USB_OTG, deviceIdentifier = "usb-1")
            )
        )
        val mgr = UniversalPrinterManager(
            context = context,
            database = db,
            customTransports = mapOf(
                PrinterTransportType.BLUETOOTH_CLASSIC to crashingBt,
                PrinterTransportType.USB_OTG to healthyUsb
            )
        )
        try {
            val summary = mgr.discoverPrinters(setOf(PrinterTransportType.BLUETOOTH_CLASSIC, PrinterTransportType.USB_OTG))
            assertEquals(1, summary.printers.size) // Deduplicated!
            assertTrue(summary.diagnostics.any { it.detail.contains("Simulated discovery crash") })
        } finally {
            db.close()
        }
    }
}
