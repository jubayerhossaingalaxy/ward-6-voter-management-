package com.example.ui.documents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.HashUtils
import com.example.core.database.DocumentMetadataEntity
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.studio.OrientationOption
import com.example.ui.studio.PageSizeOption

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentGeneratorScreen(
    recordCount: Int,
    documents: List<DocumentMetadataEntity>,
    isGenerating: Boolean,
    statusMessage: String?,
    onGenerate: (title: String, subtitle: String, footer: String, perPage: Int) -> Unit,
    onGenerateWithOptions: ((title: String, subtitle: String, footer: String, perPage: Int, pageSize: String, orientation: String, customW: Int, customH: Int) -> Unit)? = null,
    onPrint: (DocumentMetadataEntity) -> Unit,
    onShare: (DocumentMetadataEntity) -> Unit,
    onOpenUniversalPrintHub: () -> Unit = {},
    onOpenDesignStudio: () -> Unit = {},
    onOpenCandidateProfiles: () -> Unit = {}
) {
    var title by remember { mutableStateOf("৬ নং ওয়ার্ড প্রশাসনিক রেকর্ড তালিকা") }
    var subtitle by remember { mutableStateOf("নিরপেক্ষ স্থানীয় সংকলন — নির্মাতা: মোঃ শাকিল") }
    var footer by remember { mutableStateOf("স্থানীয়ভাবে তৈরি PDF রিপোর্ট • কোনো প্রচারণামূলক সামগ্রী নয়") }
    var perPage by remember { mutableFloatStateOf(8f) }
    var pageSize by remember { mutableStateOf(PageSizeOption.A4) }
    var orientation by remember { mutableStateOf(OrientationOption.PORTRAIT) }
    var customWidthMm by remember { mutableStateOf("210") }
    var customHeightMm by remember { mutableStateOf("297") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedButton(
                onClick = onOpenUniversalPrintHub,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("open_universal_print_hub_button")
            ) {
                Icon(Icons.Rounded.Print, contentDescription = null)
                Text(" ইউনিভার্সাল প্রিন্ট হাব (Bluetooth / USB / Wi-Fi / A4)")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onOpenDesignStudio,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_design_studio_button")
                ) {
                    Icon(Icons.Rounded.Brush, contentDescription = null)
                    Text(" ডিজাইন স্টুডিও")
                }
                OutlinedButton(
                    onClick = onOpenCandidateProfiles,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_candidate_profiles_button")
                ) {
                    Icon(Icons.Rounded.PersonOutline, contentDescription = null)
                    Text(" প্রার্থী প্রোফাইল")
                }
            }
        }
        item {
            SectionCard(title = "নিরপেক্ষ PDF ডকুমেন্ট জেনারেটর") {
                Text(
                    "বর্তমান স্থানীয় রেকর্ড সংখ্যা: ${HashUtils.toBengaliDigits(recordCount)}টি (Hind Siliguri বাংলা ফন্টসহ)।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(title, { title = it }, label = { Text("শিরোনাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(subtitle, { subtitle = it }, label = { Text("উপ-শিরোনাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(footer, { footer = it }, label = { Text("ফুটার নোট") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text("কাগজের আকার:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PageSizeOption.entries.forEach { opt ->
                        FilterChip(selected = pageSize == opt, onClick = { pageSize = opt }, label = { Text(opt.name) })
                    }
                }
                if (pageSize == PageSizeOption.CUSTOM) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customWidthMm,
                            onValueChange = { customWidthMm = it.filter(Char::isDigit).take(3) },
                            label = { Text("প্রস্থ (mm)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customHeightMm,
                            onValueChange = { customHeightMm = it.filter(Char::isDigit).take(3) },
                            label = { Text("উচ্চতা (mm)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("পৃষ্ঠার দিকনির্দেশনা:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OrientationOption.entries.forEach { opt ->
                        FilterChip(selected = orientation == opt, onClick = { orientation = opt }, label = { Text(opt.labelBn) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("প্রতি পৃষ্ঠায় রেকর্ড: ${HashUtils.toBengaliDigits(perPage.toInt())}টি", style = MaterialTheme.typography.labelMedium)
                Slider(value = perPage, onValueChange = { perPage = it }, valueRange = 2f..14f, steps = 11)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (onGenerateWithOptions != null) {
                            onGenerateWithOptions(
                                title,
                                subtitle,
                                footer,
                                perPage.toInt(),
                                pageSize.name,
                                orientation.name,
                                customWidthMm.toIntOrNull() ?: 210,
                                customHeightMm.toIntOrNull() ?: 297
                            )
                        } else {
                            onGenerate(title, subtitle, footer, perPage.toInt())
                        }
                    },
                    enabled = !isGenerating && title.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("generate_pdf_button")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null)
                    Text(if (isGenerating) " তৈরি হচ্ছে…" else " ${pageSize.name} PDF তৈরি করুন")
                }
                if (statusMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    StatusBadge(statusMessage, BadgeTone.SUCCESS)
                }
            }
        }
        if (documents.isEmpty()) {
            item { EmptyStateView("কোনো তৈরি করা PDF নেই", "উপরের বোতামে চাপ দিয়ে প্রথম নিরপেক্ষ PDF তৈরি করুন।") }
        } else {
            items(documents, key = { it.id }) { doc ->
                SectionCard(
                    title = doc.titleBn,
                    trailing = { StatusBadge("${HashUtils.toBengaliDigits(doc.pageCount)} পৃষ্ঠা", BadgeTone.INFO) }
                ) {
                    Text(
                        "${doc.fileName} • ${HashUtils.toBengaliDigits(doc.recordCount)} রেকর্ড • ${HashUtils.toBengaliDigits((doc.fileSizeBytes / 1024).toInt())} KB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("SHA-256: ${doc.sha256Checksum.take(18)}…", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { onPrint(doc) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Print, contentDescription = null)
                            Text(" প্রিন্ট")
                        }
                        OutlinedButton(onClick = { onShare(doc) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Share, contentDescription = null)
                            Text(" শেয়ার")
                        }
                    }
                }
            }
        }
    }
}
