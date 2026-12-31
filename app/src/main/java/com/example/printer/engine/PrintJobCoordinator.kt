package com.example.printer.engine

import android.content.Context
import com.example.printer.data.PrinterProfileRepository
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.FallbackRoute
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrintJobState
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterIdentity
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.driver.PrinterDriverFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Serialized print job coordinator with:
 * - Sequential execution via Mutex (prevents interleaved bytes over shared printer sockets)
 * - Duplicate active job prevention (same document ID)
 * - Queue pause/resume and explicit failed-job retry controls
 * - Full state machine: QUEUED -> RENDERING -> CONNECTING -> PRINTING -> COMPLETED / FALLBACK_OPENED / RETRY_PENDING / FAILED / CANCELLED
 * - Safe transient retry with backoff (never auto-retries PARTIAL_PRINT to avoid duplicate paper waste)
 * - Bounded queue size (MAX_QUEUE_ITEMS = 100)
 */
class PrintJobCoordinator(
    private val driverFactory: PrinterDriverFactory,
    private val profileRepository: PrinterProfileRepository,
    private val retryDelayMs: Long = 300L
) {
    private val executionMutex = Mutex()
    private val _queue = MutableStateFlow<List<PrintJob>>(emptyList())
    val queue: StateFlow<List<PrintJob>> = _queue.asStateFlow()

    private val _isQueuePaused = MutableStateFlow(false)
    val isQueuePaused: StateFlow<Boolean> = _isQueuePaused.asStateFlow()

    private data class RetrySpec(
        val input: PrintDocumentInput,
        val printer: DiscoveredPrinter?,
        val overrideDriverId: String?,
        val availablePrinters: List<DiscoveredPrinter>,
        val actorUid: String,
        val savePdfOnly: Boolean
    )

    private val activeDocIds = ConcurrentHashMap.newKeySet<String>()
    private val cancelledJobIds = ConcurrentHashMap.newKeySet<String>()
    private val retrySpecs = ConcurrentHashMap<String, RetrySpec>()

    suspend fun enqueueAndExecute(
        input: PrintDocumentInput,
        printer: DiscoveredPrinter?,
        overrideDriverId: String? = null,
        availablePrinters: List<DiscoveredPrinter> = emptyList(),
        activityContext: Context? = null,
        actorUid: String = "local",
        savePdfOnly: Boolean = false,
        maxTransientRetries: Int = 1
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

        // Duplicate submission guard
        if (!activeDocIds.add(input.id)) {
            val duplicate = PrintJob(
                jobId = jobId,
                documentTitle = input.title,
                documentType = input.type,
                printerId = printer?.id,
                printerName = if (savePdfOnly) "স্থানীয় PDF সংরক্ষণ" else printer?.displayName ?: "সিস্টেম প্রিন্ট",
                transport = printer?.transport,
                protocol = printer?.protocol ?: PrinterProtocol.SYSTEM_PRINT_SERVICE,
                driverId = driver.driverId,
                routeUsed = chosenRoute,
                state = PrintJobState.FAILED,
                progressPercent = 0,
                diagnostic = PrinterDiagnostic(TroubleshootCode.DEVICE_BUSY, "একই নথি ইতোমধ্যে প্রিন্ট কিউতে চলছে।"),
                messageBn = "একই নথি ইতোমধ্যে প্রিন্ট কিউতে রয়েছে; ডুপ্লিকেট প্রিন্ট রোধ করা হয়েছে।"
            )
            addJob(duplicate)
            return duplicate
        }

        val queuedJob = PrintJob(
            jobId = jobId,
            documentTitle = input.title,
            documentType = input.type,
            printerId = printer?.id,
            printerName = if (savePdfOnly) "স্থানীয় PDF সংরক্ষণ" else printer?.displayName ?: "সিস্টেম প্রিন্ট",
            transport = printer?.transport,
            protocol = printer?.protocol ?: PrinterProtocol.SYSTEM_PRINT_SERVICE,
            driverId = driver.driverId,
            routeUsed = chosenRoute,
            state = PrintJobState.QUEUED,
            progressPercent = 5,
            messageBn = "প্রিন্ট কিউতে অপেক্ষমাণ…"
        )
        addJob(queuedJob)

        return try {
            executionMutex.withLock {
                if (_isQueuePaused.value && jobId !in cancelledJobIds) {
                    _isQueuePaused.first { paused -> !paused || jobId in cancelledJobIds }
                }
                if (cancelledJobIds.remove(jobId)) {
                    val cancelled = queuedJob.copy(
                        state = PrintJobState.CANCELLED,
                        progressPercent = 0,
                        messageBn = "ব্যবহারকারী কর্তৃক বাতিল।"
                    )
                    updateJob(cancelled)
                    profileRepository.recordHistory(cancelled, actorUid)
                    return@withLock cancelled
                }

                updateJob(queuedJob.copy(state = PrintJobState.RENDERING, progressPercent = 20, messageBn = "নথি প্রস্তুত করা হচ্ছে…"))

                val targetPrinter = printer ?: availablePrinters.firstOrNull {
                    it.id == "android_system_print_service"
                } ?: DiscoveredPrinter(
                    id = "android_system_print_service",
                    displayName = "Android সিস্টেম প্রিন্ট সার্ভিস",
                    deviceIdentifier = "system_print_manager",
                    maskedIdentifier = "SYS-PRINT",
                    transport = PrinterTransportType.ANDROID_SYSTEM_PRINT,
                    identity = PrinterIdentity("Android System Print"),
                    protocol = PrinterProtocol.SYSTEM_PRINT_SERVICE,
                    compatibility = CompatibilityLevel.SYSTEM_PRINT_SUPPORTED
                )

                val renderRes = driver.renderDocument(input, targetPrinter.capabilities)
                if (cancelledJobIds.remove(jobId)) {
                    val cancelled = queuedJob.copy(
                        state = PrintJobState.CANCELLED,
                        progressPercent = 0,
                        messageBn = "রেন্ডারিং শেষে ব্যবহারকারী কর্তৃক বাতিল।"
                    )
                    updateJob(cancelled)
                    profileRepository.recordHistory(cancelled, actorUid)
                    return@withLock cancelled
                }
                if (!renderRes.isSuccess || renderRes.data == null) {
                    val failed = queuedJob.copy(
                        state = PrintJobState.FAILED,
                        progressPercent = 0,
                        diagnostic = renderRes.diagnostic ?: PrinterDiagnostic(TroubleshootCode.UNSUPPORTED_IMAGE),
                        messageBn = renderRes.diagnostic?.code?.explanationBn ?: "নথি রেন্ডার করা যায়নি।"
                    )
                    updateJob(failed)
                    profileRepository.recordHistory(failed, actorUid)
                    return@withLock failed
                }

                val payload = renderRes.data
                if (savePdfOnly) {
                    val savedPath = payload.pdfFile?.name ?: "print.pdf"
                    val done = queuedJob.copy(
                        state = PrintJobState.FALLBACK_OPENED,
                        pageCount = payload.pageCount,
                        progressPercent = 100,
                        messageBn = "বিকল্প হিসেবে PDF সংরক্ষিত হয়েছে: $savedPath"
                    )
                    updateJob(done)
                    profileRepository.recordHistory(done, actorUid)
                    return@withLock done
                }

                // Connecting step for direct transports
                if (targetPrinter.transport != PrinterTransportType.ANDROID_SYSTEM_PRINT) {
                    updateJob(
                        queuedJob.copy(
                            state = PrintJobState.CONNECTING,
                            pageCount = payload.pageCount,
                            progressPercent = 45,
                            messageBn = "প্রিন্টারের সাথে সংযোগ যাচাই হচ্ছে…"
                        )
                    )
                }

                var attempt = 0
                val maxAttempts = 1 + maxTransientRetries.coerceIn(0, 2)
                var finalJob: PrintJob? = null

                while (attempt < maxAttempts && finalJob == null) {
                    attempt++
                    if (cancelledJobIds.remove(jobId)) {
                        finalJob = queuedJob.copy(
                            state = PrintJobState.CANCELLED,
                            pageCount = payload.pageCount,
                            progressPercent = 0,
                            messageBn = "ব্যবহারকারী কর্তৃক বাতিল।"
                        )
                        break
                    }

                    updateJob(
                        queuedJob.copy(
                            state = PrintJobState.PRINTING,
                            pageCount = payload.pageCount,
                            progressPercent = 65,
                            messageBn = if (attempt > 1) "পুনরায় প্রিন্ট ডেটা পাঠানো হচ্ছে (চেষ্টা $attempt)…" else "প্রিন্ট ডেটা পাঠানো হচ্ছে…"
                        )
                    )

                    val submitRes = driver.submitPrintJob(targetPrinter, payload, input, activityContext)
                    if (cancelledJobIds.remove(jobId)) {
                        finalJob = queuedJob.copy(
                            state = PrintJobState.CANCELLED,
                            pageCount = payload.pageCount,
                            progressPercent = 0,
                            messageBn = "প্রিন্ট চলাকালীন ব্যবহারকারী কর্তৃক বাতিল।"
                        )
                        break
                    }

                    if (submitRes.isSuccess) {
                        val finalState = if (chosenRoute == FallbackRoute.ANDROID_SYSTEM_PRINT ||
                            chosenRoute == FallbackRoute.MANUFACTURER_SHARE_APP
                        ) {
                            PrintJobState.FALLBACK_OPENED
                        } else {
                            PrintJobState.COMPLETED
                        }
                        finalJob = queuedJob.copy(
                            state = finalState,
                            pageCount = payload.pageCount,
                            progressPercent = 100,
                            messageBn = submitRes.data ?: submitRes.messageBn
                        )
                    } else {
                        val diag = submitRes.diagnostic
                        val retryable = diag?.code in RETRYABLE_CODES && !savePdfOnly &&
                            targetPrinter.transport != PrinterTransportType.ANDROID_SYSTEM_PRINT
                        if (retryable && attempt < maxAttempts) {
                            updateJob(
                                queuedJob.copy(
                                    state = PrintJobState.RETRY_PENDING,
                                    pageCount = payload.pageCount,
                                    progressPercent = 50,
                                    diagnostic = diag,
                                    messageBn = "অস্থায়ী ত্রুটি; পুনরায় চেষ্টা করা হচ্ছে…"
                                )
                            )
                            delay(retryDelayMs * attempt)
                            driver.recoverConnection(targetPrinter)
                        } else {
                            finalJob = queuedJob.copy(
                                state = PrintJobState.FAILED,
                                pageCount = payload.pageCount,
                                progressPercent = 0,
                                diagnostic = diag,
                                messageBn = diag?.code?.explanationBn ?: "প্রিন্ট ব্যর্থ হয়েছে।"
                            )
                        }
                    }
                }

                val resolved = finalJob ?: queuedJob.copy(
                    state = PrintJobState.FAILED,
                    progressPercent = 0,
                    messageBn = "প্রিন্ট সম্পন্ন করা যায়নি।"
                )
                updateJob(resolved)
                if (resolved.state == PrintJobState.FAILED) {
                    retrySpecs[jobId] = RetrySpec(input, printer, overrideDriverId, availablePrinters, actorUid, savePdfOnly)
                } else {
                    retrySpecs.remove(jobId)
                }
                profileRepository.recordHistory(resolved, actorUid)
                resolved
            }
        } finally {
            activeDocIds.remove(input.id)
            cancelledJobIds.remove(jobId)
        }
    }

    fun pauseQueue() {
        _isQueuePaused.value = true
    }

    fun resumeQueue() {
        _isQueuePaused.value = false
    }

    suspend fun retryJob(jobId: String, activityContext: Context? = null): PrintJob? {
        val spec = retrySpecs.remove(jobId) ?: return null
        return enqueueAndExecute(
            input = spec.input,
            printer = spec.printer,
            overrideDriverId = spec.overrideDriverId,
            availablePrinters = spec.availablePrinters,
            activityContext = activityContext,
            actorUid = spec.actorUid,
            savePdfOnly = spec.savePdfOnly
        )
    }

    suspend fun cancelJob(jobId: String) {
        val job = _queue.value.firstOrNull { it.jobId == jobId } ?: return
        if (job.state in TERMINAL_STATES) return
        cancelledJobIds.add(jobId)
        retrySpecs.remove(jobId)
        driverFactory.resolveDriver(job.driverId)?.cancelPrintJob(jobId)
        updateJob(job.copy(state = PrintJobState.CANCELLED, progressPercent = 0, messageBn = "ব্যবহারকারী কর্তৃক বাতিল।"))
    }

    fun clearCompleted() {
        val remainingIds = _queue.value.filter { it.state !in TERMINAL_STATES }.map { it.jobId }.toSet()
        retrySpecs.keys.retainAll(remainingIds)
        _queue.update { list -> list.filter { it.state !in TERMINAL_STATES } }
    }

    private fun addJob(job: PrintJob) {
        _queue.update { list -> (listOf(job) + list).take(MAX_QUEUE_ITEMS) }
    }

    private fun updateJob(updated: PrintJob) {
        _queue.update { list -> list.map { if (it.jobId == updated.jobId) updated else it } }
    }

    companion object {
        const val MAX_QUEUE_ITEMS = 100
        private val RETRYABLE_CODES = setOf(
            TroubleshootCode.DEVICE_BUSY,
            TroubleshootCode.CONNECTION_TIMEOUT,
            TroubleshootCode.INCOMPLETE_TRANSMISSION
        )
        private val TERMINAL_STATES = setOf(
            PrintJobState.COMPLETED,
            PrintJobState.FALLBACK_OPENED,
            PrintJobState.CANCELLED,
            PrintJobState.FAILED
        )
    }
}
