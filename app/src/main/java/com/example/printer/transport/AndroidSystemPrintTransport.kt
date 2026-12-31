package com.example.printer.transport

import android.content.Context
import android.content.pm.PackageManager
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterCapabilityDetector
import com.example.printer.domain.PrinterCompatibilityDatabase
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Android System Print Framework transport — always available without raw device sockets.
 * HONESTY RULE: Never claims a direct printer socket is connected.
 */
class AndroidSystemPrintTransport(private val context: Context) : PrintTransport {

    override val transportType: PrinterTransportType = PrinterTransportType.ANDROID_SYSTEM_PRINT

    override suspend fun discover(timeoutMs: Long): TransportResult<List<DiscoveredPrinter>> =
        withContext(Dispatchers.IO) {
            val list = mutableListOf<DiscoveredPrinter>()

            // Always expose Android System Print (PrintManager + Save as PDF)
            val sysIdentity = PrinterIdentityResolver.resolve(
                rawName = "Android সিস্টেম প্রিন্ট সার্ভিস (Mopria / PDF)",
                transport = transportType
            )
            val (sysCaps, _) = PrinterCapabilityDetector.detect(
                sysIdentity,
                transportType,
                PrinterProtocol.SYSTEM_PRINT_SERVICE
            )
            list.add(
                DiscoveredPrinter(
                    id = "android_system_print_service",
                    displayName = "Android সিস্টেম প্রিন্ট সার্ভিস",
                    deviceIdentifier = "system_print_manager",
                    maskedIdentifier = "SYS-PRINT",
                    transport = transportType,
                    identity = sysIdentity,
                    protocol = PrinterProtocol.SYSTEM_PRINT_SERVICE,
                    compatibility = CompatibilityLevel.SYSTEM_PRINT_SUPPORTED,
                    capabilities = sysCaps,
                    recommendedDriverId = "driver_android_system_print",
                    candidateDriverIds = listOf("driver_android_system_print"),
                    notesBn = "A4 বাংলা PDF ও ইনস্টল থাকা প্রিন্ট সার্ভিস (Mopria/HP/Epson/Canon/Brother) সমর্থিত।"
                )
            )

            // Detect installed manufacturer print apps for explicit share fallback
            val pm = context.packageManager
            PrinterCompatibilityDatabase.KNOWN_MANUFACTURER_PACKAGES.forEach { (label, pkg) ->
                val installed = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(pkg, 0)
                    }
                }.isSuccess
                if (installed) {
                    val mIdentity = PrinterIdentityResolver.resolve(
                        rawName = label,
                        transport = transportType,
                        packageName = pkg
                    )
                    val (mCaps, _) = PrinterCapabilityDetector.detect(
                        mIdentity,
                        transportType,
                        PrinterProtocol.MANUFACTURER_SDK
                    )
                    list.add(
                        DiscoveredPrinter(
                            id = "mfg_app_$pkg",
                            displayName = "$label (নির্মাতার অ্যাপ)",
                            deviceIdentifier = pkg,
                            maskedIdentifier = "APP-INSTALLED",
                            transport = transportType,
                            identity = mIdentity,
                            protocol = PrinterProtocol.MANUFACTURER_SDK,
                            compatibility = CompatibilityLevel.MANUFACTURER_DRIVER_REQUIRED,
                            capabilities = mCaps,
                            recommendedDriverId = "driver_manufacturer_share",
                            candidateDriverIds = listOf("driver_manufacturer_share", "driver_android_system_print"),
                            notesBn = "FileProvider এর মাধ্যমে নিরাপদভাবে $label অ্যাপে PDF পাঠিয়ে প্রিন্ট করুন।"
                        )
                    )
                }
            }
            TransportResult.ok(list)
        }

    override suspend fun connect(printer: DiscoveredPrinter, timeoutMs: Long): TransportResult<Unit> {
        // Android System Print delegates connection directly to the OS Print Spooler dialog.
        return TransportResult.ok(Unit)
    }

    override suspend fun disconnect() = Unit

    override suspend fun write(data: ByteArray, timeoutMs: Long): TransportResult<Int> {
        return TransportResult.fail(
            PrinterDiagnostic(
                TroubleshootCode.UNKNOWN_PRINT_RESULT,
                "সিস্টেম প্রিন্ট সরাসরি বাইট রাইট করে না; AndroidSystemPrintDriver ব্যবহার করুন।"
            )
        )
    }

    override suspend fun status(): TransportStatus = TransportStatus(
        state = TransportConnectionState.DISCONNECTED,
        supportsBidirectionalStatus = false,
        paperPresent = null
    )

    override suspend fun recover(printer: DiscoveredPrinter): TransportResult<Unit> =
        TransportResult.ok(Unit)

    override fun cancel() = Unit
}
