package com.example.ui.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.HashUtils
import com.example.core.database.BackupMetadataEntity
import com.example.core.security.BackupPreview
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge

@Composable
fun BackupScreen(
    backups: List<BackupMetadataEntity>,
    isBusy: Boolean,
    statusMessage: String?,
    onCreateBackup: () -> Unit,
    onShareBackup: (BackupMetadataEntity) -> Unit,
    onOpenRestore: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "ম্যানুয়াল এনক্রিপ্টেড স্থানীয় ব্যাকআপ") {
                Text(
                    "কোনো Firebase Storage নেই। সব ব্যাকআপ Android Keystore-এ সংরক্ষিত AES-256-GCM কী দিয়ে এনক্রিপ্টেড এবং SHA-256 অখণ্ডতা চেকসহ এই ডিভাইসে তৈরি হয়।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onCreateBackup,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("create_backup_button")
                ) {
                    Icon(Icons.Rounded.Backup, contentDescription = null)
                    Text(if (isBusy) " এনক্রিপ্ট হচ্ছে…" else " এনক্রিপ্টেড ব্যাকআপ তৈরি করুন")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenRestore,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_restore_button")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null)
                    Text(" ব্যাকআপ থেকে রিস্টোর করুন")
                }
                if (statusMessage != null) {
                    Spacer(Modifier.height(10.dp))
                    StatusBadge(statusMessage, BadgeTone.SUCCESS)
                }
            }
        }
        if (backups.isEmpty()) {
            item { EmptyStateView("কোনো ব্যাকআপ ফাইল নেই", "প্রথম এনক্রিপ্টেড ব্যাকআপ তৈরি করে আপনার স্থানীয় ডেটা সুরক্ষিত করুন।") }
        } else {
            items(backups, key = { it.id }) { bak ->
                SectionCard(
                    title = bak.fileName,
                    trailing = {
                        StatusBadge(
                            label = if (bak.isSafetyBackup) "সেফটি ব্যাকআপ" else "v${bak.formatVersion}",
                            tone = if (bak.isSafetyBackup) BadgeTone.INFO else BadgeTone.SUCCESS
                        )
                    }
                ) {
                    Text(
                        "${bak.encryptionAlgo} • ${HashUtils.toBengaliDigits(bak.recordCount)} রেকর্ড • ${HashUtils.toBengaliDigits((bak.sizeBytes / 1024).toInt())} KB",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("SHA-256: ${bak.sha256Checksum.take(20)}…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(HashUtils.formatTimestampBn(bak.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { onShareBackup(bak) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Text(" স্থানীয়ভাবে শেয়ার/এক্সপোর্ট")
                    }
                }
            }
        }
    }
}

@Composable
fun RestoreScreen(
    localBackups: List<BackupMetadataEntity>,
    preview: BackupPreview?,
    statusMessage: String?,
    errorMessage: String?,
    onInspectUri: (Uri) -> Unit,
    onInspectLocal: (BackupMetadataEntity) -> Unit,
    onConfirmRestore: (BackupPreview) -> Unit
) {
    var showConfirmDialog by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onInspectUri(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "৯-ধাপের নিরাপদ রিস্টোর") {
                Text(
                    "নির্বাচন → ফাইল যাচাই → এনক্রিপশন পরীক্ষা → সংস্করণ যাচাই → প্রিভিউ → নিশ্চিতকরণ → সেফটি ব্যাকআপ → ট্রানজ্যাকশনাল রিস্টোর → অখণ্ডতা যাচাই।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { picker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("বাহ্যিক ব্যাকআপ ফাইল নির্বাচন করুন")
                }
                if (errorMessage != null) {
                    Spacer(Modifier.height(10.dp))
                    StatusBadge(errorMessage, BadgeTone.ERROR)
                }
                if (statusMessage != null) {
                    Spacer(Modifier.height(10.dp))
                    StatusBadge(statusMessage, BadgeTone.SUCCESS)
                }
            }
        }

        if (preview != null) {
            item {
                SectionCard(
                    title = "রিস্টোর প্রিভিউ (যাচাইকৃত)",
                    trailing = { StatusBadge("SHA-256 বৈধ", BadgeTone.SUCCESS, icon = Icons.Rounded.VerifiedUser) }
                ) {
                    Text("ফাইল: ${preview.fileName}", style = MaterialTheme.typography.bodySmall)
                    Text("রেকর্ড সংখ্যা: ${HashUtils.toBengaliDigits(preview.recordCount)} • এলাকা: ${HashUtils.toBengaliDigits(preview.areaCount)} • সংস্করণ: v${preview.formatVersion}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { showConfirmDialog = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("confirm_restore_button")
                    ) {
                        Text("সেফটি ব্যাকআপসহ রিস্টোর নিশ্চিত করুন")
                    }
                }
            }
        }

        if (localBackups.isNotEmpty()) {
            item { Text("সংরক্ষিত স্থানীয় ব্যাকআপ", style = MaterialTheme.typography.titleMedium) }
            items(localBackups, key = { it.id }) { bak ->
                SectionCard(title = bak.fileName) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("${HashUtils.toBengaliDigits(bak.recordCount)} রেকর্ড • ${HashUtils.formatTimestampBn(bak.createdAt)}", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { onInspectLocal(bak) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("যাচাই")
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDialog && preview != null) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("রিস্টোর নিশ্চিত করবেন?") },
            text = { Text("বর্তমান স্থানীয় ডেটার আগে একটি স্বয়ংক্রিয় সেফটি ব্যাকআপ নিয়ে ${HashUtils.toBengaliDigits(preview.recordCount)}টি রেকর্ড রিস্টোর করা হবে।") },
            confirmButton = {
                TextButton(onClick = { showConfirmDialog = false; onConfirmRestore(preview) }) {
                    Text("নিশ্চিত ও রিস্টোর")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text("বাতিল") }
            }
        )
    }
}
