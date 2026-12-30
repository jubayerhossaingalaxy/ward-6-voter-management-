package com.example.printer.engine

import android.content.Context
import com.example.printer.data.PrinterProfileRepository
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.FallbackRoute
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrintJobState
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.TroubleshootCode
import com.example.printer.driver.PrinterDriverFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

class PrintJobCoordinator(
    private val driverFactory: PrinterDriverFactory,
    private val profileRepository: PrinterProfileRepository
) {
    private val _queue = MutableStateFlow<List<PrintJob>>(emptyList())
    val queue: StateFlow<List<PrintJob>> = _queue.asStateFlow()

    suspend fun enqueueAndExecute(
        input: PrintDocumentInput,
        printer: DiscoveredPrinter?,
        overrideDriverId: String? = null,
        availablePrinters: List<DiscoveredPrinter> = emptyList(),
        activityContext: Context? = null,
        actorUid: String = "local",
        savePdfOnly: Boolean = false
    ): PrintJob {
        val jobId = "pj_${UUID.randomUUID().toString().take(8)}"
        val chosenRoute = if (savePdfOnly) {
            FallbackRoute.SAVE_AS_PDF
        } else {
            PrintFallbackManager.recommendedRouteFor(printer)
        }
        val driverId = when {
            savePdfOnly -> "driver_android_system_print"
            overrideDriverId != null -> overrideDriverId
            printer?.recommendedDriverId != null -> printer.recommendedDriverId
            printer != null -> driverFactory.selectBestDriver(printer).driverId
            else -> "driver_android_system_print"
        }
        val driver = driverFactory.resolveDriver(driverId)
            ?: driverFactory.resolveDriver("driver_android_system_print")!!

        val initialJob = PrintJob(
            jobId = jobId,
            documentTitle = input.title,
            documentType = input.type,
            printerId = printer?.id,
            printerName = if (savePdfOnly) "স্থানীয় PDF সংরক্ষণ" else printer?.displayName ?: "সিস্টেম প্রিন্ট",
            transport = printer?.transport,
            protocol = printer?.protocol ?: PrinterProtocol.SYSTEM_PRINT_SERVICE,
            driverId = driver.driverId,
            routeUsed = chosenRoute,
            state = PrintJobState.RENDERING,
            progressPercent = 20,
            messageBn = "নথি প্রস্তুত করা হচ্ছে…"
        )
        _queue.update { listOf(initialJob) + it }

        val targetPrinter = printer ?: availablePrinters.firstOrNull {
            it.id == "android_system_print_service"
        } ?: DiscoveredPrinter(
            id = "android_system_print_service",
            displayName = "Android সিস্টেম প্রিন্ট সার্ভিস",
            deviceIdentifier = "system_print_manager",
            maskedIdentifier = "SYS-PRINT",
            transport = com.example.printer.domain.PrinterTransportType.ANDROID_SYSTEM_PRINT,
            identity = com.example.printer.domain.PrinterIdentity("Android System Print"),
            protocol = PrinterProtocol.SYSTEM_PRINT_SERVICE,
            compatibility = com.example.printer.domain.CompatibilityLevel.SYSTEM_PRINT_SUPPORTED
        )

        val renderRes = driver.renderDocument(input, targetPrinter.capabilities)
        if (!renderRes.isSuccess || renderRes.data == null) {
            val failed = initialJob.copy(
                state = PrintJobState.FAILED,
                progressPercent = 0,
                diagnostic = renderRes.diagnostic ?: PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE),
                messageBn = renderRes.diagnostic?.code?.explanationBn ?: "নথি রেন্ডার করা যায়নি।"
            )
            updateJob(failed)
            profileRepository.recordHistory(failed, actorUid)
            return failed
        }

        val payload = renderRes.data
        if (savePdfOnly) {
            val savedPath = payload.pdfFile?.name ?: "print.pdf"
            val done = initialJob.copy(
                state = PrintJobState.FALLBACK_OPENED,
                pageCount = payload.pageCount,
                progressPercent = 100,
                messageBn = "বিকল্প হিসেবে PDF সংরক্ষিত হয়েছে: $savedPath"
            )
            updateJob(done)
            profileRepository.recordHistory(done, actorUid)
            return done
        }

        updateJob(
            initialJob.copy(
                state = PrintJobState.PRINTING,
                pageCount = payload.pageCount,
                progressPercent = 65,
                messageBn = "প্রিন্ট ডেটা পাঠানো হচ্ছে…"
            )
        )

        val submitRes = driver.submitPrintJob(targetPrinter, payload, input, activityContext)
        val finalJob = if (submitRes.isSuccess) {
            val finalState = if (chosenRoute == FallbackRoute.ANDROID_SYSTEM_PRINT ||
                chosenRoute == FallbackRoute.MANUFACTURER_SHARE_APP
            ) {
                PrintJobState.FALLBACK_OPENED
            } else {
                PrintJobState.COMPLETED
            }
            initialJob.copy(
                state = finalState,
                pageCount = payload.pageCount,
                progressPercent = 100,
                messageBn = submitRes.data ?: submitRes.messageBn
            )
        } else {
            initialJob.copy(
                state = PrintJobState.FAILED,
                pageCount = payload.pageCount,
                progressPercent = 0,
                diagnostic = submitRes.diagnostic,
                messageBn = submitRes.diagnostic?.code?.explanationBn ?: "প্রিন্ট ব্যর্থ হয়েছে।"
            )
        }
        updateJob(finalJob)
        profileRepository.recordHistory(finalJob, actorUid)
        return finalJob
    }

    suspend fun cancelJob(jobId: String) {
        val job = _queue.value.firstOrNull { it.jobId == jobId } ?: return
        driverFactory.resolveDriver(job.driverId)?.cancelPrintJob(jobId)
        updateJob(job.copy(state = PrintJobState.CANCELLED, messageBn = "ব্যবহারকারী কর্তৃক বাতিল।"))
    }

    fun clearCompleted() {
        _queue.update { list ->
            list.filter { it.state in setOf(PrintJobState.QUEUED, PrintJobState.RENDERING, PrintJobState.CONNECTING, PrintJobState.PRINTING) }
        }
    }

    private fun updateJob(updated: PrintJob) {
        _queue.update { list -> list.map { if (it.jobId == updated.jobId) updated else it } }
    }
}
