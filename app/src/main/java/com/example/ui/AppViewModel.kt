package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppContainer
import com.example.core.common.AsyncOperationState
import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.BackupMetadataEntity
import com.example.core.database.CandidateProfileEntity
import com.example.core.database.DocumentMetadataEntity
import com.example.core.database.DocumentTemplateEntity
import com.example.core.database.ImportJobEntity
import com.example.core.database.ImportPageResultEntity
import com.example.core.database.LocalActivityLogEntity
import com.example.core.database.LocalProfileEntity
import com.example.core.database.SearchHistoryEntity
import com.example.core.datastore.ThemeMode
import com.example.core.security.BackupPreview
import com.example.data.ai.AiTaskMode
import com.example.data.ai.BannerImageSize
import com.example.domain.model.AccountStatus
import com.example.domain.model.AppSession
import com.example.domain.model.AuditLogDto
import com.example.domain.model.FixtureTestResult
import com.example.domain.model.SessionGuard
import com.example.domain.model.InvitationDto
import com.example.domain.model.PageInspectionResult
import com.example.domain.model.RegistrationRequestDto
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole
import com.example.domain.usecase.OfflineProfilePolicy
import com.example.domain.usecase.RbacEvaluator
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface AuthGateState {
    data object Initializing : AuthGateState
    data object SignedOut : AuthGateState
    data class UnverifiedEmail(val email: String) : AuthGateState
    data class NeedsInvitation(val uid: String, val email: String, val displayName: String) : AuthGateState
    data class PendingApproval(val profile: UserProfileDto) : AuthGateState
    data class Rejected(val profile: UserProfileDto) : AuthGateState
    data class Suspended(val profile: UserProfileDto) : AuthGateState
    data class Active(val profile: UserProfileDto) : AuthGateState
    data class SessionError(val message: String) : AuthGateState
}

data class PdfUiState(
    val isProcessing: Boolean = false,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val lastFileName: String = "",
    val lastFileSizeBytes: Long = 0L,
    val lastUriString: String = "",
    val lastStatusMessage: String? = null,
    val lastInspection: List<PageInspectionResult> = emptyList(),
    val lastJobId: Long? = null,
    val previewBitmap: Bitmap? = null,
    val fixtureResults: List<FixtureTestResult> = emptyList()
)

