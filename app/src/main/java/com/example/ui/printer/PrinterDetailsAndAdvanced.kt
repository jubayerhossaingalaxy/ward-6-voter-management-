package com.example.ui.printer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Troubleshoot
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.HashUtils
import com.example.core.database.PrintHistoryEntity
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.DiscoveredPrinter
import com.example.printer.domain.FallbackRoute
import com.example.printer.domain.PrintDocumentType
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrintJobState
import com.example.printer.domain.PrinterDiagnostic
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.TroubleshootCode
import com.example.printer.driver.PrinterDriver
import com.example.ui.components.AppConfirmationDialog
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge

fun compatibilityTone(level: CompatibilityLevel): BadgeTone = when (level) {
    CompatibilityLevel.FULLY_VERIFIED -> BadgeTone.SUCCESS
    CompatibilityLevel.PROTOCOL_COMPATIBLE,
    CompatibilityLevel.SYSTEM_PRINT_SUPPORTED -> BadgeTone.INFO
    CompatibilityLevel.PARTIALLY_SUPPORTED,
    CompatibilityLevel.MANUFACTURER_DRIVER_REQUIRED,
    CompatibilityLevel.MANUAL_CONFIGURATION_REQUIRED -> BadgeTone.WARNING
    CompatibilityLevel.UNSUPPORTED,
    CompatibilityLevel.UNKNOWN -> BadgeTone.ERROR
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrinterDetailAndAdvancedCard(
    printer: DiscoveredPrinter,
    selectedDriverId: String?,
    availableDrivers: List<PrinterDriver>,
    manualPaperWidthMm: Int,
    showAdvanced: Boolean,
    isBusy: Boolean,
    onToggleAdvanced: () -> Unit,
    onSelectDriver: (String) -> Unit,
    onPaperWidthChange: (Int) -> Unit,
    onConnect: () -> Unit,
    onTestPrint: () -> Unit,
    onSaveProfile: () -> Unit
) {
    SectionCard(
        title = printer.displayName,
        trailing = { StatusBadge(printer.compatibility.labelBn, compatibilityTone(printer.compatibility)) }
    ) {
        Text(
            text = "${printer.identity.manufacturer ?: "অজানা ব্র্যান্ড"} • ${printer.transport.labelBn} • প্রোটোকল: ${printer.protocol.labelBn}",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = "আইডি: ${printer.maskedIdentifier} • কাগজ: ${HashUtils.toBengaliDigits(manualPaperWidthMm)}mm • বাংলা মোড: ${printer.capabilities.bengaliRenderingMode.labelBn}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = printer.compatibility.explanationBn,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "শারীরিক পরীক্ষা: ${printer.physicalTestStatus.labelBn}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onConnect,
                enabled = !isBusy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("printer_connect_button")
            ) { Text("সংযোগ করুন") }
            OutlinedButton(
                onClick = onTestPrint,
                enabled = !isBusy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("printer_test_button")
            ) { Text("টেস্ট প্রিন্ট") }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onSaveProfile,
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("printer_save_profile_button")
        ) {
            Icon(Icons.Rounded.Save, contentDescription = null)
            Text(" যাচাইকৃত প্রোফাইল সংরক্ষণ")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onToggleAdvanced,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("printer_advanced_toggle")
        ) {
            Icon(if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
            Icon(Icons.Rounded.Settings, contentDescription = null)
            Text(if (showAdvanced) " Advanced Settings লুকান" else " Advanced Settings (ড্রাইভার ও ম্যানুয়াল)")
        }
        if (showAdvanced) {
            Spacer(Modifier.height(10.dp))
            Text("ড্রাইভার নির্বাচন:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                availableDrivers.forEach { drv ->
                    FilterChip(
                        selected = drv.driverId == selectedDriverId,
                        onClick = { onSelectDriver(drv.driverId) },
                        label = { Text(drv.driverNameBn) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("কাগজের প্রস্থ (ম্যানুয়াল):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(58, 80, 100, 210).forEach { w ->
                    FilterChip(
                        selected = manualPaperWidthMm == w,
                        onClick = { onPaperWidthChange(w) },
                        label = { Text(if (w == 210) "A4 (210mm)" else "${w}mm") }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrintPreviewAndQueueSection(
    uiState: PrintHubUiState,
    jobs: List<PrintJob>,
    onUpdateDoc: (String, String, PrintDocumentType) -> Unit,
    onCopiesChange: (Int) -> Unit = {},
    onSubmitPrint: (savePdfOnly: Boolean, confirmExternalShare: Boolean) -> Unit,
    onCancelJob: (String) -> Unit,
    onClearCompleted: () -> Unit = {}
) {
    var confirmExternalDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "প্রিন্ট প্রিভিউ ও বাংলা রেন্ডারিং") {
            OutlinedTextField(
                value = uiState.previewTitle,
                onValueChange = { onUpdateDoc(it, uiState.previewBody, uiState.previewDocType) },
                label = { Text("নথির শিরোনাম") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("print_title_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = uiState.previewBody,
                onValueChange = { onUpdateDoc(uiState.previewTitle, it, uiState.previewDocType) },
                label = { Text("বাংলা / ইংরেজি টেক্সট নমুনা") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("print_body_input")
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    PrintDocumentType.MIXED_BN_EN,
                    PrintDocumentType.BENGALI_TEXT,
                    PrintDocumentType.PLAIN_TEXT,
                    PrintDocumentType.ADMIN_REPORT
                ).forEach { t ->
                    FilterChip(
                        selected = uiState.previewDocType == t,
                        onClick = { onUpdateDoc(uiState.previewTitle, uiState.previewBody, t) },
                        label = { Text(t.labelBn) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("কপির সংখ্যা:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { count ->
                    FilterChip(
                        selected = uiState.previewCopies == count,
                        onClick = { onCopiesChange(count) },
                        label = { Text(HashUtils.toBengaliDigits(count)) },
                        modifier = Modifier.testTag("copies_chip_$count")
                    )
                }
            }
            if (uiState.previewRenderedText.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = uiState.previewRenderedText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (uiState.selectedPrinter?.protocol == PrinterProtocol.MANUFACTURER_SDK) {
                            confirmExternalDialog = true
                        } else {
                            onSubmitPrint(false, false)
                        }
                    },
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("submit_print_job_button")
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null)
                    Text(" প্রিন্ট করুন")
                }
                OutlinedButton(
                    onClick = { onSubmitPrint(true, false) },
                    enabled = !uiState.isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_pdf_fallback_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                    Text(" PDF সংরক্ষণ")
                }
            }
        }

        SectionCard(title = "স্বয়ংক্রিয় বিকল্প ক্রম (Fallback Chain)") {
            uiState.fallbackRoutes.forEach { route: FallbackRoute ->
                Text(
                    text = "${HashUtils.toBengaliDigits(route.priority)}. ${route.labelBn} — ${route.descriptionBn}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SectionCard(
            title = "প্রিন্ট কিউ (${HashUtils.toBengaliDigits(jobs.size)})",
            trailing = if (jobs.isNotEmpty()) {
                {
                    OutlinedButton(
                        onClick = onClearCompleted,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("clear_completed_jobs_button")
                    ) { Text("সম্পন্ন মুছুন") }
                }
            } else null
        ) {
            if (jobs.isEmpty()) {
                EmptyStateView("কোনো প্রিন্ট কাজ কিউতে নেই", "উপরের প্রিন্ট বোতাম থেকে নতুন জব যোগ করুন।")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    jobs.forEach { job ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(job.documentTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${job.printerName} • ${job.routeUsed.labelBn}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (job.messageBn.isNotBlank()) {
                                    Text(job.messageBn, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            StatusBadge(
                                job.state.labelBn,
                                when (job.state) {
                                    PrintJobState.COMPLETED -> BadgeTone.SUCCESS
                                    PrintJobState.FAILED -> BadgeTone.ERROR
                                    PrintJobState.FALLBACK_OPENED -> BadgeTone.INFO
                                    PrintJobState.RETRY_PENDING -> BadgeTone.WARNING
                                    else -> BadgeTone.WARNING
                                }
                            )
                        }
                        if (job.state in setOf(
                                PrintJobState.QUEUED,
                                PrintJobState.RENDERING,
                                PrintJobState.CONNECTING,
                                PrintJobState.PRINTING,
                                PrintJobState.RETRY_PENDING
                            )
                        ) {
                            OutlinedButton(
                                onClick = { onCancelJob(job.jobId) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("বাতিল") }
                        }
                    }
                }
            }
        }
    }

    if (confirmExternalDialog) {
        AppConfirmationDialog(
            title = "বাইরের প্রিন্ট অ্যাপে নথি পাঠাবেন?",
            message = "আপনার সম্মতি ছাড়া কোনো নথি বাইরের নির্মাতার অ্যাপে পাঠানো হয় না। নিশ্চিত করলে PDF শেয়ার হবে।",
            confirmLabel = "সম্মত ও পাঠান",
            onConfirm = {
                confirmExternalDialog = false
                onSubmitPrint(false, true)
            },
            onDismiss = { confirmExternalDialog = false }
        )
    }
}

@Composable
fun PrintHistoryAndTroubleshootSection(
    history: List<PrintHistoryEntity>,
    activeDiagnostics: List<PrinterDiagnostic>,
    onRetryConnect: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (activeDiagnostics.isNotEmpty()) {
            SectionCard(title = "সক্রিয় সমস্যা ও সমাধান") {
                activeDiagnostics.forEach { d ->
                    StatusBadge(d.code.titleBn, BadgeTone.WARNING, icon = Icons.Rounded.Troubleshoot)
                    Text(d.code.explanationBn, style = MaterialTheme.typography.bodySmall)
                    Text("সমাধান: ${d.code.recoveryActionBn}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedButton(onClick = onRetryConnect, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Text(" পুনরায় সংযোগ চেষ্টা করুন")
                }
            }
        }

        SectionCard(title = "প্রিন্ট ইতিহাস (${HashUtils.toBengaliDigits(history.size)})") {
            Text(
                "গোপনীয়তা নোট: প্রিন্ট ইতিহাসে কোনো ব্যক্তিগত তথ্য বা পূর্ণ Bluetooth ঠিকানা সংরক্ষিত হয় না।",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            if (history.isEmpty()) {
                EmptyStateView("কোনো প্রিন্ট ইতিহাস নেই", "প্রিন্ট সম্পন্ন হলে সারসংক্ষেপ এখানে দেখা যাবে।")
            } else {
                history.take(20).forEach { h ->
                    Text(
                        "• ${h.documentLabel} → ${h.printerDisplayName} (${h.status})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "${HashUtils.formatTimestampBn(h.createdAt)} • ${HashUtils.toBengaliDigits(h.pageCount)} পৃষ্ঠা",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        SectionCard(title = "সাধারণ সমস্যা সমাধান গাইড (${HashUtils.toBengaliDigits(TroubleshootCode.entries.size)})") {
            TroubleshootCode.entries.forEach { code ->
                Text("• ${code.titleBn}: ${code.recoveryActionBn}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
