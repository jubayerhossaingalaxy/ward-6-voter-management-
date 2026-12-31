package com.example.printer.transport

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterCapabilityDetector
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterIdentifierMasker
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterProtocolResolver
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * LAN/Wi-Fi TCP printer transport with:
 * - Strict RFC1918/link-local IPv4 & printer port allowlist (SSRF protection)
 * - Real NSD resolution (API 34+ registerServiceInfoCallback & legacy resolveService)
 * - Mutex-synchronized socket lifecycle, timeout cleanup, payload caps, and error classification
 */
class NetworkPrinterTransport(
    private val context: Context,
    private val allowLoopbackForTesting: Boolean = false
) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.WIFI_NETWORK

    private val ioMutex = Mutex()
    @Volatile private var socket: Socket? = null
    @Volatile private var pendingSocket: Socket? = null
    @Volatile private var state: TransportConnectionState = TransportConnectionState.DISCONNECTED
    @Volatile private var connectedPort: Int? = null
    private val cancelled = AtomicBoolean(false)

    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> =
        withContext(Dispatchers.IO) {
            val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
                ?: return@withContext TransportResult.fail(
                    PrinterDiagnostic(TroubleshootCode.PRINTER_NOT_FOUND, "NSD নেটওয়ার্ক ডিসকভারি অনুপলব্ধ।")
                )
            val discovered = ConcurrentHashMap<String, DiscoveredPrinter>()
            val startError = java.util.concurrent.atomic.AtomicInteger(-1)
            val serviceTypes = listOf("_ipp._tcp.", "_pdl-datastream._tcp.")
            val listeners = mutableListOf<NsdManager.DiscoveryListener>()
            val activeInfoCallbacks = mutableListOf<NsdManager.ServiceInfoCallback>()
            val resolveExecutor = Executor { runnable -> runnable.run() }

            fun recordResolved(svcType: String, info: NsdServiceInfo) {
                val rawName = info.serviceName.orEmpty().ifBlank { "Wi-Fi প্রিন্টার" }
                val key = "${rawName}_${svcType}"
                val defaultPort = if (svcType.contains("_ipp")) 631 else 9100
                val port = info.port.takeIf { it > 0 } ?: defaultPort
                val hostAddr = extractHostAddress(info)
                val deviceId = if (!hostAddr.isNullOrBlank()) "$hostAddr:$port" else "$rawName:$port"
                val identity = PrinterIdentityResolver.resolve(
                    rawName = "$rawName $svcType",
                    transport = transportType,
                    hostAddress = hostAddr,
                    port = port
                )
                val protocol = PrinterProtocolResolver.resolve(identity, transportType)
                val (caps, compat) = PrinterCapabilityDetector.detect(identity, transportType, protocol)
                discovered[key] = DiscoveredPrinter(
                    id = "wifi_${key.hashCode()}",
                    displayName = rawName,
                    deviceIdentifier = deviceId,
                    maskedIdentifier = PrinterIdentifierMasker.mask(hostAddr ?: rawName, transportType),
                    transport = transportType,
                    identity = identity,
                    protocol = protocol,
                    compatibility = compat,
                    capabilities = caps,
                    notesBn = if (hostAddr.isNullOrBlank()) {
                        "মডেলের IP ঠিকানা রিজল্ভ হয়নি; ম্যানুয়ালি স্থানীয় IP:9100 যোগ করুন।"
                    } else {
                        ""
                    }
                )
            }

            serviceTypes.forEach { svcType ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}
                    override fun onServiceFound(service: NsdServiceInfo) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            val cb = object : NsdManager.ServiceInfoCallback {
                                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                                override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                                    recordResolved(svcType, serviceInfo)
                                }
                                override fun onServiceLost() {
                                    discovered.remove("${service.serviceName}_${svcType}")
                                }
                                override fun onServiceInfoCallbackUnregistered() {}
                            }
                            synchronized(activeInfoCallbacks) { activeInfoCallbacks.add(cb) }
                            runCatching { nsd.registerServiceInfoCallback(service, resolveExecutor, cb) }
                        } else {
                            @Suppress("DEPRECATION")
                            runCatching {
                                nsd.resolveService(service, object : NsdManager.ResolveListener {
                                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                                        recordResolved(svcType, serviceInfo)
                                    }
                                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                        recordResolved(svcType, serviceInfo)
                                    }
                                })
                            }
                        }
                    }
                    override fun onServiceLost(service: NsdServiceInfo) {
                        discovered.remove("${service.serviceName}_${svcType}")
                    }
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        startError.compareAndSet(-1, errorCode)
                    }
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                }
                listeners.add(listener)
                runCatching { nsd.discoverServices(svcType, NsdManager.PROTOCOL_DNS_SD, listener) }
            }

            delay(timeoutMs.coerceIn(500L, 2_500L))
            listeners.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                synchronized(activeInfoCallbacks) {
                    activeInfoCallbacks.forEach { cb ->
                        runCatching { nsd.unregisterServiceInfoCallback(cb) }
                    }
                    activeInfoCallbacks.clear()
                }
            }
            val err = startError.get()
            if (err != -1 && discovered.isEmpty()) {
                return@withContext TransportResult.fail(
                    PrinterDiagnostic(
                        TroubleshootCode.PRINTER_NOT_FOUND,
                        "Wi-Fi নেটওয়ার্ক ডিসকভারি ব্যর্থ (কোড: $err)।"
                    )
                )
            }
            TransportResult.ok(discovered.values.toList())
        }

    @Suppress("DEPRECATION")
    private fun extractHostAddress(info: NsdServiceInfo): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            info.hostAddresses.firstOrNull { !it.isLoopbackAddress && it.hostAddress?.contains('.') == true }?.hostAddress
        } else {
            info.host?.hostAddress
        }
    }

    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                cancelled.set(false)
                val rawHost = printer.identity.hostAddress
                    ?: NetworkAddressValidator.parseHostPortString(printer.deviceIdentifier)?.first
                val rawPort = printer.identity.port
                    ?: NetworkAddressValidator.parseHostPortString(printer.deviceIdentifier)?.second
                    ?: 9100

                val validation = NetworkAddressValidator.parseAndValidate(
                    rawHost = rawHost,
                    rawPort = rawPort,
                    allowLoopbackForTesting = allowLoopbackForTesting
                )
                val endpoint = when (validation) {
                    is NetworkAddressValidator.ValidationResult.Valid -> validation.endpoint
                    is NetworkAddressValidator.ValidationResult.Invalid -> {
                        state = TransportConnectionState.ERROR
                        return@withLock TransportResult.fail(
                            PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_PROTOCOL, validation.reasonBn)
                        )
                    }
                }

                if (printer.protocol == PrinterProtocol.IPP_PDF && endpoint.port == 631) {
                    state = TransportConnectionState.ERROR
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(
                            TroubleshootCode.UNSUPPORTED_PROTOCOL,
                            "IPP (পোর্ট 631) প্রিন্টারে সরাসরি Raw বাইট পাঠানো হয় না; Android সিস্টেম প্রিন্ট ব্যবহার করুন।"
                        )
                    )
                }

                closeSocketUnlocked()
                state = TransportConnectionState.CONNECTING
                val effectiveTimeoutMs = timeoutMs.coerceIn(500L, 15_000L)
                val connectingSocket = Socket()
                pendingSocket = connectingSocket

                val outcome = withTimeoutOrNull(effectiveTimeoutMs) {
                    runCatching {
                        connectingSocket.connect(
                            InetSocketAddress(endpoint.host, endpoint.port),
                            effectiveTimeoutMs.toInt()
                        )
                        connectingSocket.soTimeout = effectiveTimeoutMs.toInt()
                        if (cancelled.get()) {
                            throw IOException("CANCELLED")
                        }
                        socket = connectingSocket
                        pendingSocket = null
                        connectedPort = endpoint.port
                        state = TransportConnectionState.CONNECTED
                    }
                }

                if (outcome == null) {
                    runCatching { connectingSocket.close() }
                    pendingSocket = null
                    state = TransportConnectionState.ERROR
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.CONNECTION_TIMEOUT, "সংযোগ সময়সীমা শেষ (${effectiveTimeoutMs}ms)।")
                    )
                }

                outcome.fold(
                    onSuccess = { TransportResult.ok(Unit) },
                    onFailure = { e ->
                        runCatching { connectingSocket.close() }
                        pendingSocket = null
                        state = TransportConnectionState.ERROR
                        val code = classifyNetworkError(e)
                        TransportResult.fail(PrinterDiagnostic(code, e.message.orEmpty()))
                    }
                )
            }
        }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            closeSocketUnlocked()
            state = TransportConnectionState.DISCONNECTED
        }
    }

    private fun closeSocketUnlocked() {
        runCatching { pendingSocket?.close() }
        pendingSocket = null
        runCatching { socket?.close() }
        socket = null
        connectedPort = null
    }

    override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                if (data.isEmpty()) {
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.INCOMPLETE_TRANSMISSION, "প্রিন্ট ডেটা খালি।")
                    )
                }
                if (data.size > PrinterPermissions.MAX_PRINT_PAYLOAD_BYTES) {
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(
                            TroubleshootCode.UNSUPPORTED_IMAGE,
                            "প্রিন্ট ডেটা সর্বোচ্চ সীমার (${PrinterPermissions.MAX_PRINT_PAYLOAD_BYTES} বাইট) চেয়ে বড়।"
                        )
                    )
                }
                val active = socket
                if (active == null || !active.isConnected || active.isClosed) {
                    state = TransportConnectionState.DISCONNECTED
                    return@withLock TransportResult.fail(PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED))
                }
                if (cancelled.get()) {
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(TroubleshootCode.PRINTER_DISCONNECTED, "কাজটি বাতিল করা হয়েছে।")
                    )
                }

                state = TransportConnectionState.BUSY
                var written = 0
                val effectiveTimeoutMs = timeoutMs.coerceIn(500L, 30_000L)
                runCatching { active.soTimeout = effectiveTimeoutMs.toInt() }
                val outcome = withTimeoutOrNull(effectiveTimeoutMs) {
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
                val stillConnected = runCatching { active.isConnected && !active.isClosed }.getOrDefault(false)
                state = if (stillConnected) TransportConnectionState.CONNECTED else TransportConnectionState.DISCONNECTED

                if (outcome == null) {
                    runCatching { active.close() }
                    socket = null
                    return@withLock TransportResult.fail(
                        PrinterDiagnostic(
                            if (written > 0) TroubleshootCode.PARTIAL_PRINT else TroubleshootCode.CONNECTION_TIMEOUT,
                            "প্রেরিত: $written / ${data.size} বাইট (সময় শেষ)"
                        )
                    )
                }
                outcome.fold(
                    onSuccess = { TransportResult.ok(written) },
                    onFailure = { e ->
                        if (!stillConnected || e !is SocketTimeoutException) {
                            runCatching { active.close() }
                            socket = null
                        }
                        val code = if (written > 0) {
                            TroubleshootCode.PARTIAL_PRINT
                        } else {
                            classifyNetworkError(e)
                        }
                        TransportResult.fail(PrinterDiagnostic(code, e.message.orEmpty()))
                    }
                )
            }
        }

    override suspend fun status(): TransportStatus {
        val active = socket
        val connected = active != null && active.isConnected && !active.isClosed
        return TransportStatus(
            state = if (connected) state else TransportConnectionState.DISCONNECTED,
            supportsBidirectionalStatus = false,
            paperPresent = null
        )
    }

    override suspend fun recover(printer: DiscoveredPrinter): TransportResult<Unit> {
        disconnect()
        return connect(printer, defaultTimeoutMs)
    }

    override fun cancel() {
        cancelled.set(true)
        runCatching { pendingSocket?.close() }
        runCatching { socket?.close() }
    }

    private fun classifyNetworkError(error: Throwable): TroubleshootCode = when {
        error.message == "CANCELLED" -> TroubleshootCode.PRINTER_DISCONNECTED
        error is SocketTimeoutException -> TroubleshootCode.CONNECTION_TIMEOUT
        error is UnknownHostException -> TroubleshootCode.PRINTER_NOT_FOUND
        error is ConnectException -> TroubleshootCode.PRINTER_NOT_FOUND
        error is SecurityException -> TroubleshootCode.PERMISSION_DENIED
        else -> TroubleshootCode.PRINTER_DISCONNECTED
    }
}