data class BackupUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val preview: BackupPreview? = null
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AppViewModel(private val container: AppContainer) : ViewModel() {

    private val auth: FirebaseAuth = Firebase.auth

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages = _toastMessages.asSharedFlow()

    val themeMode: StateFlow<ThemeMode> = container.themePreferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    val onboardingCompleted: StateFlow<Boolean> = container.themePreferences.onboardingCompleted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val selectedAreaCode: StateFlow<String?> = container.themePreferences.selectedAreaCode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val maskedDisplay: StateFlow<Boolean> = container.themePreferences.maskedDisplayEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val isOnline: StateFlow<Boolean> = container.networkMonitor.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.networkMonitor.isCurrentlyOnline())

    // Auth & RBAC State
    private val _authGateState = MutableStateFlow<AuthGateState>(AuthGateState.Initializing)
    val authGateState: StateFlow<AuthGateState> = _authGateState.asStateFlow()

    private val _currentUser = MutableStateFlow<FirebaseUser?>(auth.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _invitationSubmitting = MutableStateFlow(false)
    val invitationSubmitting: StateFlow<Boolean> = _invitationSubmitting.asStateFlow()

    private val _invitationError = MutableStateFlow<String?>(null)
    val invitationError: StateFlow<String?> = _invitationError.asStateFlow()

    // Admin Firestore Streams (strictly started only when ACTIVE ADMIN/SUPER_ADMIN)
    private val _allUsers = MutableStateFlow<List<UserProfileDto>>(emptyList())
    val allUsers: StateFlow<List<UserProfileDto>> = _allUsers.asStateFlow()

    private val _invitations = MutableStateFlow<List<InvitationDto>>(emptyList())
    val invitations: StateFlow<List<InvitationDto>> = _invitations.asStateFlow()

    private val _registrationRequests = MutableStateFlow<List<RegistrationRequestDto>>(emptyList())
    val registrationRequests: StateFlow<List<RegistrationRequestDto>> = _registrationRequests.asStateFlow()

    private val _auditLogs = MutableStateFlow<List<AuditLogDto>>(emptyList())
    val auditLogs: StateFlow<List<AuditLogDto>> = _auditLogs.asStateFlow()

    private val _lastGeneratedInviteCode = MutableStateFlow<String?>(null)
    val lastGeneratedInviteCode: StateFlow<String?> = _lastGeneratedInviteCode.asStateFlow()

    private val _adminStatusMessage = MutableStateFlow<String?>(null)
    val adminStatusMessage: StateFlow<String?> = _adminStatusMessage.asStateFlow()

    private var profileListenerJob: Job? = null
    private var adminListenersJob: Job? = null
    private var currentListeningUid: String? = null

    /** RBAC-09: true while the active session is served from the cached (not freshly verified) profile. */
    private var usingCachedProfile = false

    // Local Room Data
    val areas: StateFlow<List<AreaConfigurationEntity>> = container.localWardRepository.areas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allRecords: StateFlow<List<AuthorizedRecordEntity>> = container.localWardRepository.allRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val documents: StateFlow<List<DocumentMetadataEntity>> = container.localWardRepository.documents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val importJobs: StateFlow<List<ImportJobEntity>> = container.localWardRepository.importJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentActivities: StateFlow<List<LocalActivityLogEntity>> = container.localWardRepository.recentActivities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val backups: StateFlow<List<BackupMetadataEntity>> = container.localWardRepository.backups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = container.localWardRepository.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val documentTemplates: StateFlow<List<DocumentTemplateEntity>> = container.localWardRepository.documentTemplates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val candidateProfiles: StateFlow<List<CandidateProfileEntity>> = container.localWardRepository.candidateProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Advanced Search State
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchField = MutableStateFlow("ALL")
    val searchField: StateFlow<String> = _searchField.asStateFlow()

    private val _selectedAreaFilterId = MutableStateFlow<Long?>(null)
    val selectedAreaFilterId: StateFlow<Long?> = _selectedAreaFilterId.asStateFlow()

    private val _genderFilter = MutableStateFlow("ALL")
    val genderFilter: StateFlow<String> = _genderFilter.asStateFlow()

    private val _sortOrder = MutableStateFlow("SERIAL_ASC")
    val sortOrder: StateFlow<String> = _sortOrder.asStateFlow()

    private val _pageLimit = MutableStateFlow(50)
    val pageLimit: StateFlow<Int> = _pageLimit.asStateFlow()

    private data class SearchCriteria(
        val query: String,
        val field: String,
        val areaId: Long?,
        val gender: String,
        val sort: String,
        val limit: Int
    )

    private val searchCriteriaFlow = combine(
        combine(_searchQuery, _searchField, _selectedAreaFilterId) { q, f, a -> Triple(q, f, a) },
        combine(_genderFilter, _sortOrder, _pageLimit) { g, s, l -> Triple(g, s, l) }
    ) { first, second ->
        SearchCriteria(
            query = first.first,
            field = first.second,
            areaId = first.third,
            gender = second.first,
            sort = second.second,
            limit = second.third
        )
    }

    val filteredRecords: StateFlow<List<AuthorizedRecordEntity>> =
        searchCriteriaFlow
            .flatMapLatest { c ->
                container.localWardRepository.searchRecordsAdvanced(
                    query = c.query,
                    field = c.field,
                    areaId = c.areaId,
                    gender = c.gender,
                    sortOrder = c.sort,
                    limit = c.limit,
                    offset = 0
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalMatchingCount: StateFlow<Int> =
        searchCriteriaFlow
            .flatMapLatest { c ->
                container.localWardRepository.countRecordsAdvanced(
                    query = c.query,
                    field = c.field,
                    areaId = c.areaId,
                    gender = c.gender
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    // PDF Engine State
    private val _pdfUiState = MutableStateFlow(PdfUiState())
    val pdfUiState: StateFlow<PdfUiState> = _pdfUiState.asStateFlow()

    // Document Generator State
    private val _docGenerating = MutableStateFlow(false)
    val docGenerating: StateFlow<Boolean> = _docGenerating.asStateFlow()

    private val _docStatusMessage = MutableStateFlow<String?>(null)
    val docStatusMessage: StateFlow<String?> = _docStatusMessage.asStateFlow()

    // Backup/Restore State
    private val _backupUiState = MutableStateFlow(BackupUiState())
    val backupUiState: StateFlow<BackupUiState> = _backupUiState.asStateFlow()

    // AI Studio State
    private val _aiAnalysisState = MutableStateFlow<AsyncOperationState>(AsyncOperationState.Idle)
    val aiAnalysisState: StateFlow<AsyncOperationState> = _aiAnalysisState.asStateFlow()

    private val _aiImageState = MutableStateFlow<AsyncOperationState>(AsyncOperationState.Idle)
    val aiImageState: StateFlow<AsyncOperationState> = _aiImageState.asStateFlow()

    private val _generatedBannerBitmap = MutableStateFlow<Bitmap?>(null)
    val generatedBannerBitmap: StateFlow<Bitmap?> = _generatedBannerBitmap.asStateFlow()

    private val _editingRecord = MutableStateFlow<AuthorizedRecordEntity?>(null)
    val editingRecord: StateFlow<AuthorizedRecordEntity?> = _editingRecord.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        _currentUser.value = user
        if (user == null) {
            detachRemoteListeners()
            _authGateState.value = AuthGateState.SignedOut
        } else {
            attachForUser(user)
        }
    }

    init {
        viewModelScope.launch {
            container.localWardRepository.ensureProductionAreasInitialized()
        }
        // RBAC-09: re-verify as soon as connectivity returns so a remote suspension/downgrade
        // takes effect on the device without waiting for an app restart.
        viewModelScope.launch {
            container.networkMonitor.isOnline.collect { online ->
                if (online) reverifyAfterReconnect()
            }
        }
        auth.addAuthStateListener(authStateListener)
        val initialUser = auth.currentUser
        if (initialUser != null) {
            attachForUser(initialUser)
        } else {
            _authGateState.value = AuthGateState.SignedOut
        }
    }

    override fun onCleared() {
        auth.removeAuthStateListener(authStateListener)
        detachRemoteListeners()
        super.onCleared()
    }

    fun onAuthSucceeded() {
        val user = auth.currentUser ?: return
        _currentUser.value = user
        attachForUser(user, forceRefresh = true)
    }

    fun refreshProfile() {
        val user = auth.currentUser ?: run {
            _authGateState.value = AuthGateState.SignedOut
            return
        }
        viewModelScope.launch {
            runCatching { user.reload() }
            attachForUser(user, forceRefresh = true)
        }
    }

    fun onSignedOut() {
        detachRemoteListeners()
        _currentUser.value = null
        _invitationError.value = null
        _lastGeneratedInviteCode.value = null
        _adminStatusMessage.value = null
        _authGateState.value = AuthGateState.SignedOut
    }

    private fun detachRemoteListeners() {
        profileListenerJob?.cancel()
        profileListenerJob = null
        adminListenersJob?.cancel()
        adminListenersJob = null
        currentListeningUid = null
        usingCachedProfile = false
        _allUsers.value = emptyList()
        _invitations.value = emptyList()
        _registrationRequests.value = emptyList()
        _auditLogs.value = emptyList()
    }

    /** RBAC-09: a profile served from cache (or refused as stale) is re-verified once the device is online. */
    private fun reverifyAfterReconnect() {
        val user = auth.currentUser ?: return
        val needsReverify = usingCachedProfile || _authGateState.value is AuthGateState.SessionError
        if (!needsReverify || !user.isEmailVerified) return
        attachForUser(user, forceRefresh = true)
    }

    private fun applyCachedProfileOffline(cached: LocalProfileEntity) {
        usingCachedProfile = true
        applyProfileState(
            UserProfileDto(
                uid = cached.uid,
                displayName = cached.displayName,
                email = cached.email,
                role = cached.role,
                status = cached.status,
                permissionVersion = cached.permissionVersion
            ),
            isFreshOnline = false
        )
    }

    private fun detachAdminListeners() {
        adminListenersJob?.cancel()
        adminListenersJob = null
        _allUsers.value = emptyList()
        _invitations.value = emptyList()
        _registrationRequests.value = emptyList()
        _auditLogs.value = emptyList()
    }

    private fun attachForUser(user: FirebaseUser, forceRefresh: Boolean = false) {
        if (!forceRefresh && currentListeningUid == user.uid && profileListenerJob?.isActive == true) {
            return
        }
        detachRemoteListeners()
        currentListeningUid = user.uid

        val email = user.email.orEmpty().lowercase()
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")

        if (!user.isEmailVerified) {
            _authGateState.value = AuthGateState.UnverifiedEmail(email)
            return
        }

        _authGateState.value = AuthGateState.Initializing

        profileListenerJob = viewModelScope.launch {
            val online = container.networkMonitor.isCurrentlyOnline()
            if (!online) {
                val cached = container.localWardRepository.getCachedProfile(user.uid)
                if (cached != null) {
                    // RBAC-09: cached access is time-boxed so a remote suspension cannot be evaded by staying offline
                    if (OfflineProfilePolicy.canUseCachedProfileOffline(cached.lastVerifiedAt)) {
                        applyCachedProfileOffline(cached)
                    } else {
                        _authGateState.value = AuthGateState.SessionError(OfflineProfilePolicy.STALE_CACHE_MESSAGE_BN)
                    }
                    return@launch
                }
            }

            val bootstrapResult = container.userManagementRepository.bootstrapOrFetchOwnProfile()
            bootstrapResult.onFailure { err ->
                val cached = container.localWardRepository.getCachedProfile(user.uid)
                if (cached != null && OfflineProfilePolicy.canUseCachedProfileOffline(cached.lastVerifiedAt)) {
                    applyCachedProfileOffline(cached)
                    emitToast("অফলাইন/সীমিত সংযোগ: ক্যাশড প্রোফাইল ব্যবহৃত হচ্ছে।")
                } else {
                    _authGateState.value = AuthGateState.SessionError(
                        if (cached != null) OfflineProfilePolicy.STALE_CACHE_MESSAGE_BN
                        else err.localizedMessage ?: "প্রোফাইল যাচাই করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করুন।"
                    )
                }
                return@launch
            }

            val initialProfile = bootstrapResult.getOrNull()
            if (initialProfile == null) {
                _authGateState.value = AuthGateState.NeedsInvitation(user.uid, email, displayName)
            } else {
                cacheAndApplyProfile(initialProfile)
            }

            container.userManagementRepository.observeOwnProfile(user.uid)
                .catch { e ->
                    if (e !is CancellationException) {
                        emitToast("প্রোফাইল আপডেট স্থগিত: ${e.localizedMessage ?: "সংযোগ সমস্যা"}")
                    }
                }
                .collect { liveProfile ->
                    if (liveProfile == null) {
                        detachAdminListeners()
                        _authGateState.value = AuthGateState.NeedsInvitation(user.uid, email, displayName)
                    } else {
                        cacheAndApplyProfile(liveProfile)
                    }
                }
        }
    }

    private suspend fun cacheAndApplyProfile(profile: UserProfileDto) {
        usingCachedProfile = false
        container.localWardRepository.cacheUserProfile(
            LocalProfileEntity(
                uid = profile.uid,
                displayName = profile.displayName,
                email = profile.email,
                role = profile.role,
                status = profile.status,
                permissionVersion = profile.permissionVersion,
                lastVerifiedAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )
        applyProfileState(profile, isFreshOnline = true)
    }

    private fun applyProfileState(profile: UserProfileDto, isFreshOnline: Boolean) {
        val status = profile.parsedStatus
        _authGateState.value = when (status) {
            AccountStatus.ACTIVE -> AuthGateState.Active(profile)
            AccountStatus.PENDING -> AuthGateState.PendingApproval(profile)
            AccountStatus.REJECTED, AccountStatus.REVOKED -> AuthGateState.Rejected(profile)
            AccountStatus.SUSPENDED -> AuthGateState.Suspended(profile)
        }

        val canAdminRead = isFreshOnline &&
            status == AccountStatus.ACTIVE &&
            (profile.parsedRole == UserRole.ADMIN || profile.parsedRole == UserRole.SUPER_ADMIN)

        if (canAdminRead) {
            ensureAdminListeners(profile.uid)
        } else {
            detachAdminListeners()
        }
    }

    private fun ensureAdminListeners(actorUid: String) {
        if (adminListenersJob?.isActive == true) return
        adminListenersJob = viewModelScope.launch {
            launch {
                container.userManagementRepository.observeAllUsers(actorUid)
                    .catch { if (it !is CancellationException) emitToast("ব্যবহারকারী তালিকা লোড হয়নি।") }
                    .collect { _allUsers.value = it }
            }
            launch {
                container.userManagementRepository.observeInvitations(actorUid)
                    .catch { if (it !is CancellationException) emitToast("আমন্ত্রণ তালিকা লোড হয়নি।") }
                    .collect { _invitations.value = it }
            }
            launch {
                container.userManagementRepository.observeRegistrationRequests(actorUid)
                    .catch { if (it !is CancellationException) emitToast("আবেদন তালিকা লোড হয়নি।") }
                    .collect { _registrationRequests.value = it }
            }
            launch {
                container.userManagementRepository.observeAuditLogs(actorUid)
                    .catch { if (it !is CancellationException) emitToast("অডিট লগ লোড হয়নি।") }
                    .collect { _auditLogs.value = it }
            }
        }
    }

    fun submitInvitationCode(rawCode: String, displayName: String) {
        viewModelScope.launch {
            _invitationSubmitting.value = true
            _invitationError.value = null
            container.userManagementRepository.redeemInvitationAndSubmitRequest(rawCode, displayName)
                .onSuccess {
                    emitToast("নিবন্ধন আবেদন সফলভাবে জমা হয়েছে।")
                    refreshProfile()
                }
                .onFailure { err ->
                    _invitationError.value = err.localizedMessage ?: "আমন্ত্রণ কোড যাচাই করা যায়নি।"
                }
            _invitationSubmitting.value = false
        }
    }

    // Preferences & Area Selection
    fun completeOnboarding() {
        viewModelScope.launch { container.themePreferences.setOnboardingCompleted(true) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.themePreferences.setThemeMode(mode) }
    }

    fun setMaskedDisplay(enabled: Boolean) {
        viewModelScope.launch { container.themePreferences.setMaskedDisplayEnabled(enabled) }
    }

    fun selectAreaCode(areaCode: String?) {
        viewModelScope.launch {
            container.themePreferences.setSelectedAreaCode(areaCode)
            val areaId = areas.value.firstOrNull { it.areaCode == areaCode }?.id
            _selectedAreaFilterId.value = areaId
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        _pageLimit.value = 50
    }

    fun setSearchField(field: String) {
        _searchField.value = field
        _pageLimit.value = 50
    }

    fun setAreaFilterId(areaId: Long?) {
        _selectedAreaFilterId.value = areaId
        _pageLimit.value = 50
    }

    fun setGenderFilter(gender: String) {
        _genderFilter.value = gender
        _pageLimit.value = 50
    }

    fun setSortOrder(order: String) {
        _sortOrder.value = order
    }

    fun loadMoreRecords() {
        _pageLimit.value += 50
    }

    fun resetSearchFilters() {
        _searchQuery.value = ""
        _searchField.value = "ALL"
        _selectedAreaFilterId.value = null
        _genderFilter.value = "ALL"
        _sortOrder.value = "SERIAL_ASC"
        _pageLimit.value = 50
    }

    fun saveCurrentSearchToHistory() {
        val q = _searchQuery.value.trim()
        if (q.isBlank()) return
        val areaName = areas.value.firstOrNull { it.id == _selectedAreaFilterId.value }?.nameBn.orEmpty()
        viewModelScope.launch {
            container.localWardRepository.saveSearchHistory(
                queryText = q,
                searchField = _searchField.value,
                areaNameFilter = areaName,
                genderFilter = _genderFilter.value,
                resultCount = totalMatchingCount.value
            )
            emitToast("অনুসন্ধান ইতিহাসে সংরক্ষিত হয়েছে।")
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            container.localWardRepository.clearSearchHistory()
            emitToast("অনুসন্ধান ইতিহাস মুছে ফেলা হয়েছে।")
        }
    }

    // Admin Actions
    fun createInvitation(email: String, role: UserRole) {
        val actor = requirePermission(
            com.example.domain.model.Permission.MANAGE_INVITATIONS,
            requireOnline = true,
            operation = "আমন্ত্রণ কোড তৈরি"
        ) ?: return
        if (!RbacEvaluator.canAssignRole(actor.parsedRole, null, role)) {
            emitToast("এই রোলের জন্য আমন্ত্রণ কোড তৈরির অনুমতি নেই।")
            return
        }
        viewModelScope.launch {
            container.userManagementRepository.createInvitation(email, role)
                .onSuccess { code ->
                    _lastGeneratedInviteCode.value = code
                    _adminStatusMessage.value = "$email এর জন্য কোড তৈরি হয়েছে।"
                    emitToast("নতুন আমন্ত্রণ কোড তৈরি সফল।")
                }
                .onFailure { err ->
                    _adminStatusMessage.value = err.localizedMessage ?: "কোড তৈরি ব্যর্থ।"
                }
        }
    }

    fun revokeInvitation(codeHash: String) {
        requirePermission(
            com.example.domain.model.Permission.MANAGE_INVITATIONS,
            requireOnline = true,
            operation = "আমন্ত্রণ কোড বাতিল"
        ) ?: return
        viewModelScope.launch {
            container.userManagementRepository.revokeInvitation(codeHash)
                .onSuccess { emitToast("আমন্ত্রণ কোড বাতিল করা হয়েছে।") }
                .onFailure { err -> emitToast(err.localizedMessage ?: "বাতিল করা যায়নি।") }
        }
    }

    fun reviewRequest(targetUid: String, role: UserRole, approve: Boolean) {
        val actor = activeProfile()
        if (!RbacEvaluator.canReviewRequest(actor, targetUid, role, isOnline.value)) {
            emitToast(if (!isOnline.value) "আবেদন পর্যালোচনার জন্য অনলাইন থাকা আবশ্যক।" else "এই আবেদন পর্যালোচনার অনুমতি নেই।")
            return
        }
        viewModelScope.launch {
            container.userManagementRepository.reviewRegistrationRequest(targetUid, role, approve)
                .onSuccess {
                    emitToast(if (approve) "ব্যবহারকারী অনুমোদিত হয়েছে।" else "আবেদন প্রত্যাখ্যান করা হয়েছে।")
                }
                .onFailure { err -> emitToast(err.localizedMessage ?: "পর্যালোচনা ব্যর্থ।") }
        }
    }

    /**
     * LC-07: lets a SUPER_ADMIN clear a REJECTED registration request so the same Google
     * account can be re-invited. Guarded on both the generic permission layer and the
     * dedicated evaluator rule (online, SUPER_ADMIN-only, REJECTED-only, never own request).
     */
    fun deleteRegistrationRequest(request: RegistrationRequestDto) {
        val actor = requirePermission(
            com.example.domain.model.Permission.MANAGE_USERS,
            requireOnline = true,
            operation = "প্রত্যাখ্যাত আবেদন মুছে ফেলা"
        ) ?: return
        if (!RbacEvaluator.canDeleteRegistrationRequest(actor, request, isOnline.value)) {
            emitToast("শুধুমাত্র সুপার অ্যাডমিন প্রত্যাখ্যাত আবেদন মুছে ফেলতে পারেন।")
            return
        }
        viewModelScope.launch {
            container.userManagementRepository.deleteRegistrationRequest(request.uid, request.status)
                .onSuccess { emitToast("প্রত্যাখ্যাত আবেদন মুছে ফেলা হয়েছে; নতুন আমন্ত্রণ কোড তৈরি করা যাবে।") }
                .onFailure { err -> emitToast(err.localizedMessage ?: "মুছে ফেলা যায়নি।") }
        }
    }

    fun updateUserRoleOrStatus(
        target: UserProfileDto,
        newRole: UserRole,
        newStatus: AccountStatus,
        actionLabel: String
    ) {
        val actor = activeProfile()
        if (!RbacEvaluator.canModifyUser(actor, target, newRole, newStatus, isOnline.value)) {
            emitToast(
                if (!isOnline.value) "রোল বা অ্যাকাউন্ট অবস্থা পরিবর্তনের জন্য অনলাইন থাকা আবশ্যক।"
                else "এই ব্যবহারকারীকে পরিবর্তনের অনুমতি নেই।"
            )
            return
        }
        viewModelScope.launch {
            container.userManagementRepository.updateUserRoleOrStatus(
                targetUid = target.uid,
                newRole = newRole,
                newStatus = newStatus,
                currentPermissionVersion = target.permissionVersion,
                actionLabel = actionLabel
            ).onSuccess {
                emitToast("ব্যবহারকারীর অবস্থা/রোল হালনাগাদ হয়েছে।")
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "আপডেট ব্যর্থ হয়েছে।")
            }
        }
    }

    // Local Record CRUD
    fun setEditingRecord(record: AuthorizedRecordEntity?) {
        _editingRecord.value = record
    }

    fun saveRecord(record: AuthorizedRecordEntity) {
        val requiredPerm = if (record.id != 0L) {
            com.example.domain.model.Permission.EDIT_RECORD
        } else {
            com.example.domain.model.Permission.CREATE_RECORD
        }
        val actor = requirePermission(requiredPerm, requireOnline = false, operation = "রেকর্ড সংরক্ষণ") ?: return
        viewModelScope.launch {
            container.localWardRepository.upsertRecord(record, actor.uid)
                .onSuccess {
                    _editingRecord.value = null
                    emitToast("রেকর্ড স্থানীয় ডেটাবেসে সংরক্ষিত হয়েছে।")
                }
                .onFailure { err -> emitToast(err.localizedMessage ?: "সংরক্ষণ ব্যর্থ হয়েছে।") }
        }
    }

    fun deleteRecord(record: AuthorizedRecordEntity) {
        val actor = requirePermission(
            com.example.domain.model.Permission.DELETE_RECORD,
            requireOnline = false,
            operation = "রেকর্ড মুছে ফেলা"
        ) ?: return
        viewModelScope.launch {
            container.localWardRepository.deleteRecord(record.id, record.serialCode, actor.uid)
                .onSuccess { emitToast("রেকর্ড মুছে ফেলা হয়েছে।") }
                .onFailure { err -> emitToast(err.localizedMessage ?: "মুছে ফেলা যায়নি।") }
        }
    }

    fun addArea(code: String, nameBn: String, descBn: String) {
        val actor = requirePermission(
            com.example.domain.model.Permission.MANAGE_AREAS,
            requireOnline = false,
            operation = "এলাকা যোগ"
        ) ?: return
        viewModelScope.launch {
            container.localWardRepository.addArea(code, nameBn, descBn, actor.uid)
                .onSuccess { emitToast("নতুন এলাকা যুক্ত হয়েছে: $nameBn") }
                .onFailure { err -> emitToast(err.localizedMessage ?: "এলাকা যোগ ব্যর্থ।") }
        }
    }

    private var pdfImportJob: Job? = null
    private var activePdfJobEntity: ImportJobEntity? = null

    fun cancelPdfProcessing() {
        val jobToCancel = pdfImportJob ?: return
        jobToCancel.cancel()
        pdfImportJob = null
        val pendingEntity = activePdfJobEntity
        activePdfJobEntity = null
        _pdfUiState.value = _pdfUiState.value.copy(
            isProcessing = false,
            lastStatusMessage = "PDF প্রসেসিং ব্যবহারকারীর অনুরোধে বাতিল করা হয়েছে।"
        )
        if (pendingEntity != null) {
            viewModelScope.launch {
                container.localWardRepository.updateImportJob(
                    pendingEntity.copy(
                        status = "CANCELLED",
                        errorMessage = "ব্যবহারকারী কর্তৃক বাতিলকৃত"
                    )
                )
            }
        }
        emitToast("PDF প্রসেসিং বাতিল করা হয়েছে।")
    }

    // PDF Engine
    fun importPdfUri(context: Context, uri: Uri) {
        requirePermission(
            com.example.domain.model.Permission.IMPORT_PDF,
            requireOnline = false,
            operation = "PDF ইমপোর্ট"
        ) ?: return
        val fileName = resolveDisplayName(context, uri) ?: "document.pdf"
        val fileSize = resolveFileSize(context, uri)
        if (fileSize > MAX_LOCAL_PDF_BYTES) {
            _pdfUiState.value = _pdfUiState.value.copy(
                lastFileName = fileName,
                lastFileSizeBytes = fileSize,
                lastStatusMessage = "ফাইলটি ২৫ MB সীমা অতিক্রম করেছে (${fileSize / (1024 * 1024)} MB)।"
            )
            emitToast("সর্বোচ্চ ২৫ MB আকারের স্থানীয় PDF নির্বাচন করুন।")
            return
        }

        pdfImportJob?.cancel()
        pdfImportJob = viewModelScope.launch {
            _pdfUiState.value = _pdfUiState.value.copy(
                isProcessing = true,
                progressCurrent = 0,
                progressTotal = 0,
                lastFileName = fileName,
                lastFileSizeBytes = fileSize,
                lastUriString = uri.toString(),
                lastStatusMessage = null,
                lastInspection = emptyList(),
                previewBitmap = null
            )

            val initialJob = ImportJobEntity(
                sourceFileName = fileName,
                sourceUriString = uri.toString(),
                totalPages = 0,
                processedPages = 0,
                detectedLayout = "ANALYZING",
                detectedColumns = 0,
                extractedRecordsCount = 0,
                issuesCount = 0,
                status = "PROCESSING",
                progressPercent = 0,
                avgConfidence = 0f
            )
            val jobId = container.localWardRepository.insertImportJob(initialJob)
            activePdfJobEntity = initialJob.copy(id = jobId)

            val preview = container.pdfProcessor.renderPageBitmap(uri, 0, 900).getOrNull()
            container.pdfProcessor.inspectPdfUri(uri, fileName) { current, total ->
                _pdfUiState.value = _pdfUiState.value.copy(progressCurrent = current, progressTotal = total)
            }.onSuccess { pages ->
                activePdfJobEntity = null
                val avgConf = if (pages.isEmpty()) 0f else pages.map { it.confidence }.average().toFloat()
                val totalDrafts = pages.sumOf { it.extractedRecords.size }
                val totalCols = pages.maxOfOrNull { it.detectedColumnCount } ?: 0
                val primaryLayout = pages.firstOrNull()?.detectedLayout?.name ?: "EMPTY"

                container.localWardRepository.saveImportDetails(
                    pages = pages.map { p ->
                        ImportPageResultEntity(
                            jobId = jobId,
                            pageNumber = p.pageNumber,
                            widthPx = p.widthPx,
                            heightPx = p.heightPx,
                            rotationDegrees = p.rotationDegrees,
                            detectedLayout = p.detectedLayout.name,
                            detectedColumns = p.detectedColumnCount,
                            sourceMode = p.sourceMode.name,
                            confidence = p.confidence,
                            extractedCount = p.extractedRecords.size,
                            columnsMergedDetected = p.columnsMergedDetected,
                            previewJson = "[]"
                        )
                    },
                    issues = emptyList()
                )
                container.localWardRepository.updateImportJob(
                    ImportJobEntity(
                        id = jobId,
                        sourceFileName = fileName,
                        sourceUriString = uri.toString(),
                        totalPages = pages.size,
                        processedPages = pages.size,
                        detectedLayout = primaryLayout,
                        detectedColumns = totalCols,
                        extractedRecordsCount = totalDrafts,
                        issuesCount = pages.sumOf { it.issues.size },
                        status = "REVIEW_REQUIRED",
                        progressPercent = 100,
                        avgConfidence = avgConf
                    )
                )
                _pdfUiState.value = _pdfUiState.value.copy(
                    isProcessing = false,
                    lastJobId = jobId,
                    lastInspection = pages,
                    previewBitmap = preview,
                    lastStatusMessage = "বিশ্লেষণ সম্পন্ন: ${pages.size} পৃষ্ঠা, ${totalDrafts}টি খসড়া রেকর্ড (রিভিউ প্রয়োজন)।"
                )
                emitToast("PDF বিশ্লেষণ সম্পন্ন (${pages.size} পৃষ্ঠা)।")
            }.onFailure { err ->
                activePdfJobEntity = null
                if (err is CancellationException) {
                    container.localWardRepository.updateImportJob(
                        initialJob.copy(id = jobId, status = "CANCELLED", errorMessage = "ব্যবহারকারী কর্তৃক বাতিলকৃত")
                    )
                    _pdfUiState.value = _pdfUiState.value.copy(
                        isProcessing = false,
                        lastStatusMessage = "PDF প্রসেসিং বাতিল করা হয়েছে।"
                    )
                    throw err
                }
                container.localWardRepository.updateImportJob(
                    ImportJobEntity(
                        id = jobId,
                        sourceFileName = fileName,
                        sourceUriString = uri.toString(),
                        totalPages = 0,
                        processedPages = 0,
                        detectedLayout = "FAILED",
                        detectedColumns = 0,
                        extractedRecordsCount = 0,
                        issuesCount = 1,
                        status = "FAILED",
                        progressPercent = 0,
                        avgConfidence = 0f,
                        errorMessage = err.localizedMessage
                    )
                )
                _pdfUiState.value = _pdfUiState.value.copy(
                    isProcessing = false,
                    lastStatusMessage = "PDF প্রসেসিং ব্যর্থ: ${err.localizedMessage ?: "অবৈধ ফাইল"}"
                )
                emitToast("PDF প্রসেসিং ব্যর্থ: ${err.localizedMessage ?: "অবৈধ ফাইল"}")
            }
        }
    }

    fun runPdfFixtureSuite() {
        viewModelScope.launch {
            _pdfUiState.value = _pdfUiState.value.copy(isProcessing = true)
            val results = container.pdfProcessor.runFixtureRegressionSuite()
            _pdfUiState.value = _pdfUiState.value.copy(isProcessing = false, fixtureResults = results)
            val passed = results.count { it.passed }
            emitToast("রিগ্রেশন টেস্ট সম্পন্ন: $passed/${results.size} সফল।")
        }
    }

    fun commitPdfDrafts() {
        val actor = requirePermission(
            com.example.domain.model.Permission.REVIEW_IMPORTS,
            requireOnline = false,
            operation = "PDF খসড়া অনুমোদন"
        ) ?: return
        val state = _pdfUiState.value
        val actorUid = actor.uid
        val drafts = state.lastInspection.flatMap { it.extractedRecords }
        if (drafts.isEmpty()) {
            emitToast("সংরক্ষণের মতো কোনো খসড়া রেকর্ড নেই।")
            return
        }
        viewModelScope.launch {
            val entities = drafts.mapIndexed { idx, d ->
                AuthorizedRecordEntity(
                    serialCode = "${d.serialCode}-${System.currentTimeMillis() % 10000}-$idx",
                    fullNameBn = d.fullNameBn,
                    guardianNameBn = d.guardianNameBn,
                    areaId = 1L,
                    areaNameBn = d.areaNameBn,
                    householdNo = d.householdNo,
                    referenceMasked = d.referenceMasked,
                    administrativeNote = d.warning ?: "PDF ইমপোর্ট থেকে যাচাইকৃত",
                    sourceDocumentName = state.lastFileName.ifBlank { "ইমপোর্টকৃত PDF" },
                    sourcePage = d.pageNumber,
                    confidence = d.confidence,
                    isSynthetic = false,
                    dataSource = "PDF_IMPORT",
                    importDate = System.currentTimeMillis(),
                    createdByUid = actorUid
                )
            }
            val job = ImportJobEntity(
                id = state.lastJobId ?: 0L,
                sourceFileName = state.lastFileName.ifBlank { "import.pdf" },
                sourceUriString = state.lastUriString,
                totalPages = state.lastInspection.size,
                processedPages = state.lastInspection.size,
                detectedLayout = state.lastInspection.firstOrNull()?.detectedLayout?.name ?: "TWO_COLUMN",
                detectedColumns = state.lastInspection.maxOfOrNull { it.detectedColumnCount } ?: 2,
                extractedRecordsCount = entities.size,
                issuesCount = 0,
                status = "COMPLETED",
                progressPercent = 100,
                avgConfidence = drafts.map { it.confidence }.average().toFloat()
            )
            container.localWardRepository.commitDraftRecords(entities, job, actorUid)
                .onSuccess { count ->
                    _pdfUiState.value = _pdfUiState.value.copy(lastInspection = emptyList())
                    emitToast("${count}টি রেকর্ড স্থানীয় ডেটাবেসে সংরক্ষিত হয়েছে।")
                }
                .onFailure { err -> emitToast(err.localizedMessage ?: "সংরক্ষণ ব্যর্থ।") }
        }
    }

    // Document Generator + Design Studio + Candidate Profiles
    fun generateDocument(
        title: String,
        subtitle: String,
        footer: String,
        perPage: Int,
        pageSizeCode: String = "A4",
        orientationCode: String = "PORTRAIT",
        customWidthMm: Int = 210,
        customHeightMm: Int = 297
    ) {
        val actor = requirePermission(
            com.example.domain.model.Permission.GENERATE_DOCUMENTS,
            requireOnline = false,
            operation = "ডকুমেন্ট তৈরি"
        ) ?: return
        val actorUid = actor.uid
        viewModelScope.launch {
            _docGenerating.value = true
            _docStatusMessage.value = null
            val records = container.localWardRepository.getRecordsOnce()
            container.documentGenerator.generateA4Pdf(
                titleBn = title.trim(),
                headerSubtitleBn = subtitle.trim(),
                footerNoteBn = footer.trim(),
                records = records,
                recordsPerPage = perPage,
                actorUid = actorUid,
                pageSizeCode = pageSizeCode,
                orientationCode = orientationCode,
                customWidthMm = customWidthMm,
                customHeightMm = customHeightMm
            ).onSuccess { meta ->
                container.localWardRepository.saveGeneratedDocument(meta, actorUid)
                _docStatusMessage.value = "সফলভাবে তৈরি হয়েছে: ${meta.fileName}"
                emitToast("নিরপেক্ষ $pageSizeCode PDF প্রস্তুত।")
            }.onFailure { err ->
                emitToast("PDF তৈরিতে ত্রুটি: ${err.localizedMessage ?: "ব্যর্থ"}")
            }
            _docGenerating.value = false
        }
    }

    fun generateNeutralSlip(record: AuthorizedRecordEntity) {
        val actor = requirePermission(
            com.example.domain.model.Permission.GENERATE_DOCUMENTS,
            requireOnline = false,
            operation = "নিরপেক্ষ তথ্য স্লিপ তৈরি"
        ) ?: return
        viewModelScope.launch {
            container.documentGenerator.generateNeutralSlipPdf(record, actor.uid)
                .onSuccess { meta ->
                    container.localWardRepository.saveGeneratedDocument(meta, actor.uid)
                    emitToast("নিরপেক্ষ তথ্য স্লিপ তৈরি হয়েছে: ${meta.fileName}")
                }
                .onFailure { err ->
                    emitToast("স্লিপ তৈরিতে ত্রুটি: ${err.localizedMessage ?: "ব্যর্থ"}")
                }
        }
    }

    fun saveDocumentTemplate(template: DocumentTemplateEntity) {
        val actor = requirePermission(
            com.example.domain.model.Permission.GENERATE_DOCUMENTS,
            requireOnline = false,
            operation = "টেমপ্লেট সংরক্ষণ"
        ) ?: return
        viewModelScope.launch {
            container.localWardRepository.saveDocumentTemplate(template, actor.uid)
                .onSuccess { emitToast("টেমপ্লেট স্থানীয়ভাবে সংরক্ষিত হয়েছে।") }
                .onFailure { err -> emitToast(err.localizedMessage ?: "টেমপ্লেট সংরক্ষণ ব্যর্থ।") }
        }
    }

    fun duplicateDocumentTemplate(template: DocumentTemplateEntity) {
        val actor = requirePermission(
            com.example.domain.model.Permission.GENERATE_DOCUMENTS,
            requireOnline = false,
            operation = "টেমপ্লেট অনুলিপি"
        ) ?: return
        viewModelScope.launch {
            container.localWardRepository.duplicateDocumentTemplate(template, actor.uid)
                .onSuccess { emitToast("টেমপ্লেটের কপি তৈরি হয়েছে।") }
                .onFailure { err -> emitToast(err.localizedMessage ?: "কপি তৈরি ব্যর্থ।") }
        }
    }

    fun deleteDocumentTemplate(template: DocumentTemplateEntity) {
        val actor = requirePermission(
            com.example.domain.model.Permission.GENERATE_DOCUMENTS,
            requireOnline = false,
            operation = "টেমপ্লেট মুছে ফেলা"
        ) ?: return
        viewModelScope.launch {
            container.localWardRepository.deleteDocumentTemplate(template, actor.uid)
                .onSuccess { emitToast("টেমপ্লেট মুছে ফেলা হয়েছে।") }
                .onFailure { err -> emitToast(err.localizedMessage ?: "মুছে ফেলা যায়নি।") }
        }
    }

    fun exportTemplatePdf(template: DocumentTemplateEntity) {
        val actor = requirePermission(
            com.example.domain.model.Permission.GENERATE_DOCUMENTS,
            requireOnline = false,
            operation = "টেমপ্লেট PDF রপ্তানি"
        ) ?: return
        viewModelScope.launch {
            container.documentGenerator.generateTemplatePdf(template, actor.uid)
                .onSuccess { meta ->
                    container.localWardRepository.saveGeneratedDocument(meta, actor.uid)
                    emitToast("টেমপ্লেট PDF প্রস্তুত: ${meta.fileName}")
                }
                .onFailure { err -> emitToast("টেমপ্লেট PDF ব্যর্থ: ${err.localizedMessage ?: "ত্রুটি"}") }
        }
    }

    fun saveCandidateProfile(profile: CandidateProfileEntity) {
        val actor = requirePermission(
            com.example.domain.model.Permission.GENERATE_DOCUMENTS,
            requireOnline = false,
            operation = "প্রার্থী প্রোফাইল সংরক্ষণ"
        ) ?: return
        viewModelScope.launch {
            container.localWardRepository.saveCandidateProfile(profile, actor.uid)
                .onSuccess { emitToast("প্রার্থী তথ্য প্রোফাইল স্থানীয়ভাবে সংরক্ষিত।") }
                .onFailure { err -> emitToast(err.localizedMessage ?: "সংরক্ষণ ব্যর্থ।") }
        }
    }

    fun deleteCandidateProfile(profile: CandidateProfileEntity) {
        val actor = requirePermission(
            com.example.domain.model.Permission.GENERATE_DOCUMENTS,
            requireOnline = false,
            operation = "প্রার্থী প্রোফাইল মুছে ফেলা"
        ) ?: return
        viewModelScope.launch {
            container.localWardRepository.deleteCandidateProfile(profile, actor.uid)
                .onSuccess { emitToast("প্রার্থী প্রোফাইল মুছে ফেলা হয়েছে।") }
                .onFailure { err -> emitToast(err.localizedMessage ?: "মুছে ফেলা যায়নি।") }
        }
    }

    fun printDocument(activityContext: Context, doc: DocumentMetadataEntity) {
        val file = File(doc.localPath)
        if (!file.exists()) {
            emitToast("ফাইলটি পাওয়া যায়নি।")
            return
        }
        runCatching {
            container.documentGenerator.printPdfFile(activityContext, file, doc.titleBn)
        }.onFailure { emitToast("প্রিন্ট সেবা চালু করা যায়নি।") }
    }

    fun shareDocument(activityContext: Context, doc: DocumentMetadataEntity) {
        val file = File(doc.localPath)
        if (!file.exists()) {
            emitToast("ফাইলটি পাওয়া যায়নি।")
            return
        }
        runCatching {
            container.documentGenerator.shareFile(activityContext, file, "application/pdf", doc.titleBn)
        }.onFailure { emitToast("শেয়ার চালু করা যায়নি।") }
    }

    // Encrypted Local Backup & 9-step Restore
    fun createBackup() {
        val actor = requirePermission(
            com.example.domain.model.Permission.MANAGE_BACKUP,
            requireOnline = false,
            operation = "ব্যাকআপ তৈরি"
        ) ?: return
        val actorUid = actor.uid
        viewModelScope.launch {
            _backupUiState.value = _backupUiState.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
            container.backupManager.createEncryptedBackup(isSafetyBackup = false)
                .onSuccess { meta ->
                    container.localWardRepository.logActivity(actorUid, "BACKUP_CREATED", "এনক্রিপ্টেড ব্যাকআপ তৈরি: ${meta.fileName}")
                    _backupUiState.value = _backupUiState.value.copy(
                        isBusy = false,
                        statusMessage = "ব্যাকআপ সফল: ${meta.fileName}"
                    )
                }
                .onFailure { err ->
                    _backupUiState.value = _backupUiState.value.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "ব্যাকআপ ব্যর্থ।"
                    )
                }
        }
    }

    fun shareBackup(activityContext: Context, backup: BackupMetadataEntity) {
        val file = File(backup.localPath)
        if (!file.exists()) {
            emitToast("ব্যাকআপ ফাইলটি পাওয়া যায়নি।")
            return
        }
        runCatching {
            container.documentGenerator.shareFile(activityContext, file, "application/octet-stream", backup.fileName)
        }.onFailure { emitToast("ব্যাকআপ শেয়ার ব্যর্থ।") }
    }

    fun inspectBackupUri(context: Context, uri: Uri) {
        val name = resolveDisplayName(context, uri) ?: "backup.w6bak"
        viewModelScope.launch {
            _backupUiState.value = _backupUiState.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            container.backupManager.inspectBackupUri(uri, name)
                .onSuccess { preview ->
                    _backupUiState.value = _backupUiState.value.copy(isBusy = false, preview = preview)
                }
                .onFailure { err ->
                    _backupUiState.value = _backupUiState.value.copy(
                        isBusy = false,
                        preview = null,
                        errorMessage = err.localizedMessage ?: "ব্যাকআপ যাচাই ব্যর্থ।"
                    )
                }
        }
    }

    fun inspectLocalBackup(backup: BackupMetadataEntity) {
        viewModelScope.launch {
            _backupUiState.value = _backupUiState.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            container.backupManager.inspectBackupFile(File(backup.localPath))
                .onSuccess { preview ->
                    _backupUiState.value = _backupUiState.value.copy(isBusy = false, preview = preview)
                }
                .onFailure { err ->
                    _backupUiState.value = _backupUiState.value.copy(
                        isBusy = false,
                        preview = null,
                        errorMessage = err.localizedMessage ?: "স্থানীয় ব্যাকআপ যাচাই ব্যর্থ।"
                    )
                }
        }
    }

    fun confirmRestore(preview: BackupPreview) {
        val actor = requirePermission(
            com.example.domain.model.Permission.MANAGE_BACKUP,
            requireOnline = false,
            operation = "ব্যাকআপ রিস্টোর"
        ) ?: return
        val actorUid = actor.uid
        viewModelScope.launch {
            _backupUiState.value = _backupUiState.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            container.backupManager.restoreFromPreview(preview, actorUid)
                .onSuccess { count ->
                    container.localWardRepository.logActivity(actorUid, "BACKUP_RESTORED", "সেফটি ব্যাকআপসহ ${count}টি রেকর্ড রিস্টোর সম্পন্ন")
                    _backupUiState.value = _backupUiState.value.copy(
                        isBusy = false,
                        preview = null,
                        statusMessage = "সফলভাবে ${count}টি রেকর্ড রিস্টোর হয়েছে।"
                    )
                }
                .onFailure { err ->
                    _backupUiState.value = _backupUiState.value.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "রিস্টোর ব্যর্থ।"
                    )
                }
        }
    }

    // Gemini AI Studio (Firebase AI Logic + App Check)
    fun runAiAnalysis(prompt: String, mode: AiTaskMode) {
        requirePermission(
            com.example.domain.model.Permission.USE_AI_TOOLS,
            requireOnline = true,
            operation = "AI বিশ্লেষণ"
        ) ?: return
        viewModelScope.launch {
            _aiAnalysisState.value = AsyncOperationState.Loading
            var finalText = ""
            try {
                container.geminiAiService.streamAnalysis(prompt, mode).collect { partial ->
                    finalText = partial
                    _aiAnalysisState.value = AsyncOperationState.Streaming(partial)
                }
                _aiAnalysisState.value = if (finalText.isBlank()) {
                    AsyncOperationState.Error("মডেল থেকে কোনো উত্তর পাওয়া যায়নি।")
                } else {
                    AsyncOperationState.Success(finalText)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiAnalysisState.value = AsyncOperationState.Error(
                    e.localizedMessage ?: "AI বিশ্লেষণ সম্পন্ন করা যায়নি।"
                )
            }
        }
    }

    fun generateAiBanner(prompt: String, size: BannerImageSize) {
        requirePermission(
            com.example.domain.model.Permission.USE_AI_TOOLS,
            requireOnline = true,
            operation = "AI ব্যানার তৈরি"
        ) ?: return
        viewModelScope.launch {
            _aiImageState.value = AsyncOperationState.Loading
            _generatedBannerBitmap.value = null
            container.geminiAiService.generateNoticeBanner(prompt, size)
                .onSuccess { bmp ->
                    _generatedBannerBitmap.value = bmp
                    _aiImageState.value = AsyncOperationState.Success("ব্যানার তৈরি হয়েছে (${size.label})")
                }
                .onFailure { err ->
                    _aiImageState.value = AsyncOperationState.Error(
                        err.localizedMessage ?: "ব্যানার তৈরি ব্যর্থ হয়েছে।"
                    )
                }
        }
    }

    fun currentAppSession(): AppSession = when (val state = _authGateState.value) {
        is AuthGateState.Active -> AppSession.Authenticated(state.profile)
        else -> AppSession.Unauthenticated
    }

    private fun requireActiveProductionSession(operation: String): Boolean {
        val session = currentAppSession()
        if (!SessionGuard.canAccessProductionData(session)) {
            emitToast("অনুমোদিত প্রোডাকশন সেশন ছাড়া '$operation' চালু করা যাবে না।")
            return false
        }
        return true
    }

    private fun requirePermission(
        permission: com.example.domain.model.Permission,
        requireOnline: Boolean,
        operation: String
    ): UserProfileDto? {
        if (!requireActiveProductionSession(operation)) return null
        val actor = activeProfile() ?: return null
        if (!RbacEvaluator.hasPermission(actor, permission, isOnline = isOnline.value, requiresFreshOnlineAuth = requireOnline)) {
            val msg = if (requireOnline && !isOnline.value) {
                "'$operation' এর জন্য অনলাইন পুনরায় অনুমোদন প্রয়োজন।"
            } else {
                "'$operation' করার জন্য আপনার বর্তমান রোলের (${actor.parsedRole.displayNameBn}) অনুমতি নেই।"
            }
            emitToast(msg)
            return null
        }
        return actor
    }

    private fun activeProfile(): UserProfileDto? =
        (_authGateState.value as? AuthGateState.Active)?.profile

    private fun emitToast(message: String) {
        _toastMessages.tryEmit(message)
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

    private fun resolveFileSize(context: Context, uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
            } ?: 0L
    }.getOrDefault(0L)

    companion object {
        const val MAX_LOCAL_PDF_BYTES = 25L * 1024L * 1024L
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppViewModel(container) as T
        }
    }
}
