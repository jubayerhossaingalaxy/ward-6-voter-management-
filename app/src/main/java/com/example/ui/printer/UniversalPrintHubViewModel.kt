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
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.FallbackRoute
import com.example.printer.domain.PrintDocumentInput
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrinterCapabilities
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterIdentifierMasker
import com.example.printer.domain.PrinterIdentityResolver
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.TroubleshootCode
import com.example.printer.domain.VerifiedPrinterProfile
import com.example.printer.driver.PrinterDriver
import com.example.printer.engine.ActiveConnectionState
import com.example.printer.engine.PrintFallbackManager
import com.example.printer.engine.UniversalPrinterManager
import com.example.printer.transport.NetworkAddressValidator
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
    val previewCopies: Int = 1,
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

    private fun denyRbac(actionLabelBn: String) {
        _uiState.update {
            it.copy(
                statusMessageBn = "$actionLabelBn করার অনুমতি আপনার রোলে নেই।",
                diagnostics = (listOf(PrinterDiagnostic(TroubleshootCode.PERMISSION_DENIED, actionLabelBn)) + it.diagnostics)
                    .distinctBy { d -> d.code }.take(6)
            )
        }
    }

    fun searchPrinters(
        actor: UserProfileDto?,
        enabledTransports: Set<PrinterTransportType> = PrinterTransportType.entries.toSet()
    ) {
        if (!hasPrintPermission(actor)) {
            denyRbac("প্রিন্টার অনুসন্ধান")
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

    fun addManualLanPrinter(
        actor: UserProfileDto?,
        rawAddress: String,
        displayName: String,
        paperWidthMm: Int = 80
    ): Boolean {
        if (!hasPrintPermission(actor)) {
            denyRbac("ম্যানুয়াল LAN প্রিন্টার যোগ")
            return false
        }
        val parsed = NetworkAddressValidator.parseHostPortString(rawAddress, defaultPort = 9100)
        val validation = NetworkAddressValidator.parseAndValidate(parsed?.first, parsed?.second)
        val endpoint = when (validation) {
            is NetworkAddressValidator.ValidationResult.Valid -> validation.endpoint
            is NetworkAddressValidator.ValidationResult.Invalid -> {
                _uiState.update { it.copy(statusMessageBn = validation.reasonBn) }
                return false
            }
        }
        val safeWidth = paperWidthMm.coerceIn(58, 210)
        val protocol = if (endpoint.port == 631) PrinterProtocol.IPP_PDF else PrinterProtocol.RAW_JETDIRECT
        val compat = if (protocol == PrinterProtocol.IPP_PDF) {
            CompatibilityLevel.SYSTEM_PRINT_SUPPORTED
        } else {
            CompatibilityLevel.MANUAL_CONFIGURATION_REQUIRED
        }
        val identity = PrinterIdentityResolver.resolve(
            rawName = displayName.trim().ifBlank { "LAN প্রিন্টার (${endpoint.port})" },
            transport = PrinterTransportType.WIFI_NETWORK,
            hostAddress = endpoint.host,
            port = endpoint.port
        )
        val px = when {
            safeWidth <= 58 -> 384
            safeWidth <= 80 -> 576
            else -> 595
        }
        val driverId = if (protocol == PrinterProtocol.IPP_PDF) {
            "driver_android_system_print"
        } else {
            "driver_escpos_wifi_network"
        }
        val printer = DiscoveredPrinter(
            id = "lan_manual_${endpoint.host.hashCode()}_${endpoint.port}",
            displayName = identity.rawName,
            deviceIdentifier = "${endpoint.host}:${endpoint.port}",
            maskedIdentifier = PrinterIdentifierMasker.mask(endpoint.host, PrinterTransportType.WIFI_NETWORK),
            transport = PrinterTransportType.WIFI_NETWORK,
            identity = identity,
            protocol = protocol,
            compatibility = compat,
            capabilities = PrinterCapabilities(
                paperWidthMm = safeWidth,
                printableWidthPx = px,
                supportsMonochromeRaster = protocol != PrinterProtocol.IPP_PDF,
                supportsPdfNative = protocol == PrinterProtocol.IPP_PDF
            ),
            recommendedDriverId = driverId,
            candidateDriverIds = listOf(driverId, "driver_android_system_print"),
            notesBn = "ম্যানুয়ালি যুক্ত স্থানীয় LAN প্রিন্টার; ব্যবহারের আগে টেস্ট প্রিন্ট করুন।"
        )
        _uiState.update { state ->
            val updated = (listOf(printer) + state.discoveredPrinters).distinctBy { it.id }
            state.copy(
                discoveredPrinters = updated,
                selectedPrinter = printer,
                selectedDriverId = driverId,
                manualPaperWidthMm = safeWidth,
                previewRenderedText = buildPreviewText(printer),
                activeStep = 4,
                statusMessageBn = "${printer.displayName} (${printer.maskedIdentifier}) যোগ হয়েছে।"
            )
        }
        return true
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

    fun setPreviewCopies(copies: Int) {
        val safe = copies.coerceIn(1, 5)
        _uiState.update { state ->
            val preview = state.selectedPrinter?.let { buildPreviewText(it, copies = safe) }.orEmpty()
            state.copy(previewCopies = safe, previewRenderedText = preview)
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
        if (!hasPrintPermission(actor)) {
            denyRbac("প্রিন্টার সংযোগ")
            return
        }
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
        if (!hasPrintPermission(actor)) {
            denyRbac("টেস্ট প্রিন্ট")
            return
        }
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
        if (!hasPrintPermission(actor)) {
            denyRbac("প্রিন্টার প্রোফাইল সংরক্ষণ")
            return
        }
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

    fun deleteProfile(actor: UserProfileDto?, id: Long) {
        if (!hasPrintPermission(actor)) {
            denyRbac("প্রোফাইল মুছা")
            return
        }
        viewModelScope.launch {
            printerManager.profileRepository.deleteProfile(id)
            _uiState.update { it.copy(statusMessageBn = "প্রিন্টার প্রোফাইল মুছে ফেলা হয়েছে।") }
        }
    }

    fun setDefaultProfile(actor: UserProfileDto?, id: Long) {
        if (!hasPrintPermission(actor)) {
            denyRbac("ডিফল্ট প্রিন্টার নির্ধারণ")
            return
        }
        viewModelScope.launch {
            printerManager.profileRepository.setDefaultProfile(id)
            _uiState.update { it.copy(statusMessageBn = "ডিফল্ট প্রিন্টার হালনাগাদ হয়েছে।") }
        }
    }

    fun renameProfile(actor: UserProfileDto?, id: Long, newName: String) {
        if (!hasPrintPermission(actor)) {
            denyRbac("প্রিন্টারের নাম পরিবর্তন")
            return
        }
        if (newName.trim().isEmpty()) {
            _uiState.update { it.copy(statusMessageBn = "প্রিন্টারের নাম খালি রাখা যাবে না।") }
            return
        }
        viewModelScope.launch {
            printerManager.renameProfile(id, newName)
            _uiState.update { it.copy(statusMessageBn = "প্রিন্টারের নাম পরিবর্তিত হয়েছে।") }
        }
    }

    fun submitPrintJob(
        actor: UserProfileDto?,
        activityContext: Context?,
        savePdfOnly: Boolean = false,
        confirmExternalShare: Boolean = false
    ) {
        if (!hasPrintPermission(actor)) {
            denyRbac("প্রিন্ট")
            return
        }
        val state = _uiState.value
        val input = PrintDocumentInput(
            id = "doc_${System.currentTimeMillis()}",
            title = state.previewTitle.ifBlank { "প্রশাসনিক নথি" },
            type = state.previewDocType,
            textContent = state.previewBody,
            uri = state.previewUri,
            copies = state.previewCopies.coerceIn(1, 5),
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

    fun cancelJob(actor: UserProfileDto?, jobId: String) {
        if (!hasPrintPermission(actor)) {
            denyRbac("প্রিন্ট বাতিল")
            return
        }
        viewModelScope.launch { printerManager.cancelJob(jobId) }
    }

    fun clearCompletedJobs(actor: UserProfileDto?) {
        if (!hasPrintPermission(actor)) {
            denyRbac("কিউ পরিষ্কার")
            return
        }
        printerManager.clearCompletedJobs()
    }

    fun reconnect(actor: UserProfileDto?) {
        if (!hasPrintPermission(actor)) {
            denyRbac("পুনঃসংযোগ")
            return
        }
        viewModelScope.launch {
            val res = printerManager.reconnect()
            _uiState.update {
                it.copy(statusMessageBn = res.getOrNull()?.statusTextBn ?: res.exceptionOrNull()?.message)
            }
        }
    }

    fun disconnect(actor: UserProfileDto?) {
        if (!hasPrintPermission(actor)) {
            denyRbac("সংযোগ বিচ্ছিন্ন")
            return
        }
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
        type: PrintDocumentType = _uiState.value.previewDocType,
        copies: Int = _uiState.value.previewCopies
    ): String {
        val sample = PrintDocumentInput(
            id = "preview",
            title = title,
            type = type,
            textContent = body,
            copies = copies,
            preferredPaperWidthMm = _uiState.value.manualPaperWidthMm
        )
        return printerManager.renderer.renderPreviewText(sample, printer.capabilities)
    }

    class Factory(private val manager: UniversalPrinterManager) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return UniversalPrintHubViewModel(manager) as T
        }
    }
}
