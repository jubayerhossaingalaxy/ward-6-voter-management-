package com.example.data.demo

import com.example.core.datastore.ThemeMode
import com.example.domain.model.UserRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Strictly in-memory mock repository backing Guest Demo Mode.
 *
 * Security Guarantee:
 * - Zero dependency on WardDatabase (production Room SQLite).
 * - Zero dependency on UserManagementRepository, FirebaseAuth, or Firestore.
 * - Zero dependency on production ThemePreferences DataStore.
 * - All state is discarded cleanly on Exit Demo or Reset Demo.
 */
class DemoRepository {

    private val _areas = MutableStateFlow(DemoDataSource.initialAreas())
    val areas: StateFlow<List<DemoArea>> = _areas.asStateFlow()

    private val _records = MutableStateFlow(DemoDataSource.initialRecords())
    val records: StateFlow<List<DemoRecord>> = _records.asStateFlow()

    private val _importJobs = MutableStateFlow(
        listOf(
            DemoImportJob(
                id = 1L,
                fileName = "demo_2col_sample.pdf",
                layoutLabelBn = "২-কলাম বিচ্ছিন্ন (সিমুলেটেড)",
                pageCount = 3,
                columnCount = 2,
                simulatedRecordCount = 6
            )
        )
    )
    val importJobs: StateFlow<List<DemoImportJob>> = _importJobs.asStateFlow()

    private val _reports = MutableStateFlow<List<DemoGeneratedReport>>(emptyList())
    val reports: StateFlow<List<DemoGeneratedReport>> = _reports.asStateFlow()

    private val _activities = MutableStateFlow(
        listOf("ডেমো সেশন শুরু হয়েছে (সম্পূর্ণ কাল্পনিক ইন-মেমরি ডেটা)")
    )
    val activities: StateFlow<List<String>> = _activities.asStateFlow()

    private val _demoThemeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val demoThemeMode: StateFlow<ThemeMode> = _demoThemeMode.asStateFlow()

    private val _simulatedRole = MutableStateFlow(UserRole.VIEWER)
    val simulatedRole: StateFlow<UserRole> = _simulatedRole.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedAreaId = MutableStateFlow<Long?>(null)
    val selectedAreaId: StateFlow<Long?> = _selectedAreaId.asStateFlow()

    val pdfFixtures: List<DemoPdfFixture> = DemoDataSource.pdfFixtures()
    val adminUsers: List<DemoAdminUser> = DemoDataSource.simulatedAdminUsers()
    val adminInvitations: List<DemoAdminInvitation> = DemoDataSource.simulatedInvitations()
    val adminRequests: List<DemoAdminRequest> = DemoDataSource.simulatedRequests()
    val auditLogs: List<DemoAuditEntry> = DemoDataSource.simulatedAuditLogs()

    private var nextRecordId = 100L
    private var nextAreaId = 100L
    private var nextJobId = 100L
    private var nextReportId = 100L

    val filteredRecords = combine(_records, _searchQuery, _selectedAreaId) { all, query, areaId ->
        val q = query.trim().lowercase()
        all.filter { rec ->
            val matchesArea = areaId == null || rec.areaId == areaId
            val matchesQuery = q.isEmpty() ||
                rec.fullNameBn.lowercase().contains(q) ||
                rec.fatherNameBn.lowercase().contains(q) ||
                rec.motherNameBn.lowercase().contains(q) ||
                rec.referenceCode.lowercase().contains(q) ||
                rec.addressBn.lowercase().contains(q) ||
                rec.householdNo.lowercase().contains(q) ||
                rec.areaNameBn.lowercase().contains(q)
            matchesArea && matchesQuery
        }
    }

    fun countForArea(areaId: Long) = _records.map { list -> list.count { it.areaId == areaId } }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedAreaId(areaId: Long?) {
        _selectedAreaId.value = areaId
    }

