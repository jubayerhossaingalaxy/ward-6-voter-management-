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
}
