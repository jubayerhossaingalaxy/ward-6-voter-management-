package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.ui.components.UserAvatar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.navigation.AppRoute
import com.example.domain.model.Permission
import com.example.domain.model.RequestStatus
import com.example.domain.model.UserProfileDto
import com.example.domain.usecase.RbacEvaluator
import com.example.ui.admin.AccountActionListScreen
import com.example.ui.admin.AdminDashboardScreen
import com.example.ui.admin.AuditLogScreen
import com.example.ui.admin.InvitationManagementScreen
import com.example.ui.admin.PendingRequestsScreen
import com.example.ui.admin.PermissionMatrixScreen
import com.example.ui.admin.RoleManagementScreen
import com.example.ui.admin.UserManagementScreen
import com.example.ui.ai.AiAssistantScreen
import com.example.ui.auth.EmailVerificationScreen
import com.example.ui.auth.ForgotPasswordInfoScreen
import com.example.ui.auth.InvitationRedeemScreen
import com.example.ui.auth.LoginScreen
import com.example.ui.auth.PendingApprovalScreen
import com.example.ui.auth.RejectedAccountScreen
import com.example.ui.auth.SessionExpiredScreen
import com.example.ui.auth.SplashScreen
import com.example.ui.auth.SuspendedAccountScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOutSafely
import com.example.ui.backup.BackupScreen
import com.example.ui.backup.RestoreScreen
import com.example.ui.components.BadgeTone
import com.example.ui.components.StatusBadge
import com.example.ui.components.UnauthorizedStateView
import com.example.ui.dashboard.AreaSelectionScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.documents.DocumentGeneratorScreen
import com.example.ui.pdf.ImportHistoryScreen
import com.example.ui.pdf.ImportReviewScreen
import com.example.ui.pdf.PdfImportScreen
import com.example.ui.pdf.PdfPreviewScreen
import com.example.ui.records.RecordDetailsScreen
import com.example.ui.records.RecordManagementScreen
import com.example.ui.records.RecordSearchScreen
import com.example.ui.records.StatisticsDashboardScreen
import com.example.ui.demo.DemoViewModel
import com.example.ui.demo.DemoWorkspace
import com.example.ui.settings.AboutAppScreen
import com.example.ui.settings.PrivacyInfoScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.printer.UniversalPrintHubScreen
import com.example.ui.printer.UniversalPrintHubViewModel
import com.example.ui.studio.CandidateProfileScreen
import com.example.ui.studio.DesignStudioScreen
import com.example.ui.theme.WardVoterTheme
import kotlinx.coroutines.launch

private data class NavDestinationItem(
    val route: AppRoute,
    val label: String,
    val icon: ImageVector,
    val permission: Permission? = null
)

