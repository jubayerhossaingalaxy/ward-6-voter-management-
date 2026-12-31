package com.example.printer.virtual

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.ui.components.BadgeTone
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge

/**
 * Debug-only Developer Virtual Printer Lab dashboard.
 * Completely excluded from Release builds via app/src/debug/ source-set isolation.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VirtualPrinterDebugScreen(
    controller: VirtualPrinterTestController,
    onDismiss: () -> Unit
) {
    val devices by controller.devices.collectAsStateWithLifecycle()
    val selectedId by controller.selectedPrinterId.collectAsStateWithLifecycle()
    val captures by controller.captures.collectAsStateWithLifecycle()
    val logs by controller.logs.collectAsStateWithLifecycle()
    val testResults by controller.testResults.collectAsStateWithLifecycle()
    val tcpStatus by controller.tcpStatus.collectAsStateWithLifecycle()
    val jobQueue by controller.jobQueue.collectAsStateWithLifecycle()
    val isPaused by controller.isQueuePaused.collectAsStateWithLifecycle()
    val lastMessage by controller.lastMessage.collectAsStateWithLifecycle()
    val isBusy by controller.isBusy.collectAsStateWithLifecycle()

    val selectedDevice = devices.firstOrNull { it.id == selectedId } ?: devices.firstOrNull()
    val latestCapture = captures.firstOrNull()

    var inspectorTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var failureExpanded by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.safeDrawingPadding(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Virtual Printer Lab (DEBUG)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Software simulation • Real encoders • No hardware", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("vp_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { controller.clearOutputs() }, modifier = Modifier.testTag("vp_clear_outputs_button")) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear Outputs")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp)
                .testTag("vp_lazy_list"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(
                    title = "Local Virtual TCP Server",
                    trailing = {
                        StatusBadge(
                            label = if (tcpStatus.isRunning) "127.0.0.1:${tcpStatus.port}" else "STOPPED",
                            tone = if (tcpStatus.isRunning) BadgeTone.SUCCESS else BadgeTone.WARNING
                        )
                    }
                ) {
                    Text(
                        lastMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("vp_status_banner")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (tcpStatus.isRunning) controller.stopTcpServer() else controller.startTcpServer()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("vp_toggle_tcp_button")
                        ) {
                            Icon(Icons.Rounded.Dns, contentDescription = null)
                            Text(if (tcpStatus.isRunning) " Stop TCP" else " Start TCP Server")
                        }
                        OutlinedButton(
                            onClick = { showAddDialog = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("vp_add_printer_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add Virtual Printer")
                            Text(" Add")
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Virtual Devices (${devices.size})") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        devices.forEach { d ->
                            FilterChip(
                                selected = d.id == selectedDevice?.id,
                                onClick = { controller.selectPrinter(d.id) },
                                label = { Text("${d.protocol.name} ${d.paperWidthMm}mm") },
                                modifier = Modifier.testTag("vp_device_${d.id}")
                            )
                        }
                    }
                    selectedDevice?.let { dev ->
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${dev.transport.name} • ${dev.deviceIdentifier} • Jobs: ${dev.totalJobsReceived} • Bytes: ${dev.totalBytesReceived}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(dev.status.label, if (dev.isConnected) BadgeTone.SUCCESS else BadgeTone.INFO)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { controller.connectSelected() },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("vp_connect_button")
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null)
                                Text(" Connect")
                            }
                            OutlinedButton(
                                onClick = { controller.disconnectSelected() },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("vp_disconnect_button")
                            ) {
                                Icon(Icons.Rounded.LinkOff, contentDescription = null)
                                Text(" Disconnect")
                            }
                            IconButton(
                                onClick = { controller.removeSelectedPrinter() },
                                modifier = Modifier.testTag("vp_remove_printer_button")
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove Virtual Printer")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        ExposedDropdownMenuBox(
                            expanded = failureExpanded,
                            onExpandedChange = { failureExpanded = !failureExpanded }
                        ) {
                            OutlinedTextField(
                                value = dev.failureConfig.mode.label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Inject Failure Mode") },
                                leadingIcon = { Icon(Icons.Rounded.BugReport, contentDescription = null) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = failureExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("vp_failure_mode_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = failureExpanded,
                                onDismissRequest = { failureExpanded = false }
                            ) {
                                FailureInjectionMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text("[${mode.category}] ${mode.label}") },
                                        onClick = {
                                            controller.setFailureConfig(dev.id, FailureInjectionConfig(mode = mode))
                                            failureExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Send Real Production Pipeline Jobs") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { controller.runTestPrint() },
                            enabled = !isBusy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("vp_test_print_button")
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null)
                            Text(" Test Print")
                        }
                        OutlinedButton(
                            onClick = { controller.printSampleBengaliDocument() },
                            enabled = !isBusy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("vp_bengali_doc_button")
                        ) { Text("Bengali Doc") }
                        OutlinedButton(
                            onClick = { controller.printSampleReceipt() },
                            enabled = !isBusy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("vp_receipt_button")
                        ) {
                            Icon(Icons.Rounded.ReceiptLong, contentDescription = null)
                            Text(" Receipt")
                        }
                        OutlinedButton(
                            onClick = { controller.printSampleLabel() },
                            enabled = !isBusy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("vp_label_button")
                        ) { Text("Label") }
                        OutlinedButton(
                            onClick = { controller.printPdfWorkflow() },
                            enabled = !isBusy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("vp_pdf_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                            Text(" Print PDF")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (isPaused) controller.resumeQueue() else controller.pauseQueue() },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("vp_pause_resume_button")
                        ) {
                            Icon(if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null)
                            Text(if (isPaused) " Resume Queue" else " Pause Queue")
                        }
                        OutlinedButton(
                            onClick = { controller.cancelLatestActiveJob() },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("vp_cancel_job_button")
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null)
                            Text(" Cancel")
                        }
                        OutlinedButton(
                            onClick = { controller.retryLatestFailedJob() },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("vp_retry_failed_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Text(" Retry Failed")
                        }
                    }
                }
            }

            item {
                PrimaryTabRow(selectedTabIndex = inspectorTab) {
                    Tab(selected = inspectorTab == 0, onClick = { inspectorTab = 0 }, text = { Text("Preview") }, modifier = Modifier.testTag("vp_tab_preview"))
                    Tab(selected = inspectorTab == 1, onClick = { inspectorTab = 1 }, text = { Text("Commands") }, modifier = Modifier.testTag("vp_tab_commands"))
                    Tab(selected = inspectorTab == 2, onClick = { inspectorTab = 2 }, text = { Text("Raw / Hex") }, modifier = Modifier.testTag("vp_tab_raw"))
                    Tab(selected = inspectorTab == 3, onClick = { inspectorTab = 3 }, text = { Text("Queue/Logs") }, modifier = Modifier.testTag("vp_tab_logs"))
                }
            }

            when (inspectorTab) {
                0 -> item {
                    SectionCard(title = "Rendered Virtual Output (${captures.size} captured)") {
                        if (latestCapture == null) {
                            Text("No captured output yet. Tap Test Print or Bengali Doc above.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text(latestCapture.renderedTextSummary, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            latestCapture.renderMetrics?.let { m ->
                                Spacer(Modifier.height(4.dp))
                                StatusBadge(
                                    label = "${m.widthPx}x${m.heightPx}px • Ink ${"%.1f".format(m.inkCoveragePercent)}% • Clipped=${m.clippedEdgeDetected}",
                                    tone = if (m.clippedEdgeDetected) BadgeTone.WARNING else BadgeTone.SUCCESS
                                )
                            }
                            latestCapture.previewBitmap?.let { bmp ->
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Virtual printer rendered preview",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> item {
                    SectionCard(title = "Parsed Commands & Unsupported Warnings") {
                        val stream = latestCapture?.parsedStream
                        if (stream == null) {
                            Text("No parsed stream yet.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("Valid: ${stream.isValid} | Supported: ${stream.supportedCount} | Unsupported: ${stream.unsupportedCount}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            if (stream.warnings.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                stream.warnings.forEach { w ->
                                    Text("⚠ $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            stream.commands.take(40).forEach { cmd ->
                                Text(
                                    "[+${cmd.byteOffset}] ${cmd.opcode} (${cmd.name}) ${if (cmd.supported) "" else "[UNSUPPORTED]"} ${cmd.params}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
                2 -> item {
                    SectionCard(title = "Raw Bytes / Hex Dump / SHA-256") {
                        if (latestCapture == null) {
                            Text("No raw bytes captured yet.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("Bytes: ${latestCapture.receivedByteCount}/${latestCapture.expectedByteCount} | Truncated=${latestCapture.truncated} | Corrupted=${latestCapture.corrupted}", style = MaterialTheme.typography.labelMedium)
                            Text("SHA-256: ${latestCapture.sha256Hex}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            Spacer(Modifier.height(6.dp))
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    latestCapture.hexPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.fillMaxWidth().padding(10.dp).horizontalScroll(rememberScrollState())
                                )
                            }
                        }
                    }
                }
                else -> {
                    item {
                        SectionCard(title = "Test Results (${testResults.size}) & Queue (${jobQueue.size})") {
                            if (testResults.isEmpty()) Text("No test results recorded yet.", style = MaterialTheme.typography.bodySmall)
                            testResults.take(10).forEach { r ->
                                Text("${r.status} • ${r.name} (${r.durationMs}ms) — ${r.details}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    items(logs.take(30)) { l ->
                        Text(
                            "[${l.level}] ${l.source}: ${l.message}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("Custom Virtual 80mm") }
        var widthText by remember { mutableStateOf("80") }
        var proto by remember { mutableStateOf(PrinterProtocol.ESC_POS) }
        var transport by remember { mutableStateOf(PrinterTransportType.BLUETOOTH_CLASSIC) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Virtual Printer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = widthText, onValueChange = { widthText = it }, label = { Text("Paper Width (mm)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(PrinterProtocol.ESC_POS, PrinterProtocol.TSPL, PrinterProtocol.ZPL, PrinterProtocol.CPCL).forEach { p ->
                            FilterChip(selected = proto == p, onClick = { proto = p }, label = { Text(p.name) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(PrinterTransportType.BLUETOOTH_CLASSIC, PrinterTransportType.BLUETOOTH_BLE, PrinterTransportType.USB_OTG, PrinterTransportType.WIFI_NETWORK).forEach { t ->
                            FilterChip(selected = transport == t, onClick = { transport = t }, label = { Text(t.name.take(10)) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    controller.addVirtualPrinter(name, transport, proto, widthText.toIntOrNull() ?: 80)
                    showAddDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
