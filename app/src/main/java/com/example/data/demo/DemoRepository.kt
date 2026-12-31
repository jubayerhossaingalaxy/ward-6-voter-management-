package com.example.data.demo

import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.BackupMetadataEntity
import com.example.core.database.CandidateProfileEntity
import com.example.core.database.DocumentMetadataEntity
import com.example.core.database.DocumentTemplateEntity
import com.example.core.database.ImportJobEntity
import com.example.core.database.PrintHistoryEntity
import com.example.core.database.PrinterProfileEntity
import com.example.core.database.WardDatabase
import com.example.core.datastore.ThemeMode
import com.example.data.repository.LocalWardRepository
import com.example.domain.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Strictly READ-ONLY repository connecting Demo Mode to the exact same local Room database
 * (`ward6_local_records.db`) used by Production Mode.
 *
 * Guarantees:
 * - Zero fake/dummy/synthetic records are ever created or returned.
 * - Zero writes, updates, deletes, or resets ever happen to the real Room database.
 * - Zero Firebase Auth/Firestore calls happen in Demo Mode.
 * - Personal voter record fields are projected to privacy-safe masked metadata (`DemoRecordSummary`).
 */
class DemoRepository(
    private val localWardRepository: LocalWardRepository? = null,
    private val database: WardDatabase? = null
) {

    val isConnectedToRealDb: Boolean = localWardRepository != null || database != null

    val areas: Flow<List<AreaConfigurationEntity>> =
        localWardRepository?.areas ?: flowOf(emptyList())

    val recordCount: Flow<Int> =
        localWardRepository?.recordCount ?: flowOf(0)

    private val rawRecords: Flow<List<AuthorizedRecordEntity>> =
        localWardRepository?.allRecords ?: flowOf(emptyList())

    val maskedRecords: Flow<List<DemoRecordSummary>> = rawRecords.map { list ->
        list.map { rec ->
            DemoRecordSummary(
                id = rec.id,
                maskedSerial = DemoDataSource.maskSerial(rec.serialCode),
                areaId = rec.areaId,
                areaNameBn = rec.areaNameBn,
                gender = rec.gender,
                verificationStatus = rec.verificationStatus,
                dataSource = rec.dataSource,
                sourceDocumentName = rec.sourceDocumentName,
                sourcePage = rec.sourcePage,
                confidence = rec.confidence,
                updatedAt = rec.updatedAt
            )
        }
    }

    val realStats: Flow<DemoRealStats> = rawRecords.map { list ->
        DemoRealStats(
            totalRecords = list.size,
            maleCount = list.count { it.gender.equals("MALE", ignoreCase = true) },
            femaleCount = list.count { it.gender.equals("FEMALE", ignoreCase = true) },
            otherGenderCount = list.count {
                !it.gender.equals("MALE", ignoreCase = true) &&
                    !it.gender.equals("FEMALE", ignoreCase = true)
            },
            verifiedCount = list.count { it.verificationStatus.equals("VERIFIED", ignoreCase = true) },
            pendingCount = list.count { !it.verificationStatus.equals("VERIFIED", ignoreCase = true) },
            pdfSourceCount = list.count { it.dataSource.equals("PDF_IMPORT", ignoreCase = true) },
            manualSourceCount = list.count { !it.dataSource.equals("PDF_IMPORT", ignoreCase = true) },
            countsByAreaId = list.groupingBy { it.areaId }.eachCount()
        )
    }

    val importJobs: Flow<List<ImportJobEntity>> =
        localWardRepository?.importJobs ?: flowOf(emptyList())

    val documents: Flow<List<DocumentMetadataEntity>> =
        localWardRepository?.documents ?: flowOf(emptyList())

    val documentTemplates: Flow<List<DocumentTemplateEntity>> =
        localWardRepository?.documentTemplates ?: flowOf(emptyList())

    val candidateProfiles: Flow<List<CandidateProfileEntity>> =
        localWardRepository?.candidateProfiles ?: flowOf(emptyList())

    val backups: Flow<List<BackupMetadataEntity>> =
        localWardRepository?.backups ?: flowOf(emptyList())

    val printerProfiles: Flow<List<PrinterProfileEntity>> =
        database?.printerProfileDao()?.observeProfiles() ?: flowOf(emptyList())

    val printHistory: Flow<List<PrintHistoryEntity>> =
        database?.printHistoryDao()?.observeHistory() ?: flowOf(emptyList())

    val recentActivityMeta: Flow<List<DemoActivityItem>> =
        localWardRepository?.recentActivities?.map { logs ->
            logs.take(15).map {
                DemoActivityItem(
                    id = it.id,
                    actionType = it.actionType,
                    status = it.status,
                    timestamp = it.timestamp
                )
            }
        } ?: flowOf(emptyList())

    // In-memory UI preview state ONLY (never mutates real DB or production DataStore).
    private val _demoThemeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val demoThemeMode: StateFlow<ThemeMode> = _demoThemeMode.asStateFlow()

    private val _simulatedRole = MutableStateFlow(UserRole.VIEWER)
    val simulatedRole: StateFlow<UserRole> = _simulatedRole.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedAreaId = MutableStateFlow<Long?>(null)
    val selectedAreaId: StateFlow<Long?> = _selectedAreaId.asStateFlow()

    private val _selectedGender = MutableStateFlow("ALL")
    val selectedGender: StateFlow<String> = _selectedGender.asStateFlow()

    private val _sessionNotes = MutableStateFlow(
        listOf("ডেমো সেশন চালু — প্রকৃত স্থানীয় ডেটাবেস রিড-অনলি সংযুক্ত")
    )
    val sessionNotes: StateFlow<List<String>> = _sessionNotes.asStateFlow()

    val filteredRecords: Flow<List<DemoRecordSummary>> = combine(
        maskedRecords,
        _searchQuery,
        _selectedAreaId,
        _selectedGender
    ) { all, query, areaId, gender ->
        val q = query.trim().lowercase()
        all.filter { rec ->
            val matchesArea = areaId == null || rec.areaId == areaId
            val matchesGender = gender == "ALL" || rec.gender.equals(gender, ignoreCase = true)
            val matchesQuery = q.isEmpty() ||
                rec.maskedSerial.lowercase().contains(q) ||
                rec.areaNameBn.lowercase().contains(q) ||
                rec.sourceDocumentName.lowercase().contains(q) ||
                rec.dataSourceLabelBn.lowercase().contains(q) ||
                rec.verificationLabelBn.lowercase().contains(q)
            matchesArea && matchesGender && matchesQuery
        }
    }

    suspend fun ensureRealAreasAvailable() {
        localWardRepository?.ensureProductionAreasInitialized()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedAreaId(areaId: Long?) {
        _selectedAreaId.value = areaId
    }

    fun setSelectedGender(gender: String) {
        _selectedGender.value = gender
    }

    fun setDemoThemeMode(mode: ThemeMode) {
        _demoThemeMode.value = mode
        appendNote("ডেমো থিম: ${mode.labelBn} (প্রোডাকশন সেটিংস অপরিবর্তিত)")
    }

    fun switchSimulatedRole(role: UserRole) {
        _simulatedRole.value = role
        appendNote("ভূমিকা প্রিভিউ: ${role.displayNameBn} (শুধু UI প্রদর্শন — প্রকৃত অধিকার অপরিবর্তিত)")
    }

    /**
     * Resets ONLY transient in-memory UI preview state.
     * NEVER deletes, modifies, or resets any real record in Room SQLite.
     */
    fun resetDemoSession() {
        _demoThemeMode.value = ThemeMode.SYSTEM
        _simulatedRole.value = UserRole.VIEWER
        _searchQuery.value = ""
        _selectedAreaId.value = null
        _selectedGender.value = "ALL"
        _sessionNotes.value = listOf("ডেমো UI অবস্থা রিসেট হয়েছে (প্রকৃত ডেটাবেস সম্পূর্ণ অক্ষত)")
    }

    private fun appendNote(message: String) {
        _sessionNotes.value = (listOf(message) + _sessionNotes.value).take(15)
    }
}
