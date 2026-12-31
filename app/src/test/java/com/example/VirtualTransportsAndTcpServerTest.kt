package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.transport.NetworkPrinterTransport
import com.example.printer.virtual.EscPosCommandParser
import com.example.printer.virtual.FailureInjectionConfig
import com.example.printer.virtual.FailureInjectionMode
import com.example.printer.virtual.LocalVirtualTcpPrinterServer
import com.example.printer.virtual.VirtualBluetoothTransport
import com.example.printer.virtual.VirtualPrinterDevice
import com.example.printer.virtual.VirtualPrinterOutputRenderer
import com.example.printer.virtual.VirtualPrinterRegistry
import com.example.printer.virtual.VirtualUsbTransport
import com.example.printer.virtual.toDiscoveredPrinter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.Socket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VirtualTransportsAndTcpServerTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun sampleEscPosPayload(): ByteArray {
        val bits = byteArrayOf(0xAA.toByte(), 0x55.toByte(), 0xF0.toByte(), 0x0F.toByte())
        return byteArrayOf(0x1B, 0x40, 0x1D, 0x76, 0x30, 0x00, 0x02, 0x00, 0x02, 0x00) +
            bits + byteArrayOf(0x1B, 0x64, 0x03)
    }

    @Test
    fun `virtual bluetooth classic and ble cover adapter permissions discovery connect write disconnect`() = runBlocking {
        val registry = VirtualPrinterRegistry()
        val bt = VirtualBluetoothTransport(PrinterTransportType.BLUETOOTH_CLASSIC, registry)
        val device = registry.findDevice("vp_bt_escpos_58")!!.toDiscoveredPrinter()

        // Adapter unavailable / disabled / permission denied
        bt.adapterAvailable = false
        assertEquals(TroubleshootCode.PRINTER_NOT_FOUND, bt.discover().diagnostic?.code)
        bt.adapterAvailable = true
        bt.adapterEnabled = false
        assertEquals(TroubleshootCode.BLUETOOTH_DISABLED, bt.discover().diagnostic?.code)
        bt.adapterEnabled = true
        bt.permissionGranted = false
        assertEquals(TroubleshootCode.PERMISSION_DENIED, bt.discover().diagnostic?.code)

        // Normal flow
        bt.permissionGranted = true
        assertTrue(bt.discover().value!!.isNotEmpty())
        assertTrue(bt.connect(device).isSuccess)
        val payload = sampleEscPosPayload()
        assertEquals(payload.size, bt.write(payload).value)
        assertEquals(payload.size, registry.captures.value.first().receivedByteCount)
        assertEquals(VirtualPrinterOutputRenderer.sha256Hex(payload), registry.captures.value.first().sha256Hex)

        // Disconnect & write fails cleanly
        bt.disconnect()
        assertEquals(TroubleshootCode.PRINTER_DISCONNECTED, bt.write(payload).diagnostic?.code)

        // BLE MTU chunking
        val ble = VirtualBluetoothTransport(PrinterTransportType.BLUETOOTH_BLE, registry, bleMtuPayloadBytes = 8)
        val bleDev = registry.findDevice("vp_ble_escpos_58")!!.toDiscoveredPrinter()
        assertTrue(ble.connect(bleDev).isSuccess)
        assertTrue(ble.write(payload).isSuccess)
        assertTrue(registry.logs.value.any { it.source == "VirtualBLE" && it.message.contains("GATT chunk") })
        ble.disconnect()
    }

    @Test
    fun `virtual usb transport covers host unavailable permission non-printer class detach partial and recovery`() = runBlocking {
        val registry = VirtualPrinterRegistry()
        val usb = VirtualUsbTransport(registry)
        val usbPrinter = registry.findDevice("vp_usb_escpos_80")!!.toDiscoveredPrinter()

        usb.usbHostSupported = false
        assertEquals(TroubleshootCode.PRINTER_NOT_FOUND, usb.discover().diagnostic?.code)
        usb.usbHostSupported = true
        usb.permissionGranted = false
        assertEquals(TroubleshootCode.PERMISSION_DENIED, usb.connect(usbPrinter).diagnostic?.code)
        usb.permissionGranted = true

        // Non-printer USB class rejected
        val badUsb = VirtualPrinterDevice(
            id = "vp_usb_mass_storage",
            displayName = "USB Flash Drive",
            transport = PrinterTransportType.USB_OTG,
            protocol = PrinterProtocol.ESC_POS,
            deviceIdentifier = "USB-BAD",
            paperWidthMm = 80,
            usbClass = 0x08 // Mass storage
        )
        registry.addDevice(badUsb)
        assertEquals(TroubleshootCode.UNSUPPORTED_PROTOCOL, usb.connect(badUsb.toDiscoveredPrinter()).diagnostic?.code)

        // Normal write
        assertTrue(usb.connect(usbPrinter).isSuccess)
        val payload = sampleEscPosPayload()
        assertEquals(payload.size, usb.write(payload).value)

        // Zero-byte failure injection
        registry.setFailureConfig(usbPrinter.id, FailureInjectionConfig(FailureInjectionMode.ZERO_BYTES_WRITTEN))
        assertEquals(TroubleshootCode.INCOMPLETE_TRANSMISSION, usb.write(payload).diagnostic?.code)

        // Detach mid-job & recovery
        registry.setFailureConfig(usbPrinter.id, FailureInjectionConfig(FailureInjectionMode.USB_DETACHED))
        assertEquals(TroubleshootCode.PRINTER_DISCONNECTED, usb.write(payload).diagnostic?.code)
        registry.setFailureConfig(usbPrinter.id, FailureInjectionConfig(FailureInjectionMode.NONE))
        assertTrue(usb.recover(usbPrinter).isSuccess)
        assertTrue(usb.write(payload).isSuccess)
        usb.disconnect()
    }

    @Test
    fun `local virtual tcp server receives exact byte-for-byte payload from real NetworkPrinterTransport`() = runBlocking {
        val registry = VirtualPrinterRegistry()
        val server = LocalVirtualTcpPrinterServer(registry)
        val port = server.start(0).getOrThrow()
        assertTrue("Expected ephemeral port > 0", port > 0)
        assertEquals("127.0.0.1", server.status.value.host)

        val transport = NetworkPrinterTransport(context, allowLoopbackForTesting = true)
        val printer = registry.findDevice("vp_tcp_escpos_80")!!
            .toDiscoveredPrinter(overrideHost = "127.0.0.1", overridePort = port)
        val payload = sampleEscPosPayload()

        try {
            assertTrue(transport.connect(printer, 3_000L).isSuccess)
            val written = transport.write(payload, 3_000L)
            assertTrue("Expected write success: ${written.diagnostic}", written.isSuccess)
            assertEquals(payload.size, written.value)
            transport.disconnect()
            delay(200)

            val capture = registry.captures.value.firstOrNull()
            assertTrue("Expected TCP server capture", capture != null)
            assertEquals(VirtualPrinterOutputRenderer.sha256Hex(payload), capture!!.sha256Hex)
            assertTrue(EscPosCommandParser.parse(capture.rawBytes).isValid)
        } finally {
            transport.disconnect()
            server.stop()
        }
        assertFalse(server.status.value.isRunning)
    }

    @Test
    fun `local virtual tcp server handles multiple sequential and concurrent jobs and simulated disconnect`() = runBlocking {
        val registry = VirtualPrinterRegistry()
        val server = LocalVirtualTcpPrinterServer(registry)
        val port = server.start(0).getOrThrow()
        val payload = sampleEscPosPayload()

        try {
            // 3 concurrent real loopback TCP clients
            val jobs = (1..3).map { idx ->
                async(kotlinx.coroutines.Dispatchers.IO) {
                    val data = payload + "JOB#$idx".toByteArray(Charsets.US_ASCII)
                    Socket("127.0.0.1", port).use { sock ->
                        sock.getOutputStream().write(data)
                        sock.getOutputStream().flush()
                    }
                    data
                }
            }
            val sentPayloads = jobs.awaitAll()
            delay(350)
            assertEquals(3, registry.captures.value.size)
            val sentShas = sentPayloads.map { VirtualPrinterOutputRenderer.sha256Hex(it) }.toSet()
            val recvShas = registry.captures.value.map { it.sha256Hex }.toSet()
            assertEquals(sentShas, recvShas)

            // Simulated partial disconnect after 8 bytes
            server.simulatedDisconnectAfterBytes = 8
            Socket("127.0.0.1", port).use { sock ->
                sock.getOutputStream().write(payload)
                sock.getOutputStream().flush()
            }
            delay(250)
            assertEquals(8, registry.captures.value.first().receivedByteCount)
            assertFalse(registry.captures.value.first().parsedStream.isValid)
        } finally {
            server.stop()
        }

        // Connection refused after shutdown
        val deadTransport = NetworkPrinterTransport(context, allowLoopbackForTesting = true)
        val deadPrinter = registry.findDevice("vp_tcp_escpos_80")!!
            .toDiscoveredPrinter(overrideHost = "127.0.0.1", overridePort = port)
        assertEquals(TroubleshootCode.PRINTER_NOT_FOUND, deadTransport.connect(deadPrinter, 1_500L).diagnostic?.code)
    }
}
