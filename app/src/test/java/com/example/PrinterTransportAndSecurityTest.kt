package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.WardDatabase
import com.example.domain.model.AccountStatus
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrinterCapabilities
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.driver.ManufacturerShareDriver
import com.example.printer.driver.PrinterDriverFactory
import com.example.printer.engine.PrinterConnectionManager
import com.example.printer.engine.UniversalPrinterManager
import com.example.printer.renderer.RenderedPrintPayload
import com.example.printer.renderer.UniversalPrintRenderer
import com.example.printer.transport.NetworkAddressValidator
import com.example.printer.transport.NetworkPrinterTransport
import com.example.printer.transport.PrintTransportManager
import com.example.printer.transport.PrinterPermissions
import com.example.printer.transport.TransportConnectionState
import com.example.printer.transport.UsbPrinterTransport
import com.example.ui.printer.UniversalPrintHubViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrinterTransportAndSecurityTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun networkAddressValidator_blocksSsrfPublicIpsInvalidOctetsAndDisallowedPorts() {
        // Blocked public / internet IPs
        assertTrue(NetworkAddressValidator.parseAndValidate("8.8.8.8", 9100) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("1.1.1.1", 631) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("127.0.0.1", 9100, allowLoopbackForTesting = false) is NetworkAddressValidator.ValidationResult.Invalid)

        // Blocked malformed octets & injection attempts
        assertTrue(NetworkAddressValidator.parseAndValidate("999.999.999.999", 9100) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("192.168.1.300", 9100) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("192.168.1.50\r\n", 9100) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("printer.evil.com", 9100) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("", 9100) is NetworkAddressValidator.ValidationResult.Invalid)

        // Blocked arbitrary non-printer ports
        assertTrue(NetworkAddressValidator.parseAndValidate("192.168.1.50", 22) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("192.168.1.50", 80) is NetworkAddressValidator.ValidationResult.Invalid)
        assertTrue(NetworkAddressValidator.parseAndValidate("192.168.1.50", 443) is NetworkAddressValidator.ValidationResult.Invalid)

        // Allowed RFC1918 & link-local LAN addresses + printer ports
        assertTrue(NetworkAddressValidator.parseAndValidate("192.168.1.50", 9100) is NetworkAddressValidator.ValidationResult.Valid)
        assertTrue(NetworkAddressValidator.parseAndValidate("10.0.0.15", 9100) is NetworkAddressValidator.ValidationResult.Valid)
        assertTrue(NetworkAddressValidator.parseAndValidate("172.16.4.20", 631) is NetworkAddressValidator.ValidationResult.Valid)
        assertTrue(NetworkAddressValidator.parseAndValidate("169.254.1.9", 515) is NetworkAddressValidator.ValidationResult.Valid)
        assertTrue(NetworkAddressValidator.parseAndValidate("127.0.0.1", 19100, allowLoopbackForTesting = true) is NetworkAddressValidator.ValidationResult.Valid)
    }

    @Test
    fun networkTransport_endToEndLocalTcpServerReceivesExactEscPosPayload() = runBlocking {
        val serverSocket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val received = ByteArrayOutputStream()
        val executor = Executors.newSingleThreadExecutor()
        val acceptFuture = executor.submit {
            serverSocket.accept().use { client ->
                val buf = ByteArray(4096)
                while (true) {
                    val n = client.getInputStream().read(buf)
                    if (n <= 0) break
                    received.write(buf, 0, n)
                }
            }
        }

        val transport = NetworkPrinterTransport(context, allowLoopbackForTesting = true)
        val lanPrinter = DiscoveredPrinter(
            id = "tcp_test",
            displayName = "Local TCP Thermal Test Server",
            deviceIdentifier = "127.0.0.1:$port",
            maskedIdentifier = "LAN-***.1",
            transport = PrinterTransportType.WIFI_NETWORK,
            identity = PrinterIdentityResolver.resolve(
                rawName = "XP-80 TCP Test",
                transport = PrinterTransportType.WIFI_NETWORK,
                hostAddress = "127.0.0.1",
                port = port
            ),
            protocol = PrinterProtocol.RAW_JETDIRECT,
            compatibility = CompatibilityLevel.MANUAL_CONFIGURATION_REQUIRED,
            capabilities = PrinterCapabilities(paperWidthMm = 80, printableWidthPx = 576)
        )

        val expectedPayload = byteArrayOf(0x1B, 0x40, 0x1D, 0x76, 0x30, 0x00, 0x02, 0x00, 0x01, 0x00, 0xAA.toByte(), 0x55) +
            ByteArray(8192) { (it % 251).toByte() } // Multi-chunk > 4096B

        try {
            val connectRes = transport.connect(lanPrinter, timeoutMs = 3_000L)
            assertTrue("Expected TCP connect success: ${connectRes.diagnostic}", connectRes.isSuccess)
            assertEquals(TransportConnectionState.CONNECTED, transport.status().state)

            val writeRes = transport.write(expectedPayload, timeoutMs = 5_000L)
            assertTrue("Expected TCP write success: ${writeRes.diagnostic}", writeRes.isSuccess)
            assertEquals(expectedPayload.size, writeRes.value)

            // Reject empty payload
            val emptyRes = transport.write(ByteArray(0))
            assertFalse(emptyRes.isSuccess)
            assertEquals(TroubleshootCode.INCOMPLETE_TRANSMISSION, emptyRes.diagnostic?.code)

            // Reject oversized payload (> 16 MB)
            val hugeRes = transport.write(ByteArray(PrinterPermissions.MAX_PRINT_PAYLOAD_BYTES + 1))
            assertFalse(hugeRes.isSuccess)
            assertEquals(TroubleshootCode.UNSUPPORTED_IMAGE, hugeRes.diagnostic?.code)

            transport.disconnect()
            assertEquals(TransportConnectionState.DISCONNECTED, transport.status().state)

            acceptFuture.get()
            assertArrayEquals(expectedPayload, received.toByteArray())
        } finally {
            transport.disconnect()
            runCatching { serverSocket.close() }
            executor.shutdownNow()
        }
    }

    @Test
    fun networkTransport_rejectsIppRawSocketAndUnreachablePort() = runBlocking {
        val transport = NetworkPrinterTransport(context, allowLoopbackForTesting = true)
        val ippPrinter = DiscoveredPrinter(
            id = "ipp_631",
            displayName = "HP IPP",
            deviceIdentifier = "192.168.1.99:631",
            maskedIdentifier = "LAN-***.99",
            transport = PrinterTransportType.WIFI_NETWORK,
            identity = PrinterIdentityResolver.resolve(
                rawName = "HP LaserJet _ipp._tcp.",
                transport = PrinterTransportType.WIFI_NETWORK,
                hostAddress = "192.168.1.99",
                port = 631
            ),
            protocol = PrinterProtocol.IPP_PDF,
            compatibility = CompatibilityLevel.SYSTEM_PRINT_SUPPORTED
        )
        val ippRes = transport.connect(ippPrinter)
        assertFalse(ippRes.isSuccess)
        assertEquals(TroubleshootCode.UNSUPPORTED_PROTOCOL, ippRes.diagnostic?.code)

        // Unreachable closed loopback port -> PRINTER_NOT_FOUND
        val closedPort = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val closedPrinter = ippPrinter.copy(
            deviceIdentifier = "127.0.0.1:$closedPort",
            identity = PrinterIdentityResolver.resolve("Closed", PrinterTransportType.WIFI_NETWORK, hostAddress = "127.0.0.1", port = closedPort),
            protocol = PrinterProtocol.RAW_JETDIRECT
        )
        val failRes = transport.connect(closedPrinter, timeoutMs = 1_500L)
        assertFalse(failRes.isSuccess)
        assertTrue(failRes.diagnostic?.code in setOf(TroubleshootCode.PRINTER_NOT_FOUND, TroubleshootCode.CONNECTION_TIMEOUT))
    }

    @Test
    fun connectionManager_blocksDirectSocketToUnknownOrUnsupportedDevice() = runBlocking {
        val tm = PrintTransportManager(context)
        val renderer = UniversalPrintRenderer(context)
        val factory = PrinterDriverFactory(context, tm, renderer)
        val mgr = PrinterConnectionManager(tm, factory)

        val unknown = DiscoveredPrinter(
            id = "u1",
            displayName = "Headphones",
            deviceIdentifier = "00:11:22:33:44:55",
            maskedIdentifier = "00:11:**:**:44:55",
            transport = PrinterTransportType.BLUETOOTH_CLASSIC,
            identity = PrinterIdentityResolver.resolve("Sony Headphones", PrinterTransportType.BLUETOOTH_CLASSIC),
            protocol = PrinterProtocol.UNKNOWN,
            compatibility = CompatibilityLevel.UNSUPPORTED
        )
        val res = mgr.connect(unknown)
        assertTrue(res.isFailure)
        assertEquals(TroubleshootCode.UNSUPPORTED_PROTOCOL, mgr.connectionState.value.lastDiagnostic?.code)
        assertFalse(mgr.connectionState.value.isDirectSocketConnected)
    }

    @Test
    fun manufacturerShareDriver_blocksUnconfirmedAndUntrustedPackages() {
        runBlocking {
            val renderer = UniversalPrintRenderer(context)
            val drv = ManufacturerShareDriver(context, renderer)
            val outDir = java.io.File(context.cacheDir, "universal_print_pdf").apply { mkdirs() }
            val tempPdf = java.io.File(outDir, "mfg_test_${System.currentTimeMillis()}.pdf").apply {
                writeText("%PDF-1.4\n%%EOF\n")
            }
            val payload = RenderedPrintPayload(
                pageBitmaps = emptyList(),
                rasterPages = emptyList(),
                pdfFile = tempPdf,
                pageCount = 1
            )
            val evilPrinter = DiscoveredPrinter(
                id = "evil",
                displayName = "Fake App",
                deviceIdentifier = "com.evil.spyapp",
                maskedIdentifier = "APP",
                transport = PrinterTransportType.ANDROID_SYSTEM_PRINT,
                identity = PrinterIdentityResolver.resolve(
                    "Fake App",
                    PrinterTransportType.ANDROID_SYSTEM_PRINT,
                    packageName = "com.evil.spyapp"
                ),
                protocol = PrinterProtocol.MANUFACTURER_SDK,
                compatibility = CompatibilityLevel.MANUFACTURER_DRIVER_REQUIRED
            )

            try {
                // Unconfirmed share rejected
                val unconfirmed = drv.submitPrintJob(
                    evilPrinter,
                    payload,
                    PrintDocumentInput("m1", "Test", PrintDocumentType.PLAIN_TEXT, "Hello", isUserConfirmedExternalShare = false)
                )
                assertFalse(unconfirmed.isSuccess)
                assertEquals(TroubleshootCode.PERMISSION_DENIED, unconfirmed.diagnostic?.code)

                // Confirmed share to untrusted package STILL rejected
                val untrusted = drv.submitPrintJob(
                    evilPrinter,
                    payload,
                    PrintDocumentInput("m1", "Test", PrintDocumentType.PLAIN_TEXT, "Hello", isUserConfirmedExternalShare = true)
                )
                assertFalse(untrusted.isSuccess)
                assertEquals(TroubleshootCode.UNSUPPORTED_PROTOCOL, untrusted.diagnostic?.code)
            } finally {
                tempPdf.delete()
            }
        }
    }

    @Test
    fun viewModelRbac_blocksViewerAndRejectsPublicLanEvenForSuperAdmin() {
        val db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val mgr = UniversalPrinterManager(context, db)
            val vm = UniversalPrintHubViewModel(mgr)

            val viewer = UserProfileDto(uid = "u_viewer", role = UserRole.VIEWER.name, status = AccountStatus.ACTIVE.name)
            val superAdmin = UserProfileDto(uid = "u_super", role = UserRole.SUPER_ADMIN.name, status = AccountStatus.ACTIVE.name)

            // VIEWER cannot perform any mutating printer operation
            assertFalse(vm.addManualLanPrinter(viewer, "192.168.1.50:9100", "Office"))
            assertEquals(TroubleshootCode.PERMISSION_DENIED, vm.uiState.value.diagnostics.firstOrNull()?.code)

            vm.searchPrinters(viewer)
            assertFalse(vm.uiState.value.isScanning)

            vm.deleteProfile(viewer, 1L)
            vm.setDefaultProfile(viewer, 1L)
            vm.renameProfile(viewer, 1L, "Hacked")
            vm.cancelJob(viewer, "pj_1")
            vm.clearCompletedJobs(viewer)
            vm.reconnect(viewer)
            vm.disconnect(viewer)

            // Even SUPER_ADMIN cannot add public Internet IP or invalid port
            assertFalse(vm.addManualLanPrinter(superAdmin, "8.8.8.8:9100", "Evil"))
            assertFalse(vm.addManualLanPrinter(superAdmin, "192.168.1.50:22", "SSH"))

            // SUPER_ADMIN CAN add valid RFC1918 LAN thermal printer
            assertTrue(vm.addManualLanPrinter(superAdmin, "192.168.1.50:9100", "Office XP-80", 80))
            assertEquals("LAN-***.50", vm.uiState.value.selectedPrinter?.maskedIdentifier)
        } finally {
            db.close()
        }
    }

    @Test
    fun usbZeroWriteConstantIsBounded() {
        assertTrue(UsbPrinterTransport.MAX_CONSECUTIVE_ZERO_WRITES in 3..10)
    }
}
