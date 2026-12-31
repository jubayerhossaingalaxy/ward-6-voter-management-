package com.example.ui.printer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.HashUtils
import com.example.domain.model.UserProfileDto
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.PrinterTransportType
import com.example.printer.transport.PrinterPermissions
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge

@Composable
fun UniversalPrintHubScreen(
    actorProfile: UserProfileDto,
    viewModel: UniversalPrintHubViewModel
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val jobs by viewModel.jobQueue.collectAsStateWithLifecycle()
    val savedProfiles by viewModel.savedProfiles.collectAsStateWithLifecycle()
    val history by viewModel.printHistory.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val btGranted = grants.values.all { it }
        if (btGranted) {
            viewModel.searchPrinters(actorProfile)
        } else {
            viewModel.reportPermissionDenied()
            // Safe fallback discovery without Bluetooth permissions
            viewModel.searchPrinters(
                actorProfile,
                enabledTransports = setOf(
                    PrinterTransportType.USB_OTG,
                    PrinterTransportType.WIFI_NETWORK,
                    PrinterTransportType.ANDROID_SYSTEM_PRINT
                )
            )
        }
    }

    val startSmartDiscovery: () -> Unit = {
        val hasScan = PrinterPermissions.hasBluetoothScanPermission(context)
        val hasConn = PrinterPermissions.hasBluetoothConnectPermission(context)
        if (hasScan && hasConn) {
            viewModel.searchPrinters(actorProfile)
        } else {
            btPermissionLauncher.launch(PrinterPermissions.requiredBluetoothPermissions())
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("প্রিন্টার হাব") },
                modifier = Modifier.testTag("print_tab_dashboard")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("প্রিভিউ ও কিউ") },
                modifier = Modifier.testTag("print_tab_queue")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("ইতিহাস ও সহায়তা") },
                modifier = Modifier.testTag("print_tab_history")
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        SectionCard(
                            title = "ইউনিভার্সাল প্লাগ-অ্যান্ড-প্লে প্রিন্টার",
                            trailing = {
                                StatusBadge(
                                    label = when {
                                        connection.isDirectSocketConnected -> "সরাসরি সংযুক্ত"
                                        connection.isSystemPrintMode -> "সিস্টেম প্রিন্ট"
                                        else -> "অসংযুক্ত"
                                    },
                                    tone = when {
                                        connection.isDirectSocketConnected -> BadgeTone.SUCCESS
                                        connection.isSystemPrintMode -> BadgeTone.INFO
                                        else -> BadgeTone.WARNING
                                    }
                                )
                            }
                        ) {
                            Text(
                                "ধাপ ${HashUtils.toBengaliDigits(uiState.activeStep)} / ৮ • ${connection.statusTextBn}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "সব প্রিন্টার মডেলের ১০০% সমর্থন দাবি করা হয় না। অজানা প্রিন্টারে কোনো ঝুঁকিপূর্ণ কমান্ড পাঠানো হয় না।",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = startSmartDiscovery,
                                    enabled = !uiState.isScanning,
                                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("search_printers_button")
                                ) {
                                    Icon(
                                        if (uiState.isScanning) Icons.AutoMirrored.Rounded.BluetoothSearching else Icons.Rounded.Search,
                                        contentDescription = null
                                    )
                                    Text(if (uiState.isScanning) " খোঁজা হচ্ছে…" else " প্রিন্টার খুঁজুন")
                                }
                                if (connection.isDirectSocketConnected || connection.isSystemPrintMode) {
                                    OutlinedButton(
                                        onClick = { viewModel.disconnect() },
                                        modifier = Modifier.heightIn(min = 50.dp)
                                    ) {
                                        Icon(Icons.Rounded.LinkOff, contentDescription = "সংযোগ বিচ্ছিন্ন")
                                    }
                                }
                            }
                            if (uiState.statusMessageBn != null) {
                                Spacer(Modifier.height(8.dp))
                                StatusBadge(uiState.statusMessageBn!!, BadgeTone.INFO)
                            }
                        }
                    }

                    uiState.selectedPrinter?.let { selected ->
                        item {
                            PrinterDetailAndAdvancedCard(
                                printer = selected,
                                selectedDriverId = uiState.selectedDriverId,
                                availableDrivers = viewModel.availableDrivers,
                                manualPaperWidthMm = uiState.manualPaperWidthMm,
                                showAdvanced = uiState.showAdvancedSettings,
                                isBusy = uiState.isBusy,
                                onToggleAdvanced = { viewModel.toggleAdvancedSettings() },
                                onSelectDriver = { viewModel.selectDriver(it) },
                                onPaperWidthChange = { viewModel.setManualPaperWidth(it) },
                                onConnect = { viewModel.connectSelected(actorProfile) },
                                onTestPrint = { viewModel.runTestPrint(actorProfile) },
                                onSaveProfile = { viewModel.saveSelectedProfile(actorProfile) }
                            )
                        }
                    }

                    item {
                        Text(
                            "শনাক্তকৃত প্রিন্টারসমূহ (${HashUtils.toBengaliDigits(uiState.discoveredPrinters.size)})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (uiState.discoveredPrinters.isEmpty()) {
                        item {
                            EmptyStateView(
                                "এখনো কোনো প্রিন্টার খোঁজা হয়নি",
                                "Bluetooth, USB OTG, Wi-Fi ও Android সিস্টেম প্রিন্ট খুঁজতে ‘প্রিন্টার খুঁজুন’ বোতামে চাপ দিন।"
                            )
                        }
                    } else {
                        items(uiState.discoveredPrinters, key = { it.id }) { printer ->
                            DiscoveredPrinterCard(
                                printer = printer,
                                isSelected = uiState.selectedPrinter?.id == printer.id,
                                onSelect = { viewModel.selectPrinter(printer) }
                            )
                        }
                    }

                    if (savedProfiles.isNotEmpty()) {
                        item {
                            SectionCard(title = "সংরক্ষিত যাচাইকৃত প্রোফাইল (${HashUtils.toBengaliDigits(savedProfiles.size)})") {
                                savedProfiles.forEach { prof ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(prof.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${prof.brand} • ${prof.transport.labelBn} • ${HashUtils.toBengaliDigits(prof.paperWidthMm)}mm • ${prof.maskedIdentifier}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { viewModel.deleteProfile(prof.id) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "প্রোফাইল মুছুন")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        PrintPreviewAndQueueSection(
                            uiState = uiState,
                            jobs = jobs,
                            onUpdateDoc = { t, b, type -> viewModel.updatePreviewDocument(t, b, type) },
                            onSubmitPrint = { saveOnly, extOk ->
                                viewModel.submitPrintJob(actorProfile, context, saveOnly, extOk)
                            },
                            onCancelJob = { viewModel.cancelJob(it) }
                        )
                    }
                }

                else -> {
                    item {
                        PrintHistoryAndTroubleshootSection(
                            history = history,
                            activeDiagnostics = uiState.diagnostics,
                            onRetryConnect = { viewModel.reconnect() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredPrinterCard(
    printer: DiscoveredPrinter,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    SectionCard(
        title = printer.displayName,
        trailing = { StatusBadge(printer.compatibility.labelBn, compatibilityTone(printer.compatibility)) }
    ) {
        Text(
            "${printer.transport.labelBn} • ${printer.protocol.labelBn} • ${printer.identity.manufacturer ?: "অজানা ব্র্যান্ড"}",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "আইডি: ${printer.maskedIdentifier} • ${HashUtils.toBengaliDigits(printer.capabilities.paperWidthMm)}mm",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (printer.notesBn.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(printer.notesBn, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onSelect,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("select_printer_${printer.id}")
        ) {
            Icon(Icons.Rounded.Print, contentDescription = null)
            Text(if (isSelected) " নির্বাচিত" else " নির্বাচন করুন")
        }
    }
}