    fun setDemoThemeMode(mode: ThemeMode) {
        _demoThemeMode.value = mode
        log("ডেমো থিম পরিবর্তিত: ${mode.labelBn} (প্রোডাকশন সেটিংস অপরিবর্তিত)")
    }

    fun switchSimulatedRole(role: UserRole) {
        _simulatedRole.value = role
        log("রোল সিমুলেশন: ${role.displayNameBn} (শুধু দেখার জন্য — কোনো প্রকৃত অধিকার নেই)")
    }

    fun addDemoArea(code: String, nameBn: String, descriptionBn: String): Boolean {
        val cleanCode = code.trim().uppercase()
        val cleanName = nameBn.trim()
        if (cleanCode.isBlank() || cleanName.isBlank()) return false
        if (_areas.value.any { it.areaCode == cleanCode }) return false
        _areas.value = _areas.value + DemoArea(
            id = nextAreaId++,
            areaCode = cleanCode,
            nameBn = cleanName,
            descriptionBn = descriptionBn.trim().ifBlank { "কাল্পনিক ডেমো এলাকা" }
        )
        log("কাল্পনিক এলাকা যুক্ত: $cleanName ($cleanCode)")
        return true
    }

    fun simulatePdfImport(fixture: DemoPdfFixture): DemoImportJob {
        val simulatedCount = fixture.previewColumns.sumOf { it.size }
        val job = DemoImportJob(
            id = nextJobId++,
            fileName = fixture.fileName,
            layoutLabelBn = fixture.layoutLabelBn,
            pageCount = fixture.pageCount,
            columnCount = fixture.columnCount,
            simulatedRecordCount = simulatedCount
        )
        _importJobs.value = listOf(job) + _importJobs.value
        log("সিমুলেটেড PDF প্রিভিউ সম্পন্ন: ${fixture.fileName} (আসল PDF প্রসেসিং নয়)")
        return job
    }

    fun generateSampleReport(titleBn: String, subtitleBn: String, perPage: Int): DemoGeneratedReport {
        val total = _records.value.size
        val safePerPage = perPage.coerceIn(4, 14)
        val pages = if (total == 0) 1 else (total + safePerPage - 1) / safePerPage
        val report = DemoGeneratedReport(
            id = nextReportId++,
            titleBn = titleBn.trim().ifBlank { "কাল্পনিক ডেমো রিপোর্ট" },
            subtitleBn = subtitleBn.trim().ifBlank { "সিমুলেটেড সংকলন — আসল নথি নয়" },
            recordCount = total,
            pageCount = pages,
            summaryBn = "ডেমো রিপোর্ট তৈরি (সিমুলেটেড, কোনো ফাইল ডিভাইসে বা ক্লাউডে সংরক্ষণ করা হয়নি)"
        )
        _reports.value = listOf(report) + _reports.value
        log("নমুনা রিপোর্ট জেনারেট: ${report.titleBn} (সিমুলেটেড)")
        return report
    }

    fun resetDemoSession() {
        _areas.value = DemoDataSource.initialAreas()
        _records.value = DemoDataSource.initialRecords()
        _importJobs.value = listOf(
            DemoImportJob(
                id = 1L,
                fileName = "demo_2col_sample.pdf",
                layoutLabelBn = "২-কলাম বিচ্ছিন্ন (সিমুলেটেড)",
                pageCount = 3,
                columnCount = 2,
                simulatedRecordCount = 6
            )
        )
        _reports.value = emptyList()
        _demoThemeMode.value = ThemeMode.SYSTEM
        _simulatedRole.value = UserRole.VIEWER
        _searchQuery.value = ""
        _selectedAreaId.value = null
        _activities.value = listOf("ডেমো সেশন রিসেট সম্পন্ন হয়েছে (প্রাথমিক কাল্পনিক ডেটা পুনরুদ্ধার)")
        nextRecordId = 100L
        nextAreaId = 100L
        nextJobId = 100L
        nextReportId = 100L
    }

    private fun log(message: String) {
        _activities.value = (listOf(message) + _activities.value).take(20)
    }
}
