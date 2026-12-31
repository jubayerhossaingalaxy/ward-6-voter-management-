package com.example.printer.transport

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterTransportType

enum class TransportConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    BUSY,
    ERROR
}

data class TransportStatus(
    val state: TransportConnectionState,
    val supportsBidirectionalStatus: Boolean = false,
    val paperPresent: Boolean? = null, // null when printer cannot report paper status
    val diagnostic: PrinterDiagnostic? = null
)

data class TransportResult<T>(
    val value: T? = null,
    val diagnostic: PrinterDiagnostic? = null
) {
    val isSuccess: Boolean get() = diagnostic == null && value != null
    companion object {
        fun <T> ok(value: T) = TransportResult(value = value)
        fun <T> fail(diagnostic: PrinterDiagnostic) = TransportResult<T>(diagnostic = diagnostic)
    }
}

interface PrintTransport {
    val transportType: PrinterTransportType
    val defaultTimeoutMs: Long get() = 8_000L

    suspend fun discover(timeoutMs: Long = defaultTimeoutMs): TransportResult<List<DiscoveredPrinter>>
    suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long = defaultTimeoutMs): TransportResult<Unit>
    suspend fun disconnect(): Unit
    suspend fun write(data: ByteArray, timeoutMs: Long = defaultTimeoutMs): TransportResult<Int>
    suspend fun status(): TransportStatus
    suspend fun recover(printer: DiscoveredPrinter): TransportResult<Unit>
    fun cancel()
}

object PrinterPermissions {
    const val MAX_PRINT_PAYLOAD_BYTES: Int = 16 * 1024 * 1024 // 16 MB safety cap

    fun requiredBluetoothPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    fun hasBluetoothScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasAllBluetoothPermissions(context: Context): Boolean =
        hasBluetoothScanPermission(context) && hasBluetoothConnectPermission(context)

    fun hasUsbHostFeature(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
}

/**
 * Strict LAN-only network validator to prevent SSRF, invalid IPv4 octets, or arbitrary port probing.
 */
object NetworkAddressValidator {
    val ALLOWED_PRINTER_PORTS: Set<Int> = setOf(515, 631, 9100, 9101, 9102, 9103)

    private val IPV4_REGEX = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    data class ParsedEndpoint(val host: String, val port: Int)

    sealed class ValidationResult {
        data class Valid(val endpoint: ParsedEndpoint) : ValidationResult()
        data class Invalid(val reasonBn: String) : ValidationResult()
    }

    fun isValidIpv4(host: String): Boolean {
        val m = IPV4_REGEX.matchEntire(host.trim()) ?: return false
        return (1..4).all { idx ->
            val oct = m.groupValues[idx].toIntOrNull() ?: return false
            oct in 0..255
        }
    }

    fun isPrivateOrLinkLocalIpv4(host: String, allowLoopback: Boolean = false): Boolean {
        val m = IPV4_REGEX.matchEntire(host.trim()) ?: return false
        val octets = (1..4).map { m.groupValues[it].toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b) = octets[0] to octets[1]
        if (a == 127) return allowLoopback
        if (a == 10) return true
        if (a == 172 && b in 16..31) return true
        if (a == 192 && b == 168) return true
        if (a == 169 && b == 254) return true
        return false
    }

    fun isAllowedPort(port: Int, allowEphemeralForTesting: Boolean = false): Boolean =
        port in ALLOWED_PRINTER_PORTS || (allowEphemeralForTesting && port in 1024..65535)

    fun parseAndValidate(
        rawHost: String?,
        rawPort: Int?,
        allowLoopbackForTesting: Boolean = false
    ): ValidationResult {
        val raw = rawHost.orEmpty()
        if (raw.any { it.code < 0x20 || it.code == 0x7F }) {
            return ValidationResult.Invalid("IP ঠিকানায় অবৈধ নিয়ন্ত্রণ অক্ষর রয়েছে।")
        }
        val clean = raw.trim()
        if (clean.isEmpty()) {
            return ValidationResult.Invalid("প্রিন্টারের স্থানীয় IP ঠিকানা খালি।")
        }
        val port = rawPort ?: 9100
        if (!isAllowedPort(port, allowEphemeralForTesting = allowLoopbackForTesting)) {
            return ValidationResult.Invalid(
                "অনুমোদিত প্রিন্টার পোর্ট নয় ($port)। ব্যবহার করুন: 9100, 631 বা 515।"
            )
        }
        if (clean.any { it.isWhitespace() }) {
            return ValidationResult.Invalid("IP ঠিকানায় অবৈধ স্পেস রয়েছে।")
        }
        if (!isValidIpv4(clean)) {
            return ValidationResult.Invalid("সঠিক IPv4 ঠিকানা দিন (উদাহরণ: 192.168.1.50)।")
        }
        if (!isPrivateOrLinkLocalIpv4(clean, allowLoopback = allowLoopbackForTesting)) {
            return ValidationResult.Invalid(
                "নিরাপত্তার কারণে শুধুমাত্র স্থানীয় LAN প্রিন্টার ঠিকানা (10.x / 172.16-31.x / 192.168.x) অনুমোদিত।"
            )
        }
        return ValidationResult.Valid(ParsedEndpoint(clean, port))
    }

    fun parseHostPortString(input: String, defaultPort: Int = 9100): Pair<String, Int>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val hostPart = trimmed.substringBefore(":").trim()
        val portPart = if (trimmed.contains(":")) trimmed.substringAfter(":").trim().toIntOrNull() else defaultPort
        return if (hostPart.isNotEmpty() && portPart != null) hostPart to portPart else null
    }
}