@Composable
fun AppRoot(
    viewModel: AppViewModel,
    demoViewModel: DemoViewModel = remember { DemoViewModel() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val authGateState by viewModel.authGateState.collectAsStateWithLifecycle()
    val prodThemeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val demoThemeMode by demoViewModel.demoThemeMode.collectAsStateWithLifecycle()
    val invitationSubmitting by viewModel.invitationSubmitting.collectAsStateWithLifecycle()
    val invitationError by viewModel.invitationError.collectAsStateWithLifecycle()

    var isDemoMode by rememberSaveable { mutableStateOf(false) }
    var showAuthHelp by remember { mutableStateOf(false) }
    var showAuthPrivacy by remember { mutableStateOf(false) }
    var autoSignInAttempted by remember { mutableStateOf(false) }

    // Never attempt Firebase auto sign-in while exploring Guest Demo Mode.
    LaunchedEffect(authGateState, isDemoMode) {
        if (!isDemoMode && !autoSignInAttempted && authGateState is AuthGateState.SignedOut) {
            autoSignInAttempted = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { viewModel.onAuthSucceeded() },
                onUnauthenticated = { /* Stay on login */ }
            )
        }
    }

    val performSignOut: () -> Unit = {
        signOutSafely(credentialManager, scope) {
            viewModel.onSignedOut()
        }
    }

    val enterDemoMode: () -> Unit = {
        isDemoMode = true
    }

    // Exiting Demo Mode clears temporary in-memory demo state only.
    // It NEVER touches FirebaseAuth or production sessions.
    val exitDemoToLogin: () -> Unit = {
        demoViewModel.resetDemoSession()
        isDemoMode = false
    }

    if (isDemoMode) {
        WardVoterTheme(themeMode = demoThemeMode) {
            DemoWorkspace(
                demoViewModel = demoViewModel,
                onExitDemoToLogin = exitDemoToLogin
            )
        }
        return
    }

    WardVoterTheme(themeMode = prodThemeMode) {
        if (showAuthHelp) {
            ForgotPasswordInfoScreen(onBack = { showAuthHelp = false })
            return@WardVoterTheme
        }
        if (showAuthPrivacy) {
            PrivacyInfoScreen(onBack = { showAuthPrivacy = false })
            return@WardVoterTheme
        }

        when (val state = authGateState) {
            AuthGateState.Initializing -> {
                SplashScreen()
            }

            AuthGateState.SignedOut -> {
                LoginScreen(
                    onAuthSuccess = { viewModel.onAuthSucceeded() },
                    onShowHelp = { showAuthHelp = true },
                    onShowPrivacy = { showAuthPrivacy = true },
                    onExploreDemo = enterDemoMode
                )
            }

            is AuthGateState.UnverifiedEmail -> {
                EmailVerificationScreen(
                    email = state.email,
                    onRefresh = { viewModel.refreshProfile() },
                    onSignOut = performSignOut
                )
            }

            is AuthGateState.NeedsInvitation -> {
                InvitationRedeemScreen(
                    email = state.email,
                    defaultDisplayName = state.displayName,
                    isSubmitting = invitationSubmitting,
                    errorMessage = invitationError,
                    onSubmit = { code, name -> viewModel.submitInvitationCode(code, name) },
                    onSignOut = performSignOut
                )
            }

            is AuthGateState.PendingApproval -> {
                PendingApprovalScreen(
                    onRefresh = { viewModel.refreshProfile() },
                    onSignOut = performSignOut
                )
            }

            is AuthGateState.Rejected -> {
                RejectedAccountScreen(onSignOut = performSignOut)
            }

            is AuthGateState.Suspended -> {
                SuspendedAccountScreen(
                    onRefresh = { viewModel.refreshProfile() },
                    onSignOut = performSignOut
                )
            }

            is AuthGateState.SessionError -> {
                SessionExpiredScreen(messageBn = state.message, onReLogin = performSignOut)
            }

            is AuthGateState.Active -> {
                // Isolate authenticated session tree per UID to prevent stale state leakage across accounts.
                key(state.profile.uid) {
                    AuthenticatedWorkspace(
                        profile = state.profile,
                        viewModel = viewModel,
                        onSignOut = performSignOut
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedWorkspace(
    profile: UserProfileDto,
    viewModel: AppViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val maskedDisplay by viewModel.maskedDisplay.collectAsStateWithLifecycle()
    val selectedAreaCode by viewModel.selectedAreaCode.collectAsStateWithLifecycle()

    val areas by viewModel.areas.collectAsStateWithLifecycle()
    val allRecords by viewModel.allRecords.collectAsStateWithLifecycle()
    val filteredRecords by viewModel.filteredRecords.collectAsStateWithLifecycle()
    val totalMatchingCount by viewModel.totalMatchingCount.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchField by viewModel.searchField.collectAsStateWithLifecycle()
    val selectedAreaFilterId by viewModel.selectedAreaFilterId.collectAsStateWithLifecycle()
    val genderFilter by viewModel.genderFilter.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val documentTemplates by viewModel.documentTemplates.collectAsStateWithLifecycle()
    val candidateProfiles by viewModel.candidateProfiles.collectAsStateWithLifecycle()
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val importJobs by viewModel.importJobs.collectAsStateWithLifecycle()
    val recentActivities by viewModel.recentActivities.collectAsStateWithLifecycle()
    val backups by viewModel.backups.collectAsStateWithLifecycle()

    val users by viewModel.allUsers.collectAsStateWithLifecycle()
    val invitations by viewModel.invitations.collectAsStateWithLifecycle()
    val registrationRequests by viewModel.registrationRequests.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val lastGeneratedCode by viewModel.lastGeneratedInviteCode.collectAsStateWithLifecycle()
    val adminStatusMessage by viewModel.adminStatusMessage.collectAsStateWithLifecycle()

    val pdfState by viewModel.pdfUiState.collectAsStateWithLifecycle()
    val docGenerating by viewModel.docGenerating.collectAsStateWithLifecycle()
    val docStatusMessage by viewModel.docStatusMessage.collectAsStateWithLifecycle()
    val backupState by viewModel.backupUiState.collectAsStateWithLifecycle()

    val aiAnalysisState by viewModel.aiAnalysisState.collectAsStateWithLifecycle()
    val aiImageState by viewModel.aiImageState.collectAsStateWithLifecycle()
    val generatedBanner by viewModel.generatedBannerBitmap.collectAsStateWithLifecycle()
    val editingRecord by viewModel.editingRecord.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteString = navBackStackEntry?.destination?.route ?: AppRoute.HOME_DASHBOARD.route
    val currentAppRoute = AppRoute.entries.firstOrNull { it.route == currentRouteString } ?: AppRoute.HOME_DASHBOARD

    val navigateTo: (AppRoute) -> Unit = { target ->
        navController.navigate(target.route) {
            launchSingleTop = true
        }
        scope.launch { drawerState.close() }
    }

    val goHome: () -> Unit = {
        navController.navigate(AppRoute.HOME_DASHBOARD.route) {
            popUpTo(AppRoute.HOME_DASHBOARD.route) { inclusive = true }
            launchSingleTop = true
        }
    }

    val can = { perm: Permission ->
        RbacEvaluator.hasPermission(profile, perm, isOnline = isOnline)
    }

    val primaryNavItems = remember(profile.role, isOnline) {
        buildList {
            add(NavDestinationItem(AppRoute.HOME_DASHBOARD, "হোম", Icons.Rounded.Home, Permission.VIEW_DASHBOARD))
            add(NavDestinationItem(AppRoute.RECORD_SEARCH, "অনুসন্ধান", Icons.Rounded.Search, Permission.SEARCH_RECORDS))
            if (RbacEvaluator.hasPermission(profile, Permission.IMPORT_PDF)) {
                add(NavDestinationItem(AppRoute.PDF_IMPORT, "PDF", Icons.Rounded.PictureAsPdf, Permission.IMPORT_PDF))
            }
            if (RbacEvaluator.hasPermission(profile, Permission.VIEW_ADMIN_DASHBOARD)) {
                add(NavDestinationItem(AppRoute.ADMIN_DASHBOARD, "অ্যাডমিন", Icons.Rounded.AdminPanelSettings, Permission.VIEW_ADMIN_DASHBOARD))
            } else {
                add(NavDestinationItem(AppRoute.STATISTICS, "পরিসংখ্যান", Icons.Rounded.BarChart, Permission.VIEW_STATISTICS))
            }
            add(NavDestinationItem(AppRoute.SETTINGS, "সেটিংস", Icons.Rounded.Settings))
        }
    }

    val drawerItems = remember(profile.role) {
        buildList {
            add(NavDestinationItem(AppRoute.HOME_DASHBOARD, "ড্যাশবোর্ড", Icons.Rounded.Home))
            add(NavDestinationItem(AppRoute.AREA_SELECTION, "এলাকা নির্বাচন", Icons.Rounded.LocationCity, Permission.VIEW_RECORDS))
            add(NavDestinationItem(AppRoute.RECORD_SEARCH, "রেকর্ড অনুসন্ধান", Icons.Rounded.Search, Permission.SEARCH_RECORDS))
            if (RbacEvaluator.hasPermission(profile, Permission.CREATE_RECORD)) {
                add(NavDestinationItem(AppRoute.RECORD_MANAGEMENT, "রেকর্ড ব্যবস্থাপনা", Icons.Rounded.Description, Permission.CREATE_RECORD))
            }
            if (RbacEvaluator.hasPermission(profile, Permission.IMPORT_PDF)) {
                add(NavDestinationItem(AppRoute.PDF_IMPORT, "PDF ইমপোর্ট", Icons.Rounded.PictureAsPdf, Permission.IMPORT_PDF))
            }
            if (RbacEvaluator.hasPermission(profile, Permission.GENERATE_DOCUMENTS)) {
                add(NavDestinationItem(AppRoute.DOCUMENT_GENERATOR, "ডকুমেন্ট জেনারেটর", Icons.Rounded.Description, Permission.GENERATE_DOCUMENTS))
                add(NavDestinationItem(AppRoute.DESIGN_STUDIO, "কাস্টম ডিজাইন স্টুডিও", Icons.Rounded.Brush, Permission.GENERATE_DOCUMENTS))
                add(NavDestinationItem(AppRoute.CANDIDATE_PROFILES, "প্রার্থী তথ্য প্রোফাইল", Icons.Rounded.PersonOutline, Permission.GENERATE_DOCUMENTS))
                add(NavDestinationItem(AppRoute.UNIVERSAL_PRINT_HUB, "ইউনিভার্সাল প্রিন্ট হাব", Icons.Rounded.Print, Permission.GENERATE_DOCUMENTS))
            }
            if (RbacEvaluator.hasPermission(profile, Permission.USE_AI_TOOLS)) {
                add(NavDestinationItem(AppRoute.AI_ASSISTANT, "AI স্টুডিও", Icons.Rounded.AutoAwesome, Permission.USE_AI_TOOLS))
            }
            if (RbacEvaluator.hasPermission(profile, Permission.VIEW_STATISTICS)) {
                add(NavDestinationItem(AppRoute.STATISTICS, "পরিসংখ্যান", Icons.Rounded.BarChart, Permission.VIEW_STATISTICS))
            }
            if (RbacEvaluator.hasPermission(profile, Permission.MANAGE_BACKUP)) {
                add(NavDestinationItem(AppRoute.BACKUP, "ব্যাকআপ ও রিস্টোর", Icons.Rounded.Backup, Permission.MANAGE_BACKUP))
            }
            if (RbacEvaluator.hasPermission(profile, Permission.VIEW_ADMIN_DASHBOARD)) {
                add(NavDestinationItem(AppRoute.ADMIN_DASHBOARD, "অ্যাডমিন প্যানেল", Icons.Rounded.AdminPanelSettings, Permission.VIEW_ADMIN_DASHBOARD))
            }
            add(NavDestinationItem(AppRoute.SETTINGS, "সেটিংস ও গোপনীয়তা", Icons.Rounded.Settings))
        }
    }

    val isTopLevel = currentAppRoute in primaryNavItems.map { it.route }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.widthIn(max = 310.dp)) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UserAvatar(displayName = profile.displayName)
                        Column {
                            Text(
                                text = "৬ নং ওয়ার্ড ভোটার অনুসন্ধান",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${profile.displayName} • ${profile.parsedRole.displayNameBn}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider()
                    Spacer(Modifier.height(6.dp))
                    drawerItems.forEach { item ->
                        NavigationDrawerItem(
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label) },
                            selected = currentAppRoute == item.route,
                            onClick = { navigateTo(item.route) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 840.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = currentAppRoute.titleBn,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        navigationIcon = {
                            if (isTopLevel) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(Icons.Rounded.Menu, contentDescription = "মেনু খুলুন")
                                }
                            } else {
                                IconButton(
                                    onClick = { navController.popBackStack() },
                                    modifier = Modifier.testTag("navigate_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "ফিরে যান")
                                }
                            }
                        },
                        actions = {
                            StatusBadge(
                                label = if (isOnline) "অনলাইন" else "অফলাইন",
                                tone = if (isOnline) BadgeTone.SUCCESS else BadgeTone.WARNING,
                                icon = if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            primaryNavItems.forEach { item ->
                                NavigationBarItem(
                                    selected = currentAppRoute == item.route,
                                    onClick = { navigateTo(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(modifier = Modifier.width(80.dp)) {
                            Spacer(Modifier.height(12.dp))
                            primaryNavItems.forEach { item ->
                                NavigationRailItem(
                                    selected = currentAppRoute == item.route,
                                    onClick = { navigateTo(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label, maxLines = 1) }
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.HOME_DASHBOARD.route,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(AppRoute.HOME_DASHBOARD.route) {
                            DashboardScreen(
                                profile = profile,
                                recordCount = allRecords.size,
                                importCount = importJobs.size,
                                pendingRequestsCount = registrationRequests.count { it.parsedStatus == RequestStatus.PENDING },
                                recentLogs = recentActivities,
                                isOnline = isOnline,
                                onNavigate = navigateTo
                            )
                        }

                        composable(AppRoute.AREA_SELECTION.route) {
                            GuardedRoute(profile, AppRoute.AREA_SELECTION, isOnline, goHome) {
                                AreaSelectionScreen(
                                    areas = areas,
                                    selectedAreaCode = selectedAreaCode,
                                    onSelectArea = { code ->
                                        viewModel.selectAreaCode(code)
                                        navigateTo(AppRoute.RECORD_SEARCH)
                                    }
                                )
                            }
                        }

                        composable(AppRoute.RECORD_SEARCH.route) {
                            GuardedRoute(profile, AppRoute.RECORD_SEARCH, isOnline, goHome) {
                                RecordSearchScreen(
                                    records = filteredRecords,
                                    totalMatchingCount = totalMatchingCount,
                                    areas = areas,
                                    searchQuery = searchQuery,
                                    searchField = searchField,
                                    selectedAreaId = selectedAreaFilterId,
                                    genderFilter = genderFilter,
                                    sortOrder = sortOrder,
                                    searchHistory = searchHistory,
                                    maskedDisplay = maskedDisplay,
                                    canCreate = can(Permission.CREATE_RECORD),
                                    canImportPdf = can(Permission.IMPORT_PDF),
                                    onQueryChange = { viewModel.setSearchQuery(it) },
                                    onSearchFieldChange = { viewModel.setSearchField(it) },
                                    onAreaFilterChange = { viewModel.setAreaFilterId(it) },
                                    onGenderFilterChange = { viewModel.setGenderFilter(it) },
                                    onSortOrderChange = { viewModel.setSortOrder(it) },
                                    onSaveSearchHistory = { viewModel.saveCurrentSearchToHistory() },
                                    onClearSearchHistory = { viewModel.clearSearchHistory() },
                                    onResetFilters = { viewModel.resetSearchFilters() },
                                    onLoadMore = { viewModel.loadMoreRecords() },
                                    onOpenRecord = { id ->
                                        navController.navigate(AppRoute.recordDetailsRoute(id))
                                    },
                                    onOpenManagement = {
                                        viewModel.setEditingRecord(null)
                                        navigateTo(AppRoute.RECORD_MANAGEMENT)
                                    },
                                    onOpenPdfImport = { navigateTo(AppRoute.PDF_IMPORT) }
                                )
                            }
                        }

                        composable(
                            route = AppRoute.RECORD_DETAILS.route,
                            arguments = listOf(navArgument("recordId") { type = NavType.LongType })
                        ) { entry ->
                            val recordId = entry.arguments?.getLong("recordId") ?: -1L
                            val record = allRecords.firstOrNull { it.id == recordId }
                            GuardedRoute(profile, AppRoute.RECORD_DETAILS, isOnline, goHome) {
                                RecordDetailsScreen(
                                    record = record,
                                    canEdit = can(Permission.EDIT_RECORD),
                                    canDelete = can(Permission.DELETE_RECORD),
                                    canGenerateDocs = can(Permission.GENERATE_DOCUMENTS),
                                    onEdit = {
                                        viewModel.setEditingRecord(record)
                                        navigateTo(AppRoute.RECORD_MANAGEMENT)
                                    },
                                    onDelete = { rec ->
                                        viewModel.deleteRecord(rec)
                                        navController.popBackStack()
                                    },
                                    onGenerateNeutralSlip = { rec -> viewModel.generateNeutralSlip(rec) },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }

                        composable(AppRoute.RECORD_MANAGEMENT.route) {
                            GuardedRoute(profile, AppRoute.RECORD_MANAGEMENT, isOnline, goHome) {
                                val canAccessMode = editingRecord == null || can(Permission.EDIT_RECORD)
                                if (!canAccessMode) {
                                    UnauthorizedStateView(
                                        message = "রেকর্ড সম্পাদনার অনুমতি আপনার বর্তমান রোলের (${profile.parsedRole.displayNameBn}) নেই।",
                                        onGoBack = {
                                            viewModel.setEditingRecord(null)
                                            navController.popBackStack()
                                        }
                                    )
                                } else {
                                    RecordManagementScreen(
                                        areas = areas,
                                        editingRecord = editingRecord,
                                        existingSerialCodes = remember(allRecords) { allRecords.map { it.serialCode }.toSet() },
                                        onCancelEdit = {
                                            viewModel.setEditingRecord(null)
                                            navController.popBackStack()
                                        },
                                        onSaveRecord = { viewModel.saveRecord(it) },
                                        onAddArea = { c, n, d -> viewModel.addArea(c, n, d) }
                                    )
                                }
                            }
                        }

                        composable(AppRoute.PDF_IMPORT.route) {
                            GuardedRoute(profile, AppRoute.PDF_IMPORT, isOnline, goHome) {
                                PdfImportScreen(
                                    isProcessing = pdfState.isProcessing,
                                    progressCurrent = pdfState.progressCurrent,
                                    progressTotal = pdfState.progressTotal,
                                    lastFileName = pdfState.lastFileName,
                                    lastFileSizeBytes = pdfState.lastFileSizeBytes,
                                    lastStatusMessage = pdfState.lastStatusMessage,
                                    lastInspection = pdfState.lastInspection,
                                    fixtureResults = pdfState.fixtureResults,
                                    onPickPdf = { uri -> viewModel.importPdfUri(context, uri) },
                                    onCancelProcessing = { viewModel.cancelPdfProcessing() },
                                    onRunFixtureSuite = { viewModel.runPdfFixtureSuite() },
                                    onOpenPreview = { navigateTo(AppRoute.PDF_PREVIEW) },
                                    onOpenReview = { navigateTo(AppRoute.IMPORT_REVIEW) },
                                    onOpenHistory = { navigateTo(AppRoute.IMPORT_HISTORY) }
                                )
                            }
                        }

                        composable(AppRoute.PDF_PROCESSING.route) {
                            GuardedRoute(profile, AppRoute.PDF_PROCESSING, isOnline, goHome) {
                                PdfImportScreen(
                                    isProcessing = pdfState.isProcessing,
                                    progressCurrent = pdfState.progressCurrent,
                                    progressTotal = pdfState.progressTotal,
                                    lastFileName = pdfState.lastFileName,
                                    lastFileSizeBytes = pdfState.lastFileSizeBytes,
                                    lastStatusMessage = pdfState.lastStatusMessage,
                                    lastInspection = pdfState.lastInspection,
                                    fixtureResults = pdfState.fixtureResults,
                                    onPickPdf = { uri -> viewModel.importPdfUri(context, uri) },
                                    onCancelProcessing = { viewModel.cancelPdfProcessing() },
                                    onRunFixtureSuite = { viewModel.runPdfFixtureSuite() },
                                    onOpenPreview = { navigateTo(AppRoute.PDF_PREVIEW) },
                                    onOpenReview = { navigateTo(AppRoute.IMPORT_REVIEW) },
                                    onOpenHistory = { navigateTo(AppRoute.IMPORT_HISTORY) }
                                )
                            }
                        }

                        composable(AppRoute.PDF_PREVIEW.route) {
                            GuardedRoute(profile, AppRoute.PDF_PREVIEW, isOnline, goHome) {
                                PdfPreviewScreen(
                                    previewBitmap = pdfState.previewBitmap,
                                    pages = pdfState.lastInspection,
                                    onGoReview = { navigateTo(AppRoute.IMPORT_REVIEW) }
                                )
                            }
                        }

                        composable(AppRoute.PDF_VIEWER.route) {
                            GuardedRoute(profile, AppRoute.PDF_VIEWER, isOnline, goHome) {
                                PdfPreviewScreen(
                                    previewBitmap = pdfState.previewBitmap,
                                    pages = pdfState.lastInspection,
                                    onGoReview = { navigateTo(AppRoute.IMPORT_REVIEW) }
                                )
                            }
                        }

                        composable(AppRoute.IMPORT_REVIEW.route) {
                            GuardedRoute(profile, AppRoute.IMPORT_REVIEW, isOnline, goHome) {
                                ImportReviewScreen(
                                    pages = pdfState.lastInspection,
                                    onCommit = {
                                        viewModel.commitPdfDrafts()
                                        navigateTo(AppRoute.RECORD_SEARCH)
                                    }
                                )
                            }
                        }

                        composable(AppRoute.IMPORT_HISTORY.route) {
                            GuardedRoute(profile, AppRoute.IMPORT_HISTORY, isOnline, goHome) {
                                ImportHistoryScreen(jobs = importJobs)
                            }
                        }

                        composable(AppRoute.DOCUMENT_GENERATOR.route) {
                            GuardedRoute(profile, AppRoute.DOCUMENT_GENERATOR, isOnline, goHome) {
                                DocumentGeneratorScreen(
                                    recordCount = allRecords.size,
                                    documents = documents,
                                    isGenerating = docGenerating,
                                    statusMessage = docStatusMessage,
                                    onGenerate = { t, s, f, p -> viewModel.generateDocument(t, s, f, p) },
                                    onGenerateWithOptions = { t, s, f, p, ps, ori, cw, ch ->
                                        viewModel.generateDocument(t, s, f, p, ps, ori, cw, ch)
                                    },
                                    onPrint = { doc -> viewModel.printDocument(context, doc) },
                                    onShare = { doc -> viewModel.shareDocument(context, doc) },
                                    onOpenUniversalPrintHub = { navigateTo(AppRoute.UNIVERSAL_PRINT_HUB) },
                                    onOpenDesignStudio = { navigateTo(AppRoute.DESIGN_STUDIO) },
                                    onOpenCandidateProfiles = { navigateTo(AppRoute.CANDIDATE_PROFILES) }
                                )
                            }
                        }

                        composable(AppRoute.DESIGN_STUDIO.route) {
                            GuardedRoute(profile, AppRoute.DESIGN_STUDIO, isOnline, goHome) {
                                DesignStudioScreen(
                                    templates = documentTemplates,
                                    onSaveTemplate = { viewModel.saveDocumentTemplate(it) },
                                    onDuplicateTemplate = { viewModel.duplicateDocumentTemplate(it) },
                                    onDeleteTemplate = { viewModel.deleteDocumentTemplate(it) },
                                    onExportPdf = { viewModel.exportTemplatePdf(it) }
                                )
                            }
                        }

                        composable(AppRoute.CANDIDATE_PROFILES.route) {
                            GuardedRoute(profile, AppRoute.CANDIDATE_PROFILES, isOnline, goHome) {
                                CandidateProfileScreen(
                                    profiles = candidateProfiles,
                                    onSaveProfile = { viewModel.saveCandidateProfile(it) },
                                    onDeleteProfile = { viewModel.deleteCandidateProfile(it) }
                                )
                            }
                        }

                        composable(AppRoute.UNIVERSAL_PRINT_HUB.route) {
                            GuardedRoute(profile, AppRoute.UNIVERSAL_PRINT_HUB, isOnline, goHome) {
                                val app = context.applicationContext as com.example.WardVoterApp
                                val printVm: UniversalPrintHubViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                                    factory = UniversalPrintHubViewModel.Factory(app.container.universalPrinterManager)
                                )
                                var showVirtualLab by rememberSaveable { mutableStateOf(false) }
                                if (com.example.printer.virtual.VirtualPrinterEntryPoint.isAvailable && showVirtualLab) {
                                    androidx.activity.compose.BackHandler { showVirtualLab = false }
                                    com.example.printer.virtual.VirtualPrinterEntryPoint.VirtualPrinterDebugHost(
                                        database = app.container.database,
                                        onDismiss = { showVirtualLab = false }
                                    )
                                } else {
                                    UniversalPrintHubScreen(
                                        actorProfile = profile,
                                        viewModel = printVm,
                                        onOpenVirtualLab = if (com.example.printer.virtual.VirtualPrinterEntryPoint.isAvailable) {
                                            { showVirtualLab = true }
                                        } else null
                                    )
                                }
                            }
                        }

                        composable(AppRoute.STATISTICS.route) {
                            GuardedRoute(profile, AppRoute.STATISTICS, isOnline, goHome) {
                                StatisticsDashboardScreen(
                                    records = allRecords,
                                    areas = areas,
                                    documentsCount = documents.size,
                                    importsCount = importJobs.size
                                )
                            }
                        }

                        composable(AppRoute.BACKUP.route) {
                            GuardedRoute(profile, AppRoute.BACKUP, isOnline, goHome) {
                                BackupScreen(
                                    backups = backups,
                                    isBusy = backupState.isBusy,
                                    statusMessage = backupState.statusMessage,
                                    onCreateBackup = { viewModel.createBackup() },
                                    onShareBackup = { bak -> viewModel.shareBackup(context, bak) },
                                    onOpenRestore = { navigateTo(AppRoute.RESTORE) }
                                )
                            }
                        }

                        composable(AppRoute.RESTORE.route) {
                            GuardedRoute(profile, AppRoute.RESTORE, isOnline, goHome) {
                                RestoreScreen(
                                    localBackups = backups,
                                    preview = backupState.preview,
                                    statusMessage = backupState.statusMessage,
                                    errorMessage = backupState.errorMessage,
                                    onInspectUri = { uri -> viewModel.inspectBackupUri(context, uri) },
                                    onInspectLocal = { bak -> viewModel.inspectLocalBackup(bak) },
                                    onConfirmRestore = { prev -> viewModel.confirmRestore(prev) }
                                )
                            }
                        }

                        composable(AppRoute.AI_ASSISTANT.route) {
                            GuardedRoute(profile, AppRoute.AI_ASSISTANT, isOnline, goHome) {
                                AiAssistantScreen(
                                    isOnline = isOnline,
                                    analysisState = aiAnalysisState,
                                    imageState = aiImageState,
                                    generatedBitmap = generatedBanner,
                                    onAnalyze = { p, m -> viewModel.runAiAnalysis(p, m) },
                                    onGenerateImage = { p, s -> viewModel.generateAiBanner(p, s) }
                                )
                            }
                        }

                        composable(AppRoute.SETTINGS.route) {
                            SettingsScreen(
                                profile = profile,
                                themeMode = themeMode,
                                maskedDisplay = maskedDisplay,
                                isOnline = isOnline,
                                onThemeChange = { viewModel.setThemeMode(it) },
                                onMaskingChange = { viewModel.setMaskedDisplay(it) },
                                onOpenAbout = { navigateTo(AppRoute.ABOUT) },
                                onOpenPrivacy = { navigateTo(AppRoute.PRIVACY) },
                                onSignOut = onSignOut
                            )
                        }

                        composable(AppRoute.ABOUT.route) {
                            AboutAppScreen(onBack = { navController.popBackStack() })
                        }

                        composable(AppRoute.PRIVACY.route) {
                            PrivacyInfoScreen(onBack = { navController.popBackStack() })
                        }

                        // Admin Routes (31-40)
                        composable(AppRoute.ADMIN_DASHBOARD.route) {
                            GuardedRoute(profile, AppRoute.ADMIN_DASHBOARD, isOnline, goHome) {
                                AdminDashboardScreen(
                                    users = users,
                                    pendingRequests = registrationRequests,
                                    invitations = invitations,
                                    isOnline = isOnline,
                                    onNavigate = navigateTo
                                )
                            }
                        }

                        composable(AppRoute.USER_MANAGEMENT.route) {
                            GuardedRoute(profile, AppRoute.USER_MANAGEMENT, isOnline, goHome) {
                                UserManagementScreen(
                                    actorProfile = profile,
                                    users = users,
                                    isOnline = isOnline,
                                    onOpenUser = { uid ->
                                        navController.navigate(AppRoute.userProfileAdminRoute(uid))
                                    }
                                )
                            }
                        }

                        composable(
                            route = AppRoute.USER_PROFILE_ADMIN.route,
                            arguments = listOf(navArgument("uid") { type = NavType.StringType })
                        ) { entry ->
                            val targetUid = entry.arguments?.getString("uid")
                            GuardedRoute(profile, AppRoute.USER_PROFILE_ADMIN, isOnline, goHome) {
                                RoleManagementScreen(
                                    actorProfile = profile,
                                    users = users,
                                    filterTargetUid = targetUid,
                                    isOnline = isOnline,
                                    onChangeRoleOrStatus = { u, r, s, lbl ->
                                        viewModel.updateUserRoleOrStatus(u, r, s, lbl)
                                    }
                                )
                            }
                        }

                        composable(AppRoute.INVITATION_MANAGEMENT.route) {
                            GuardedRoute(profile, AppRoute.INVITATION_MANAGEMENT, isOnline, goHome) {
                                InvitationManagementScreen(
                                    actorRole = profile.parsedRole,
                                    invitations = invitations,
                                    lastGeneratedCode = lastGeneratedCode,
                                    statusMessage = adminStatusMessage,
                                    isOnline = isOnline,
                                    onCreateInvitation = { email, role -> viewModel.createInvitation(email, role) },
                                    onRevoke = { hash -> viewModel.revokeInvitation(hash) }
                                )
                            }
                        }

                        composable(AppRoute.PENDING_REQUESTS.route) {
                            GuardedRoute(profile, AppRoute.PENDING_REQUESTS, isOnline, goHome) {
                                PendingRequestsScreen(
                                    actorProfile = profile,
                                    requests = registrationRequests,
                                    isOnline = isOnline,
                                    onReview = { uid, role, approve -> viewModel.reviewRequest(uid, role, approve) },
                                    onDeleteRejected = { request -> viewModel.deleteRegistrationRequest(request) }
                                )
                            }
                        }

                        composable(AppRoute.ROLE_MANAGEMENT.route) {
                            GuardedRoute(profile, AppRoute.ROLE_MANAGEMENT, isOnline, goHome) {
                                RoleManagementScreen(
                                    actorProfile = profile,
                                    users = users,
                                    isOnline = isOnline,
                                    onChangeRoleOrStatus = { u, r, s, lbl ->
                                        viewModel.updateUserRoleOrStatus(u, r, s, lbl)
                                    }
                                )
                            }
                        }

                        composable(AppRoute.PERMISSION_MANAGEMENT.route) {
                            GuardedRoute(profile, AppRoute.PERMISSION_MANAGEMENT, isOnline, goHome) {
                                PermissionMatrixScreen()
                            }
                        }

                        composable(AppRoute.AUDIT_LOG.route) {
                            GuardedRoute(profile, AppRoute.AUDIT_LOG, isOnline, goHome) {
                                AuditLogScreen(logs = auditLogs, isOnline = isOnline)
                            }
                        }

                        composable(AppRoute.ACCOUNT_SUSPENSION.route) {
                            GuardedRoute(profile, AppRoute.ACCOUNT_SUSPENSION, isOnline, goHome) {
                                AccountActionListScreen(
                                    actorProfile = profile,
                                    users = users,
                                    isRevocation = false,
                                    isOnline = isOnline,
                                    onAction = { target, newStatus ->
                                        viewModel.updateUserRoleOrStatus(
                                            target = target,
                                            newRole = target.parsedRole,
                                            newStatus = newStatus,
                                            actionLabel = if (newStatus == com.example.domain.model.AccountStatus.ACTIVE) "USER_REACTIVATED" else "USER_SUSPENDED"
                                        )
                                    }
                                )
                            }
                        }

                        composable(AppRoute.ACCOUNT_REVOCATION.route) {
                            GuardedRoute(profile, AppRoute.ACCOUNT_REVOCATION, isOnline, goHome) {
                                AccountActionListScreen(
                                    actorProfile = profile,
                                    users = users,
                                    isRevocation = true,
                                    isOnline = isOnline,
                                    onAction = { target, newStatus ->
                                        viewModel.updateUserRoleOrStatus(
                                            target = target,
                                            newRole = target.parsedRole,
                                            newStatus = newStatus,
                                            actionLabel = if (newStatus == com.example.domain.model.AccountStatus.ACTIVE) "USER_REACTIVATED" else "USER_REVOKED"
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuardedRoute(
    profile: UserProfileDto,
    route: AppRoute,
    isOnline: Boolean,
    onGoHome: () -> Unit,
    content: @Composable () -> Unit
) {
    val perm = route.requiredPermission
    val hasBasePerm = perm == null || RbacEvaluator.hasPermission(
        profile = profile,
        permission = perm,
        isOnline = isOnline,
        requiresFreshOnlineAuth = false
    )
    val allowed = perm == null || RbacEvaluator.hasPermission(
        profile = profile,
        permission = perm,
        isOnline = isOnline,
        requiresFreshOnlineAuth = route.requiresOnline
    )
    if (!allowed) {
        val message = if (hasBasePerm && route.requiresOnline && !isOnline) {
            "‘${route.titleBn}’ একটি সংবেদনশীল অনলাইন কার্যক্রম। অনুগ্রহ করে ইন্টারনেট সংযোগ চালু করে পুনরায় অনুমোদন যাচাই করুন।"
        } else {
            "‘${route.titleBn}’ অংশটি আপনার বর্তমান রোল (${profile.parsedRole.displayNameBn}) এর জন্য অনুমোদিত নয়।"
        }
        UnauthorizedStateView(
            message = message,
            onGoBack = onGoHome
        )
    } else {
        content()
    }
}
