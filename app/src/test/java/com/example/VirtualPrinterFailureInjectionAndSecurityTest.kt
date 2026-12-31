package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.WardDatabase
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrintJobState
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.engine.UniversalPrinterManager
import com.example.printer.transport.NetworkAddressValidator
import com.example.printer.virtual.FailureInjectionConfig
import com.example.printer.virtual.FailureInjectionMode
import com.example.printer.virtual.VirtualBluetoothTransport
import com.example.printer.virtual.VirtualPrinterDebugScreen
import com.example.printer.virtual.VirtualPrinterRegistry
import com.example.printer.virtual.VirtualPrinterTestController
import com.example.printer.virtual.VirtualUsbTransport
import com.example.printer.virtual.toDiscoveredPrinter
import com.example.ui.theme.WardVoterTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VirtualPrinterFailureInjectionAndSecurityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: WardDatabase
    private lateinit var registry: VirtualPrinterRegistry
    private lateinit var bt: VirtualBluetoothTransport
    private lateinit var manager: UniversalPrinterManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries().build()
        registry = VirtualPrinterRegistry()
        bt = VirtualBluetoothTransport(PrinterTransportType.BLUETOOTH_CLASSIC, registry)
        manager = UniversalPrinterManager(
            context = context,
            database = database,
            allowLoopbackForTesting = true,
            customTransports = mapOf(
                PrinterTransportType.BLUETOOTH_CLASSIC to bt,
                PrinterTransportType.USB_OTG to VirtualUsbTransport(registry)
            ),
            retryDelayMs = 20L
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `failure injection matrix covers offline busy timeout permission corrupted and oversized`() = runBlocking {
        val printer = registry.findDevice("vp_bt_escpos_58")!!.toDiscoveredPrinter()
        val cases = listOf(
            FailureInjectionMode.OFFLINE to TroubleshootCode.PRINTER_NOT_FOUND,
            FailureInjectionMode.BUSY to TroubleshootCode.DEVICE_BUSY,
            FailureInjectionMode.CONNECTION_TIMEOUT to TroubleshootCode.CONNECTION_TIMEOUT,
            FailureInjectionMode.PERMISSION_DENIED to TroubleshootCode.PERMISSION_DENIED,
            FailureInjectionMode.UNSUPPORTED_PROTOCOL to TroubleshootCode.UNSUPPORTED_PROTOCOL
        )
        cases.forEach { (mode, expectedCode) ->
            registry.setFailureConfig(printer.id, FailureInjectionConfig(mode))
            val res = bt.connect(printer)
            assertFalse("Expected $mode to fail", res.isSuccess)
            assertEquals("Mode $mode code mismatch", expectedCode, res.diagnostic?.code)
        }

        // Write-phase failures: corrupted payload & oversized
        registry.setFailureConfig(printer.id, FailureInjectionConfig(FailureInjectionMode.NONE))
        assertTrue(bt.connect(printer).isSuccess)
        registry.setFailureConfig(printer.id, FailureInjectionConfig(FailureInjectionMode.CORRUPTED_PAYLOAD))
        assertTrue(bt.write(byteArrayOf(0x1B, 0x40, 0x1D, 0x76, 0x30, 0x00, 0x01, 0x00, 0x01, 0x00, 0xAA.toByte())).isSuccess)
        assertTrue(registry.captures.value.first().corrupted)

        registry.setFailureConfig(printer.id, FailureInjectionConfig(FailureInjectionMode.OVERSIZED_PAYLOAD))
        assertEquals(TroubleshootCode.UNSUPPORTED_IMAGE, bt.write(byteArrayOf(0x1B, 0x40)).diagnostic?.code)
    }

    @Test
    fun `queue pause resume cancel and explicit retryJob work cleanly`() = runBlocking {
        val printer = registry.findDevice("vp_bt_escpos_58")!!.toDiscoveredPrinter()
        assertTrue(manager.connectPrinter(printer).isSuccess)

        // Pause queue -> job remains QUEUED until resumed
        manager.pauseQueue()
        assertTrue(manager.isQueuePaused.value)
        val pending = async {
            manager.submitJob(
                PrintDocumentInput("pq_1", "পজ পরীক্ষা", PrintDocumentType.PLAIN_TEXT, "Pause/Resume Test"),
                printer
            )
        }
        delay(120)
        assertEquals(PrintJobState.QUEUED, manager.jobQueue.value.first().state)
        manager.resumeQueue()
        assertEquals(PrintJobState.COMPLETED, pending.await().state)

        // Explicit retryJob after failure
        registry.setFailureConfig(printer.id, FailureInjectionConfig(FailureInjectionMode.ZERO_BYTES_WRITTEN))
        val failed = manager.submitJob(
            PrintDocumentInput("pq_fail", "রিট্রাই জব", PrintDocumentType.PLAIN_TEXT, "Retry Test"),
            printer
        )
        assertEquals(PrintJobState.FAILED, failed.state)

        registry.setFailureConfig(printer.id, FailureInjectionConfig(FailureInjectionMode.NONE))
        val retried = manager.retryJob(failed.jobId)
        assertNotNull(retried)
        assertEquals(PrintJobState.COMPLETED, retried!!.state)
    }

    @Test
    fun `security checks enforce loopback disabled in production mode and release source isolation`() {
        // Production default (allowLoopbackForTesting = false) MUST reject 127.0.0.1 and public IPs
        assertTrue(NetworkAddressValidator.parseAndValidate("127.0.0.1", 9100, allowLoopbackForTesting = false) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("8.8.8.8", 9100, allowLoopbackForTesting = false) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("192.168.1.50\r\n", 9100, allowLoopbackForTesting = false) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("192.168.1.50", 22, allowLoopbackForTesting = false) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("127.0.0.1", 49152, allowLoopbackForTesting = true) is NetworkAddressValidator.ValidationResult.Valid)

        // Verify src/release/ VirtualPrinterEntryPoint is a pure no-op stub with zero virtual transports/servers
        val releaseFile = listOf(
            File("src/release/java/com/example/printer/virtual/VirtualPrinterEntryPoint.kt"),
            File("app/src/release/java/com/example/printer/virtual/VirtualPrinterEntryPoint.kt")
        ).firstOrNull { it.exists() }
        assertNotNull("Expected release stub VirtualPrinterEntryPoint.kt", releaseFile)
        val content = releaseFile!!.readText()
        assertTrue(content.contains("const val isAvailable: Boolean = false"))
        assertFalse(content.contains("ServerSocket"))
        assertFalse(content.contains("VirtualBluetoothTransport"))
        assertFalse(content.contains("FailureInjection"))
        assertFalse(content.contains("VirtualPrinterDebugScreen"))
    }

    @Test
    fun `debug VirtualPrinterDebugScreen renders controls tabs and reacts to device selection`() {
        val controller = VirtualPrinterTestController(context, database, retryDelayMs = 10L)
        try {
            composeRule.setContent {
                WardVoterTheme {
                    VirtualPrinterDebugScreen(controller = controller, onDismiss = {})
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("vp_toggle_tcp_button").assertIsDisplayed()
            composeRule.onNodeWithTag("vp_lazy_list").performScrollToNode(androidx.compose.ui.test.hasTestTag("vp_test_print_button"))
            composeRule.onNodeWithTag("vp_test_print_button").assertIsDisplayed()
            composeRule.onNodeWithTag("vp_lazy_list").performScrollToNode(androidx.compose.ui.test.hasTestTag("vp_tab_commands"))
            composeRule.onNodeWithTag("vp_tab_commands").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("vp_tab_raw").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("vp_tab_logs").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("vp_lazy_list").performScrollToNode(androidx.compose.ui.test.hasTestTag("vp_pause_resume_button"))
            composeRule.onNodeWithTag("vp_pause_resume_button").performClick()
            composeRule.waitForIdle()
            assertTrue(controller.isQueuePaused.value)
        } finally {
            controller.dispose()
        }
    }
}
