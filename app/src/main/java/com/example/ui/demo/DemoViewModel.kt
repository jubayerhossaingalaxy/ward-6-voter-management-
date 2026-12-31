package com.example.ui.demo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.BackupMetadataEntity
import com.example.core.database.CandidateProfileEntity
import com.example.core.database.DocumentMetadataEntity
import com.example.core.database.DocumentTemplateEntity
import com.example.core.database.ImportJobEntity
import com.example.core.database.PrintHistoryEntity
import com.example.core.database.PrinterProfileEntity
import com.example.core.database.WardDatabase
import com.example.core.datastore.ThemeMode
import com.example.data.demo.DemoActivityItem
import com.example.data.demo.DemoRealStats
import com.example.data.demo.DemoRecordSummary
import com.example.data.demo.DemoRepository
import com.example.data.repository.LocalWardRepository
import com.example.domain.model.AccountStatus
import com.example.domain.model.AppSession
import com.example.domain.model.Permission
import com.example.domain.model.UserRole
import com.example.domain.usecase.RbacEvaluator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DemoTab(val labelBn: String) {
    HOME("হোম"),
    SEARCH("অনুসন্ধান"),
    AREAS("এলাকা"),
    PDF("PDF"),
    REPORTS("ডকুমেন্ট"),
    DESIGN_STUDIO("স্টুডিও"),
    CANDIDATES("প্রার্থী"),
    PRINT_HUB("প্রিন্ট"),
    BACKUP("ব্যাকআপ"),
    STATS("পরিসংখ্যান"),
    ADMIN("অ্যাডমিন"),
    SETTINGS("সেটিংস")
}

/**
 * Full-coverage read-only Demo Mode ViewModel bound to the exact same real Room DB.
 * Zero fake data, zero DB mutations, zero Firebase Auth/Firestore bypass.
 */
class DemoViewModel(
    val repository: DemoRepository = DemoRepository()
) : ViewModel() {

    class Factory(
        private val localWardRepository: LocalWardRepository,
        private val database: WardDatabase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DemoViewModel(DemoRepository(localWardRepository, database)) as T
        }
    }

    init {
        viewModelScope.launch {
            repository.ensureRealAreasAvailable()
        }
    }

    private val _session = MutableStateFlow(AppSession.Demo(UserRole.VIEWER))
    val session: StateFlow<AppSession.Demo> = _session.asStateFlow()

    val demoThemeMode: StateFlow<ThemeMode> = repository.demoThemeMode
    val simulatedRole: StateFlow<UserRole> = repository.simulatedRole
    val searchQuery: StateFlow<String> = repository.searchQuery
    val selectedAreaId: StateFlow<Long?> = repository.selectedAreaId
    val selectedGender: StateFlow<String> = repository.selectedGender
    val sessionNotes: StateFlow<List<String>> = repository.sessionNotes

    val areas: StateFlow<List<AreaConfigurationEntity>> = repository.areas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recordCount: StateFlow<Int> = repository.recordCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val filteredRecords: StateFlow<List<DemoRecordSummary>> = repository.filteredRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val realStats: StateFlow<DemoRealStats> = repository.realStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DemoRealStats())

    val importJobs: StateFlow<List<ImportJobEntity>> = repository.importJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val documents: StateFlow<List<DocumentMetadataEntity>> = repository.documents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val documentTemplates: StateFlow<List<DocumentTemplateEntity>> = repository.documentTemplates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val candidateProfiles: StateFlow<List<CandidateProfileEntity>> = repository.candidateProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val backups: StateFlow<List<BackupMetadataEntity>> = repository.backups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val printerProfiles: StateFlow<List<PrinterProfileEntity>> = repository.printerProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val printHistory: StateFlow<List<PrintHistoryEntity>> = repository.printHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentActivityMeta: StateFlow<List<DemoActivityItem>> = repository.recentActivityMeta
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedTab = MutableStateFlow(DemoTab.HOME)
    val selectedTab: StateFlow<DemoTab> = _selectedTab.asStateFlow()

    private val _lastFeedback = MutableStateFlow<String?>(null)
    val lastFeedback: StateFlow<String?> = _lastFeedback.asStateFlow()

    private val _selectedRecord = MutableStateFlow<DemoRecordSummary?>(null)
    val selectedRecord: StateFlow<DemoRecordSummary?> = _selectedRecord.asStateFlow()

    private val _showAboutDialog = MutableStateFlow(false)
    val showAboutDialog: StateFlow<Boolean> = _showAboutDialog.asStateFlow()

    private val _showPrivacyDialog = MutableStateFlow(false)
    val showPrivacyDialog: StateFlow<Boolean> = _showPrivacyDialog.asStateFlow()

    fun selectTab(tab: DemoTab) {
        if (tab == DemoTab.ADMIN && !canPreviewAdmin()) {
            _lastFeedback.value = "ভূমিকা প্রিভিউ (${simulatedRole.value.displayNameBn}) এর জন্য অ্যাডমিন প্যানেল লুকানো আছে।"
            return
        }
        _selectedTab.value = tab
    }

    fun switchRole(role: UserRole) {
        repository.switchSimulatedRole(role)
        _session.value = _session.value.copy(simulatedRole = role)
        if (_selectedTab.value == DemoTab.ADMIN && !canPreviewAdmin()) {
            _selectedTab.value = DemoTab.HOME
        }
        _lastFeedback.value = "ভূমিকা প্রিভিউ: ${role.displayNameBn} (শুধু UI — প্রকৃত অধিকার নেই)"
    }

    fun canPreviewAdmin(): Boolean {
        val role = simulatedRole.value
        return role == UserRole.SUPER_ADMIN || role == UserRole.ADMIN
    }

    fun hasSimulatedPermission(permission: Permission): Boolean {
        return RbacEvaluator.hasPermission(
            role = simulatedRole.value,
            status = AccountStatus.ACTIVE,
            permission = permission,
            isOnline = true
        )
    }

    fun setSearchQuery(query: String) = repository.setSearchQuery(query)
    fun setAreaFilter(areaId: Long?) = repository.setSelectedAreaId(areaId)
    fun setGenderFilter(gender: String) = repository.setSelectedGender(gender)
    fun setSelectedRecord(record: DemoRecordSummary?) { _selectedRecord.value = record }
    fun setShowAboutDialog(show: Boolean) { _showAboutDialog.value = show }
    fun setShowPrivacyDialog(show: Boolean) { _showPrivacyDialog.value = show }

    fun setDemoTheme(mode: ThemeMode) {
        repository.setDemoThemeMode(mode)
        _lastFeedback.value = "ডেমো থিম: ${mode.labelBn} (প্রোডাকশন সেটিংস অপরিবর্তিত)"
    }

    fun blockProtectedAction(actionName: String) {
        _lastFeedback.value = "রিড-অনলি ডেমো: '$actionName' করতে অনুমোদিত Google লগইন প্রয়োজন।"
    }

    fun clearFeedback() {
        _lastFeedback.value = null
    }

    fun resetDemoSession() {
        repository.resetDemoSession()
        _session.value = AppSession.Demo(UserRole.VIEWER)
        _selectedTab.value = DemoTab.HOME
        _selectedRecord.value = null
        _showAboutDialog.value = false
        _showPrivacyDialog.value = false
        _lastFeedback.value = "ডেমো UI অবস্থা রিসেট হয়েছে (প্রকৃত ডেটাবেস অক্ষত)।"
    }
}
