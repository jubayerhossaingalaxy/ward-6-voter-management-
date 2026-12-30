package com.example.ui.printer

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.database.PrintHistoryEntity
import com.example.domain.model.Permission
import com.example.domain.model.UserProfileDto
import com.example.domain.usecase.RbacEvaluator
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.FallbackRoute
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.domain.VerifiedPrinterProfile
import com.example.printer.driver.PrinterDriver
import com.example.printer.engine.ActiveConnectionState
import com.example.printer.engine.PrintFallbackManager
import com.example.printer.engine.UniversalPrinterManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PrintHubUiState(
    val isScanning: Boolean = false,
    val isBusy: Boolean = false,
    val discoveredPrinters: List<DiscoveredPrinter> = emptyList(),
    val selectedPrinter: DiscoveredPrinter? = null,
    val selectedDriverId: String? = null,
    val manualPaperWidthMm: Int = 58,
    val showAdvancedSettings: Boolean = false,
    val statusMessageBn: String? = null,
    val diagnostics: List<PrinterDiagnostic> = emptyList(),
    val fallbackRoutes: List<FallbackRoute> = PrintFallbackManager.orderedRoutes,
    val previewTitle: String = "৬ নং ওয়ার্ড প্রশাসনিক স্লিপ",
    val previewBody: String = "নির্মাতা: মোঃ শাকিল\nযুক্তাক্ষর: ক্ষ, ত্র, জ্ঞ, শ্র\nবাংলা সংখ্যা: ০১২৩৪৫৬৭৮৯\nEnglish + বাংলা: Ward 6 Report",
    val previewDocType: PrintDocumentType = PrintDocumentType.MIXED_BN_EN,
    val previewUri: Uri? = null,
    val previewRenderedText: String = "",
    val activeStep: Int = 1,
    val lastTestSucceeded: Boolean = false
)

