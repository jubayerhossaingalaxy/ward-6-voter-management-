package com.example.printer.transport

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterCapabilityDetector
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterIdentifierMasker
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocolResolver
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class NetworkPrinterTransport(private val context: Context) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.WIFI_NETWORK
    private var socket: Socket? = null
    private var state = TransportConnectionState.DISCONNECTED
    private val cancelled = AtomicBoolean(false)

    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> =
        withContext(Dispatchers.IO) {
            val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
                ?: return@withContext TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "NSD নেটওয়ার্ক ডিসকভারি অনুপলব্ধ।")
                )
            val discovered = ConcurrentHashMap<String, DiscoveredPrinter>()
            val serviceTypes = listOf("_ipp._tcp.", "_pdl-datastream._tcp.")
            val listeners = mutableListOf<NsdManager.DiscoveryListener>()

            serviceTypes.forEach { svcType ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}
                    override fun onServiceFound(service: NsdServiceInfo) {
                        val key = "${service.serviceName}_${service.serviceType}"
                        val rawName = service.serviceName.orEmpty().ifBlank { "Wi-Fi প্রিন্টার" }
                        val port = if (svcType.contains("_ipp")) 631 else 9100
                        val identity = PrinterIdentityResolver.resolve(
                            rawName = "$rawName $svcType",
                            transport = transportType,
                            port = port
                        )
                        val protocol = PrinterProtocolResolver.resolve(identity, transportType)
                        val (caps, compat) = PrinterCapabilityDetector.detect(identity, transportType, protocol)
                        discovered[key] = DiscoveredPrinter(
                            id = "wifi_${key.hashCode()}",
                            displayName = rawName,
                            deviceIdentifier = "$rawName:$port",
                            maskedIdentifier = PrinterIdentifierMasker.mask(rawName, transportType),
                            transport = transportType,
                            identity = identity,
                            protocol = protocol,
                            compatibility = compat,
                            capabilities = caps
                        )
                    }
                    override fun onServiceLost(service: NsdServiceInfo) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                }
                listeners.add(listener)
                runCatching { nsd.discoverServices(svcType, NsdManager.PROTOCOL_DNS_SD, listener) }
            }

            delay(minOf(timeoutMs, 2_500L))
            listeners.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
            TransportResult.ok(discovered.values.toList())
        }

    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> =
        withContext(Dispatchers.IO) {
            cancelled.set(false)
            val host = printer.identity.hostAddress ?: printer.deviceIdentifier.substringBefore(":").takeIf {
                it.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))
            } ?: return@withContext TransportResult.fail(
                PrinterDiagnostic(
                    TroubleshootCode.UNSUPPORTED_PROTOCOL,
                    "সঠিক স্থানীয় IP ঠিকানা প্রয়োজন (উদাহরণ: 192.168.1.50:9100)"
                )
            )
            val port = printer.identity.port ?: 9100
            disconnect()
            state = TransportConnectionState.CONNECTING
            val outcome = withTimeoutOrNull(timeoutMs) {
                runCatching {
                    val s = Socket()
                    s.connect(InetSocketAddress(host, port), timeoutMs.toInt().coerceAtLeast(1500))
                    s.soTimeout = timeoutMs.toInt().coerceAtLeast(1500)
                    if (cancelled.get()) {
                        s.close()
                        throw IOException("CANCELLED")
                    }
                    socket = s
                    state = TransportConnectionState.CONNECTED
                }
            }
            if (outcome == null) {
                state = TransportConnectionState.ERROR
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.CONNECTION_TIMEOUT))
            }
            outcome.fold(
                onSuccess = { TransportResult.ok(Unit) },
                onFailure = {
                    state = TransportConnectionState.ERROR
                    TransportResult.fail(PrinterDiagnostic(TroubleshootCode.CONNECTION_TIMEOUT, it.message.orEmpty()))
                }
            )
        }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        runCatching { socket?.close() }
        socket = null
        state = TransportConnectionState.DISCONNECTED
    }

    override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> =
        withContext(Dispatchers.IO) {
            val active = socket
            if (active == null || !active.isConnected) {
                return@withContext TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED))
            }
            state = TransportConnectionState.BUSY
            var written = 0
            val outcome = withTimeoutOrNull(timeoutMs) {
                runCatching {
                    val out = active.getOutputStream()
                    val chunkSize = 4096
                    while (written < data.size) {
                        if (cancelled.get()) throw IOException("CANCELLED")
                        val len = minOf(chunkSize, data.size - written)
                        out.write(data, written, len)
                        written += len
                    }
                    out.flush()
                }
            }
            state = if (active.isConnected) TransportConnectionState.CONNECTED else TransportConnectionState.DISCONNECTED
            if (outcome == null) {
                return@withContext TransportResult.fail(
                    PrinterDiagnostic(
                        if (written > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.INCOMPLETE_TRANSMISSION
                    )
                )
            }
            outcome.fold(
                onSuccess = { TransportResult.ok(written) },
                onFailure = {
                    TransportResult.fail(
                        PrinterDiagnostic(
                            if (written > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.PRINTER_DISCONNECTED,
                            it.message.orEmpty()
                        )
                    )
                }
            )
        }

    override suspend fun status(): TransportStatus = TransportStatus(
        state = if (socket?.isConnected == true) state else TransportConnectionState.DISCONNECTED,
        supportsBidirectionalStatus = false,
        paperPresent = null
    )

    override suspend fun recover(printer: DiscoveredPrinter): TransportResult<Unit> {
        disconnect()
        return connect(printer, defaultTimeoutMs)
    }

    override fun cancel() {
        cancelled.set(true)
        runCatching { socket?.close() }
    }
}
