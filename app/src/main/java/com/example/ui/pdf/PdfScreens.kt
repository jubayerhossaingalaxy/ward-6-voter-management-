package com.example.ui.pdf

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.HashUtils
import com.example.core.database.ImportJobEntity
import com.example.domain.model.FixtureTestResult
import com.example.domain.model.PageInspectionResult
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge

import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.ui.components.FilePickerCard
import com.example.ui.components.ProcessingStatusCard

@Composable
fun PdfImportScreen(
    isProcessing: Boolean,
    progressCurrent: Int,
    progressTotal: Int,
    lastFileName: String = "",
    lastFileSizeBytes: Long = 0L,
    lastStatusMessage: String? = null,
    lastInspection: List<PageInspectionResult>,
    fixtureResults: List<FixtureTestResult>,
    onPickPdf: (Uri) -> Unit,
    onCancelProcessing: () -> Unit = {},
    onRunFixtureSuite: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPickPdf(uri)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FilePickerCard(
                title = "স্থানীয় PDF ইমপোর্ট সেন্টার",
                description = "Storage Access Framework দিয়ে নিরাপদভাবে PDF নির্বাচন করুন। কোনো ফাইল ক্লাউড বা Firebase-এ আপলোড হয় না।",
                limitsHint = stringResource(R.string.pdf_limits_hint),
                buttonLabel = "PDF ফাইল নির্বাচন করুন",
                enabled = !isProcessing,
                onPickClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                testTag = "pick_pdf_button"
            )
        }

        if (isProcessing) {
            item {
                ProcessingStatusCard(
                    fileName = lastFileName,
                    currentPage = progressCurrent,
                    totalPages = progressTotal,
                    operationLabel = "পৃষ্ঠা বিশ্লেষণ ও কলাম পৃথকীকরণ চলছে…",
                    onCancel = onCancelProcessing
                )
            }
        }

        if (!lastStatusMessage.isNullOrBlank() && !isProcessing) {
            item {
                val isErrorOrCancel = lastStatusMessage.contains("ব্যর্থ") || lastStatusMessage.contains("বাতিল") || lastStatusMessage.contains("অতিক্রম")
                StatusBadge(
                    label = lastStatusMessage,
                    tone = if (isErrorOrCancel) BadgeTone.WARNING else BadgeTone.SUCCESS
                )
            }
        }

        item {
            OutlinedButton(
                onClick = onRunFixtureSuite,
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("run_fixtures_button")
            ) {
                Icon(Icons.Rounded.Science, contentDescription = null)
                Text(" ১০-ফিক্সচার (A–J) লেআউট টেস্ট চালান")
            }
        }

        if (lastInspection.isNotEmpty()) {
            val firstPage = lastInspection.first()
            val avgConfidencePct = (lastInspection.map { it.confidence }.average() * 100).toInt()
            val fileKb = (lastFileSizeBytes / 1024L).coerceAtLeast(1L)
            item {
                SectionCard(
                    title = "PDF ইনস্পেকশন ও ফলাফল",
                    trailing = { StatusBadge("${HashUtils.toBengaliDigits(lastInspection.size)} পৃষ্ঠা", BadgeTone.SUCCESS) }
                ) {
                    if (lastFileName.isNotBlank()) {
                        Text(
                            "ফাইল: $lastFileName (${HashUtils.toBengaliDigits(fileKb.toInt())} KB)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        "আকার: ${firstPage.widthPx}×${firstPage.heightPx} • মোড: ${firstPage.sourceMode.name} • গড় আত্মবিশ্বাস: ${HashUtils.toBengaliDigits(avgConfidencePct)}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = onOpenPreview, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Preview, contentDescription = null)
                            Text(" প্রিভিউ")
                        }
                        OutlinedButton(onClick = onOpenReview, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Text(" রিভিউ ও সেভ")
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Rounded.History, contentDescription = null)
                Text(" ইমপোর্ট ইতিহাস দেখুন")
            }
        }

        if (fixtureResults.isNotEmpty()) {
            item {
                val passedCount = fixtureResults.count { it.passed }
                SectionCard(
                    title = "রিগ্রেশন টেস্ট ফলাফল (A–J)",
                    trailing = {
                        StatusBadge(
                            label = "${HashUtils.toBengaliDigits(passedCount)}/${HashUtils.toBengaliDigits(fixtureResults.size)} সফল",
                            tone = if (passedCount == fixtureResults.size) BadgeTone.SUCCESS else BadgeTone.WARNING
                        )
                    }
                ) {
                    Text(
                        "১-কলাম, ২-কলাম, ৩-কলাম, স্ক্যান, ঘোরানো, নিম্ন রেজোলিউশন, ফাঁকা ও ক্ষতিগ্রস্ত PDF সিন্থেটিক ফিক্সচার যাচাই।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(fixtureResults, key = { it.spec.id }) { res ->
                SectionCard(
                    title = res.spec.titleBn,
                    trailing = {
                        StatusBadge(
                            label = if (res.passed) "পাস" else "ব্যর্থ",
                            tone = if (res.passed) BadgeTone.SUCCESS else BadgeTone.ERROR
                        )
                    }
                ) {
                    Text(res.detailBn, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "কলাম: ${HashUtils.toBengaliDigits(res.detectedColumns)} • রেকর্ড: ${HashUtils.toBengaliDigits(res.extractedRecordCount)} • আত্মবিশ্বাস: ${HashUtils.toBengaliDigits((res.confidence * 100).toInt())}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun PdfPreviewScreen(
    previewBitmap: Bitmap?,
    pages: List<PageInspectionResult>,
    onGoReview: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (previewBitmap != null) {
            item {
                SectionCard(title = "প্রথম পৃষ্ঠার রেন্ডার প্রিভিউ") {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "PDF পৃষ্ঠা প্রিভিউ",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
        items(pages, key = { it.pageNumber }) { page ->
            SectionCard(
                title = "পৃষ্ঠা ${HashUtils.toBengaliDigits(page.pageNumber)} — ${page.detectedLayout.labelBn}",
                trailing = {
                    StatusBadge(
                        label = if (page.columnsMergedDetected) "মার্জ সতর্কতা" else "বিচ্ছিন্ন কলাম",
                        tone = if (page.columnsMergedDetected) BadgeTone.ERROR else BadgeTone.SUCCESS
                    )
                }
            ) {
                Text("রেজোলিউশন: ${page.widthPx}×${page.heightPx} • কলাম: ${page.detectedColumnCount}", style = MaterialTheme.typography.bodySmall)
                page.issues.forEach { issue ->
                    Text("• $issue", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (pages.isNotEmpty()) {
            item {
                Button(onClick = onGoReview, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("ইমপোর্ট রিভিউ স্ক্রিনে যান")
                }
            }
        } else {
            item { EmptyStateView("কোনো প্রিভিউ নেই", "আগে একটি PDF নির্বাচন করে বিশ্লেষণ করুন।") }
        }
    }
}

@Composable
fun ImportReviewScreen(
    pages: List<PageInspectionResult>,
    onCommit: () -> Unit
) {
    val allDrafts = pages.flatMap { it.extractedRecords }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (allDrafts.isEmpty()) {
            item { EmptyStateView("কোনো খসড়া রেকর্ড নেই", "প্রথমে PDF ইমপোর্ট করে ফলাফল যাচাই করুন।") }
        } else {
            item {
                SectionCard(title = "ম্যানুয়াল রিভিউ ও অনুমোদন") {
                    Text(
                        "${HashUtils.toBengaliDigits(allDrafts.size)}টি খসড়া রেকর্ড পাওয়া গেছে। নিশ্চিত হলে স্থানীয় Room ডেটাবেসে সংরক্ষণ করুন।",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onCommit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("commit_import_button")
                    ) {
                        Text("স্থানীয় ডেটাবেসে সংরক্ষণ নিশ্চিত করুন")
                    }
                }
            }
            items(allDrafts.size) { idx ->
                val draft = allDrafts[idx]
                SectionCard(
                    title = draft.fullNameBn,
                    trailing = {
                        StatusBadge(
                            label = "${HashUtils.toBengaliDigits((draft.confidence * 100).toInt())}%",
                            tone = if (draft.warning == null) BadgeTone.SUCCESS else BadgeTone.WARNING
                        )
                    }
                ) {
                    Text("${draft.serialCode} • পাতা ${draft.pageNumber} • কলাম ${draft.columnIndex + 1}", style = MaterialTheme.typography.labelSmall)
                    Text("অভিভাবক: ${draft.guardianNameBn} | এলাকা: ${draft.areaNameBn}", style = MaterialTheme.typography.bodySmall)
                    if (draft.warning != null) {
                        Spacer(Modifier.height(4.dp))
                        StatusBadge(draft.warning, BadgeTone.WARNING)
                    }
                }
            }
        }
    }
}

@Composable
fun ImportHistoryScreen(jobs: List<ImportJobEntity>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (jobs.isEmpty()) {
            item { EmptyStateView("কোনো ইমপোর্ট ইতিহাস নেই", "PDF ইমপোর্ট সম্পন্ন হলে তার রিপোর্ট এখানে সংরক্ষিত থাকবে।") }
        } else {
            items(jobs, key = { it.id }) { job ->
                SectionCard(
                    title = job.sourceFileName,
                    trailing = {
                        StatusBadge(
                            label = job.status,
                            tone = when (job.status) {
                                "COMPLETED" -> BadgeTone.SUCCESS
                                "FAILED", "CANCELLED" -> BadgeTone.ERROR
                                else -> BadgeTone.INFO
                            }
                        )
                    }
                ) {
                    Text(
                        "পৃষ্ঠা: ${HashUtils.toBengaliDigits(job.processedPages)}/${HashUtils.toBengaliDigits(job.totalPages)} • কলাম: ${job.detectedColumns} • রেকর্ড: ${HashUtils.toBengaliDigits(job.extractedRecordsCount)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(HashUtils.formatTimestampBn(job.startedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