class UniversalPrintHubViewModel(
    private val printerManager: UniversalPrinterManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrintHubUiState())
    val uiState: StateFlow<PrintHubUiState> = _uiState.asStateFlow()

    val connectionState: StateFlow<ActiveConnectionState> = printerManager.connectionState
    val jobQueue: StateFlow<List<PrintJob>> = printerManager.jobQueue
    val savedProfiles: StateFlow<List<VerifiedPrinterProfile>> = printerManager.savedProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val printHistory: StateFlow<List<PrintHistoryEntity>> = printerManager.printHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val availableDrivers: List<PrinterDriver> get() = printerManager.allDrivers()

    private fun hasPrintPermission(actor: UserProfileDto?): Boolean {
        if (actor == null) return false
        return RbacEvaluator.hasPermission(actor, Permission.GENERATE_DOCUMENTS)
    }

    fun searchPrinters(actor: UserProfileDto?, enabledTransports: Set<PrinterTransportType> = PrinterTransportType.entries.toSet()) {
        if (!hasPrintPermission(actor)) {
            _uiState.update { it.copy(statusMessageBn = "প্রিন্টার অনুসন্ধানের অনুমতি আপনার রোলে নেই।") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, statusMessageBn = "সমর্থিত প্রিন্টার খোঁজা হচ্ছে…", activeStep = 2) }
            val summary = printerManager.discoverPrinters(enabledTransports)
            val fallback = PrintFallbackManager.resolveFallbackChain(_uiState.value.selectedPrinter, summary.printers)
            _uiState.update {
                it.copy(
                    isScanning = false,
                    discoveredPrinters = summary.printers,
                    diagnostics = summary.diagnostics,
                    fallbackRoutes = fallback,
                    activeStep = if (summary.printers.isNotEmpty()) 3 else 2,
                    statusMessageBn = if (summary.printers.isNotEmpty()) {
                        "${summary.printers.size}টি প্রিন্ট মাধ্যম/ডিভাইস পাওয়া গেছে।"
                    } else {
                        "কোনো সরাসরি প্রিন্টার পাওয়া যায়নি। Android সিস্টেম প্রিন্ট বা PDF বিকল্প ব্যবহার করুন।"
                    }
                )
            }
        }
    }

    fun selectPrinter(printer: DiscoveredPrinter) {
        val fallback = PrintFallbackManager.resolveFallbackChain(printer, _uiState.value.discoveredPrinters)
        val preview = buildPreviewText(printer)
        _uiState.update {
            it.copy(
                selectedPrinter = printer,
                selectedDriverId = printer.recommendedDriverId,
                manualPaperWidthMm = printer.capabilities.paperWidthMm,
                fallbackRoutes = fallback,
                previewRenderedText = preview,
                activeStep = 4,
                statusMessageBn = "${printer.displayName} নির্বাচিত হয়েছে (${printer.compatibility.labelBn})।"
            )
        }
    }

    fun selectDriver(driverId: String) {
        _uiState.update { it.copy(selectedDriverId = driverId, statusMessageBn = "ড্রাইভার পরিবর্তিত হয়েছে: $driverId") }
    }

    fun setManualPaperWidth(widthMm: Int) {
        val safe = widthMm.coerceIn(48, 210)
        _uiState.update { state ->
            val updated = state.selectedPrinter?.let { p ->
                val px = when {
                    safe <= 58 -> 384
                    safe <= 80 -> 576
                    else -> 595
                }
                p.copy(capabilities = p.capabilities.copy(paperWidthMm = safe, printableWidthPx = px))
            }
            state.copy(
                manualPaperWidthMm = safe,
                selectedPrinter = updated ?: state.selectedPrinter,
                previewRenderedText = (updated ?: state.selectedPrinter)?.let { buildPreviewText(it) }.orEmpty()
            )
        }
    }

    fun toggleAdvancedSettings() {
        _uiState.update { it.copy(showAdvancedSettings = !it.showAdvancedSettings) }
    }

    fun updatePreviewDocument(title: String, body: String, type: PrintDocumentType, uri: Uri? = null) {
        _uiState.update { state ->
            val next = state.copy(previewTitle = title, previewBody = body, previewDocType = type, previewUri = uri)
            val preview = next.selectedPrinter?.let { buildPreviewText(it, title, body, type) }.orEmpty()
            next.copy(previewRenderedText = preview)
        }
    }

    fun connectSelected(actor: UserProfileDto?) {
        if (!hasPrintPermission(actor)) return
        val printer = _uiState.value.selectedPrinter ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, activeStep = 5, statusMessageBn = "সংযোগ স্থাপন হচ্ছে…") }
            val result = printerManager.connectPrinter(printer, _uiState.value.selectedDriverId)
            result.fold(
                onSuccess = { state ->
                    _uiState.update { it.copy(isBusy = false, activeStep = 6, statusMessageBn = state.statusTextBn) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessageBn = err.message ?: "সংযোগ ব্যর্থ হয়েছে।",
                            diagnostics = (listOfNotNull(connectionState.value.lastDiagnostic) + it.diagnostics).distinctBy { d -> d.code }.take(6)
                        )
                    }
                }
            )
        }
    }

    fun runTestPrint(actor: UserProfileDto?) {
        if (!hasPrintPermission(actor)) return
        val printer = _uiState.value.selectedPrinter ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, activeStep = 6, statusMessageBn = "নিরাপদ বাংলা টেস্ট প্রিন্ট পাঠানো হচ্ছে…") }
            val res = printerManager.runTestPrint(printer, _uiState.value.selectedDriverId)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    lastTestSucceeded = res.isSuccess,
                    activeStep = if (res.isSuccess) 7 else 6,
                    statusMessageBn = if (res.isSuccess) res.data ?: "টেস্ট প্রিন্ট প্রেরিত।" else res.diagnostic?.code?.explanationBn,
                    diagnostics = if (res.diagnostic != null) {
                        (listOf(res.diagnostic) + it.diagnostics).distinctBy { d -> d.code }.take(6)
                    } else it.diagnostics
                )
            }
        }
    }

    fun saveSelectedProfile(actor: UserProfileDto?) {
        if (!hasPrintPermission(actor)) return
        val state = _uiState.value
        val printer = state.selectedPrinter ?: return
        val driverId = state.selectedDriverId ?: printer.recommendedDriverId ?: "driver_android_system_print"
        viewModelScope.launch {
            printerManager.saveVerifiedProfile(
                printer = printer,
                driverId = driverId,
                paperWidthMm = state.manualPaperWidthMm,
                testSucceeded = state.lastTestSucceeded
            )
            _uiState.update { it.copy(activeStep = 8, statusMessageBn = "যাচাইকৃত প্রিন্টার প্রোফাইল স্থানীয়ভাবে সংরক্ষিত হয়েছে।") }
        }
    }

    fun deleteProfile(id: Long) {
        viewModelScope.launch { printerManager.profileRepository.deleteProfile(id) }
    }

    fun setDefaultProfile(id: Long) {
        viewModelScope.launch { printerManager.profileRepository.setDefaultProfile(id) }
    }

    fun submitPrintJob(
        actor: UserProfileDto?,
        activityContext: Context?,
        savePdfOnly: Boolean = false,
        confirmExternalShare: Boolean = false
    ) {
        if (!hasPrintPermission(actor)) {
            _uiState.update { it.copy(statusMessageBn = "প্রিন্ট করার অনুমতি আপনার রোলে নেই।") }
            return
        }
        val state = _uiState.value
        val input = PrintDocumentInput(
            id = "doc_${System.currentTimeMillis()}",
            title = state.previewTitle.ifBlank { "প্রশাসনিক নথি" },
            type = state.previewDocType,
            textContent = state.previewBody,
            uri = state.previewUri,
            preferredPaperWidthMm = state.manualPaperWidthMm,
            isUserConfirmedExternalShare = confirmExternalShare
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessageBn = "প্রিন্ট জব প্রস্তুত করা হচ্ছে…") }
            val job = printerManager.submitJob(
                input = input,
                printer = state.selectedPrinter,
                overrideDriverId = state.selectedDriverId,
                availablePrinters = state.discoveredPrinters,
                activityContext = activityContext,
                actorUid = actor?.uid ?: "local",
                savePdfOnly = savePdfOnly
            )
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessageBn = job.messageBn,
                    diagnostics = if (job.diagnostic != null) {
                        (listOf(job.diagnostic) + it.diagnostics).distinctBy { d -> d.code }.take(6)
                    } else it.diagnostics
                )
            }
        }
    }

    fun cancelJob(jobId: String) {
        viewModelScope.launch { printerManager.jobCoordinator.cancelJob(jobId) }
    }

    fun reconnect() {
        viewModelScope.launch {
            val res = printerManager.reconnect()
            _uiState.update {
                it.copy(statusMessageBn = res.getOrNull()?.statusTextBn ?: res.exceptionOrNull()?.message)
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            printerManager.disconnect()
            _uiState.update { it.copy(statusMessageBn = "প্রিন্টার সংযোগ বিচ্ছিন্ন করা হয়েছে।") }
        }
    }

    fun reportPermissionDenied() {
        _uiState.update {
            it.copy(
                diagnostics = (listOf(PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED)) + it.diagnostics)
                    .distinctBy { d -> d.code }.take(6),
                statusMessageBn = TroubleshootCode.PERMISSION_DENIED.explanationBn
            )
        }
    }

    private fun buildPreviewText(
        printer: DiscoveredPrinter,
        title: String = _uiState.value.previewTitle,
        body: String = _uiState.value.previewBody,
        type: PrintDocumentType = _uiState.value.previewDocType
    ): String {
        val sample = PrintDocumentInput("preview", title, type, body, preferredPaperWidthMm = _uiState.value.manualPaperWidthMm)
        return printerManager.renderer.renderPreviewText(sample, printer.capabilities)
    }

    class Factory(private val manager: UniversalPrinterManager) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return UniversalPrintHubViewModel(manager) as T
        }
    }
}
