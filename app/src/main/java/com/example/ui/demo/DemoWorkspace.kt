package com.example.ui.demo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.demo.DemoDataSource
import com.example.domain.model.UserRole
import com.example.ui.theme.AppIconSize
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.WardTheme

private data class DemoNavItem(
    val tab: DemoTab,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoWorkspace(
    demoViewModel: DemoViewModel,
    onExitDemoToLogin: () -> Unit
) {
    val selectedTab by demoViewModel.selectedTab.collectAsStateWithLifecycle()
    val simulatedRole by demoViewModel.simulatedRole.collectAsStateWithLifecycle()
    val demoThemeMode by demoViewModel.demoThemeMode.collectAsStateWithLifecycle()
    val areas by demoViewModel.areas.collectAsStateWithLifecycle()
    val records by demoViewModel.records.collectAsStateWithLifecycle()
    val filteredRecords by demoViewModel.filteredRecords.collectAsStateWithLifecycle()
    val importJobs by demoViewModel.importJobs.collectAsStateWithLifecycle()
    val reports by demoViewModel.reports.collectAsStateWithLifecycle()
    val activities by demoViewModel.activities.collectAsStateWithLifecycle()
    val searchQuery by demoViewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedAreaId by demoViewModel.selectedAreaId.collectAsStateWithLifecycle()
    val selectedFixture by demoViewModel.selectedFixture.collectAsStateWithLifecycle()
    val selectedRecord by demoViewModel.selectedRecord.collectAsStateWithLifecycle()
    val lastFeedback by demoViewModel.lastFeedback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(lastFeedback) {
        val msg = lastFeedback
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            demoViewModel.clearFeedback()
        }
    }

    // Back press navigates back to HOME inside Demo before exiting to Login.
    BackHandler {
        if (selectedTab != DemoTab.HOME) {
            demoViewModel.selectTab(DemoTab.HOME)
        } else {
            onExitDemoToLogin()
        }
    }

    val canPreviewAdmin = simulatedRole == UserRole.SUPER_ADMIN || simulatedRole == UserRole.ADMIN
    val primaryNavItems = remember(canPreviewAdmin) {
        buildList {
            add(DemoNavItem(DemoTab.HOME, Icons.Rounded.Home))
            add(DemoNavItem(DemoTab.SEARCH, Icons.Rounded.Search))
            add(DemoNavItem(DemoTab.PDF, Icons.Rounded.PictureAsPdf))
            if (canPreviewAdmin) {
                add(DemoNavItem(DemoTab.ADMIN, Icons.Rounded.AdminPanelSettings))
            } else {
                add(DemoNavItem(DemoTab.STATS, Icons.Rounded.BarChart))
            }
            add(DemoNavItem(DemoTab.SETTINGS, Icons.Rounded.Settings))
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DemoModeBanner(simulatedRole = simulatedRole)
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = "${selectedTab.labelBn} (ডেমো)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "লগইনবিহীন প্রদর্শনী • ${simulatedRole.displayNameBn}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { demoViewModel.resetDemoSession() },
                                modifier = Modifier.testTag("reset_demo_button")
                            ) {
                                Icon(
                                    Icons.Rounded.RestartAlt,
                                    contentDescription = "ডেমো সেশন রিসেট করুন"
                                )
                            }
                            TextButton(
                                onClick = onExitDemoToLogin,
                                modifier = Modifier
                                    .heightIn(min = AppSpacing.minTouchTarget)
                                    .testTag("exit_demo_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ExitToApp,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppIconSize.medium)
                                )
                                Spacer(Modifier.width(AppSpacing.xs))
                                Text("বের হন")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                    HorizontalDivider()
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        primaryNavItems.forEach { item ->
                            NavigationBarItem(
                                selected = selectedTab == item.tab,
                                onClick = { demoViewModel.selectTab(item.tab) },
                                icon = { Icon(item.icon, contentDescription = item.tab.labelBn) },
                                label = { Text(item.tab.labelBn, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("demo_nav_${item.tab.name}")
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
                    NavigationRail(modifier = Modifier.width(84.dp)) {
                        Spacer(Modifier.height(AppSpacing.sm))
                        primaryNavItems.forEach { item ->
                            NavigationRailItem(
                                selected = selectedTab == item.tab,
                                onClick = { demoViewModel.selectTab(item.tab) },
                                icon = { Icon(item.icon, contentDescription = item.tab.labelBn) },
                                label = { Text(item.tab.labelBn, maxLines = 1) },
                                modifier = Modifier.testTag("demo_rail_${item.tab.name}")
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    when (selectedTab) {
                        DemoTab.HOME -> DemoHomeTab(
                            simulatedRole = simulatedRole,
                            recordCount = records.size,
                            areaCount = areas.size,
                            importCount = importJobs.size,
                            reportCount = reports.size,
                            canPreviewAdmin = canPreviewAdmin,
                            activities = activities,
                            onSelectRole = { demoViewModel.switchRole(it) },
                            onNavigateTab = { demoViewModel.selectTab(it) }
                        )

                        DemoTab.SEARCH -> DemoSearchTab(
                            records = filteredRecords,
                            areas = areas,
                            searchQuery = searchQuery,
                            selectedAreaId = selectedAreaId,
                            selectedRecord = selectedRecord,
                            onQueryChange = { demoViewModel.setSearchQuery(it) },
                            onAreaFilterChange = { demoViewModel.setAreaFilter(it) },
                            onSelectRecord = { demoViewModel.setSelectedRecord(it) }
                        )

                        DemoTab.AREAS -> DemoAreasTab(
                            areas = areas,
                            records = records,
                            onAddDemoArea = { c, n, d -> demoViewModel.addDemoArea(c, n, d) },
                            onSelectAreaForSearch = { areaId ->
                                demoViewModel.setAreaFilter(areaId)
                                demoViewModel.selectTab(DemoTab.SEARCH)
                            }
                        )

                        DemoTab.PDF -> DemoPdfTab(
                            fixtures = demoViewModel.repository.pdfFixtures,
                            selectedFixture = selectedFixture,
                            importJobs = importJobs,
                            onSelectFixture = { demoViewModel.selectFixture(it) },
                            onRunSimulation = { demoViewModel.runSimulatedImport(it) }
                        )

                        DemoTab.REPORTS -> DemoReportsTab(
                            recordCount = records.size,
                            reports = reports,
                            onGenerateReport = { t, s, p -> demoViewModel.generateSampleReport(t, s, p) }
                        )

                        DemoTab.STATS -> DemoStatsTab(
                            areas = areas,
                            records = records,
                            importCount = importJobs.size,
                            reportCount = reports.size
                        )

                        DemoTab.ADMIN -> DemoAdminPreviewTab(
                            simulatedRole = simulatedRole,
                            users = demoViewModel.repository.adminUsers,
                            invitations = demoViewModel.repository.adminInvitations,
                            requests = demoViewModel.repository.adminRequests,
                            auditLogs = demoViewModel.repository.auditLogs,
                            onBlockedAction = { demoViewModel.blockProtectedAction(it) }
                        )

                        DemoTab.SETTINGS -> DemoSettingsTab(
                            demoThemeMode = demoThemeMode,
                            simulatedRole = simulatedRole,
                            onThemeChange = { demoViewModel.setDemoTheme(it) },
                            onRoleChange = { demoViewModel.switchRole(it) },
                            onBlockedAction = { demoViewModel.blockProtectedAction(it) },
                            onResetDemo = { demoViewModel.resetDemoSession() },
                            onExitDemo = onExitDemoToLogin
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DemoModeBanner(simulatedRole: UserRole) {
    val semantic = WardTheme.semantic
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("demo_mode_banner")
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = semantic.warningContainer,
        contentColor = semantic.warning
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs + 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Icon(
                Icons.Rounded.Science,
                contentDescription = "ডেমো মোড সূচক",
                modifier = Modifier.size(AppIconSize.medium)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = DemoDataSource.DEMO_BANNER_TEXT,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "ভূমিকা প্রিভিউ: ${simulatedRole.name} (শুধু সিমুলেটেড)",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
