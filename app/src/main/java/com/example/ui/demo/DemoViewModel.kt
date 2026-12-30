package com.example.ui.demo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.datastore.ThemeMode
import com.example.data.demo.DemoArea
import com.example.data.demo.DemoGeneratedReport
import com.example.data.demo.DemoImportJob
import com.example.data.demo.DemoPdfFixture
import com.example.data.demo.DemoRecord
import com.example.data.demo.DemoRepository
import com.example.domain.model.AppSession
import com.example.domain.model.Permission
import com.example.domain.model.UserRole
import com.example.domain.usecase.RbacEvaluator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn

enum class DemoTab(val labelBn: String) {
    HOME("হোম"),
    SEARCH("অনুসন্ধান"),
    AREAS("এলাকা"),
    PDF("PDF"),
    REPORTS("রিপোর্ট"),
    STATS("পরিসংখ্যান"),
    ADMIN("অ্যাডমিন"),
    SETTINGS("সেটিংস")
}

/**
 * Completely isolated ViewModel for Guest Demo Mode.
 * Never receives AppContainer, WardDatabase, FirebaseAuth, or UserManagementRepository.
 */
class DemoViewModel(
    val repository: DemoRepository = DemoRepository()
) : ViewModel() {

    private val _session = MutableStateFlow(AppSession.Demo(UserRole.VIEWER))
    val session: StateFlow<AppSession.Demo> = _session.asStateFlow()

    val demoThemeMode: StateFlow<ThemeMode> = repository.demoThemeMode
    val simulatedRole: StateFlow<UserRole> = repository.simulatedRole
    val areas: StateFlow<List<DemoArea>> = repository.areas
    val records: StateFlow<List<DemoRecord>> = repository.records
    val importJobs: StateFlow<List<DemoImportJob>> = repository.importJobs
    val reports: StateFlow<List<DemoGeneratedReport>> = repository.reports
    val activities: StateFlow<List<String>> = repository.activities
    val searchQuery: StateFlow<String> = repository.searchQuery
    val selectedAreaId: StateFlow<Long?> = repository.selectedAreaId

    val filteredRecords: StateFlow<List<DemoRecord>> = repository.filteredRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), repository.records.value)

    private val _selectedTab = MutableStateFlow(DemoTab.HOME)
    val selectedTab: StateFlow<DemoTab> = _selectedTab.asStateFlow()

    private val _selectedFixture = MutableStateFlow<DemoPdfFixture>(repository.pdfFixtures.first())
    val selectedFixture: StateFlow<DemoPdfFixture> = _selectedFixture.asStateFlow()

    private val _lastFeedback = MutableStateFlow<String?>(null)
    val lastFeedback: StateFlow<String?> = _lastFeedback.asStateFlow()

    private val _selectedRecord = MutableStateFlow<DemoRecord?>(null)
    val selectedRecord: StateFlow<DemoRecord?> = _selectedRecord.asStateFlow()

    fun selectTab(tab: DemoTab) {
        if (tab == DemoTab.ADMIN && !canPreviewAdmin()) {
            _lastFeedback.value = "সিমুলেটেড ভূমিকা (${simulatedRole.value.displayNameBn}) এর জন্য অ্যাডমিন প্রিভিউ লুকানো।"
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
        _lastFeedback.value = "সিমুলেটেড ভূমিকা: ${role.displayNameBn} (কোনো প্রকৃত অধিকার নেই)"
    }

    fun canPreviewAdmin(): Boolean {
        val role = simulatedRole.value
        return role == UserRole.SUPER_ADMIN || role == UserRole.ADMIN
    }

    fun hasSimulatedPermission(permission: Permission): Boolean {
        return RbacEvaluator.hasPermission(
            role = simulatedRole.value,
            status = com.example.domain.model.AccountStatus.ACTIVE,
            permission = permission,
            isOnline = true
        )
    }

    fun setSearchQuery(query: String) = repository.setSearchQuery(query)
    fun setAreaFilter(areaId: Long?) = repository.setSelectedAreaId(areaId)
    fun setSelectedRecord(record: DemoRecord?) { _selectedRecord.value = record }
    fun selectFixture(fixture: DemoPdfFixture) { _selectedFixture.value = fixture }

    fun setDemoTheme(mode: ThemeMode) {
        repository.setDemoThemeMode(mode)
        _lastFeedback.value = "ডেমো থিম: ${mode.labelBn} (প্রোডাকশন সেটিংস অপরিবর্তিত)"
    }

    fun addDemoArea(code: String, nameBn: String, descBn: String) {
        val ok = repository.addDemoArea(code, nameBn, descBn)
        _lastFeedback.value = if (ok) {
            "কাল্পনিক এলাকা যুক্ত হয়েছে: $nameBn (শুধু মেমরিতে)"
        } else {
            "সঠিক কোড ও নাম দিন (একই কোড পুনরায় হবে না)।"
        }
    }

    fun runSimulatedImport(fixture: DemoPdfFixture) {
        _selectedFixture.value = fixture
        val job = repository.simulatePdfImport(fixture)
        _lastFeedback.value = "সিমুলেটেড প্রিভিউ সম্পন্ন: ${job.fileName} (${job.columnCount} কলাম) — আসল PDF প্রসেসিং নয়।"
    }

    fun generateSampleReport(title: String, subtitle: String, perPage: Int) {
        val rep = repository.generateSampleReport(title, subtitle, perPage)
        _lastFeedback.value = rep.summaryBn
    }

    fun blockProtectedAction(actionName: String) {
        _lastFeedback.value = "ডেমো মোডে নিষিদ্ধ: '$actionName' এর জন্য প্রোডাকশন লগইন প্রয়োজন।"
    }

    fun clearFeedback() {
        _lastFeedback.value = null
    }

    fun resetDemoSession() {
        repository.resetDemoSession()
        _session.value = AppSession.Demo(UserRole.VIEWER)
        _selectedTab.value = DemoTab.HOME
        _selectedFixture.value = repository.pdfFixtures.first()
        _selectedRecord.value = null
        _lastFeedback.value = "ডেমো সেশন রিসেট হয়েছে (কাল্পনিক প্রাথমিক ডেটা পুনরুদ্ধার)।"
    }
}
