package com.example.ui.records

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.common.HashUtils
import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.SearchHistoryEntity
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MetricCard
import com.example.ui.components.SearchField
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge

enum class SearchFieldOption(val code: String, val labelBn: String) {
    ALL("ALL", "সব"),
    NAME("NAME", "নাম"),
    FATHER("FATHER", "পিতার নাম"),
    MOTHER("MOTHER", "মাতার নাম"),
    ADDRESS("ADDRESS", "ঠিকানা"),
    AREA("AREA", "এলাকা"),
    REFERENCE("REFERENCE", "রেফারেন্স")
}

enum class GenderFilterOption(val code: String, val labelBn: String) {
    ALL("ALL", "সব"),
    MALE("MALE", "পুরুষ"),
    FEMALE("FEMALE", "মহিলা")
}

enum class SortOrderOption(val code: String, val labelBn: String) {
    SERIAL_ASC("SERIAL_ASC", "ক্রমিক ↑"),
    SERIAL_DESC("SERIAL_DESC", "ক্রমিক ↓"),
    NAME_ASC("NAME_ASC", "নাম (ক-হ)"),
    AREA_ASC("AREA_ASC", "এলাকা"),
    NEWEST("NEWEST", "নতুনতম")
}

private fun genderLabelBn(code: String): String = when (code) {
    "MALE" -> "পুরুষ"
    "FEMALE" -> "মহিলা"
    "OTHER" -> "অন্যান্য"
    else -> "অনির্ধারিত"
}

private fun verificationLabelBn(code: String): String = when (code) {
    "VERIFIED" -> "যাচাইকৃত"
    "UNVERIFIED" -> "অযাচাইকৃত"
    else -> "পর্যালোচনাধীন"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordSearchScreen(
    records: List<AuthorizedRecordEntity>,
    totalMatchingCount: Int = records.size,
    areas: List<AreaConfigurationEntity>,
    searchQuery: String,
    searchField: String = "ALL",
    selectedAreaId: Long?,
    genderFilter: String = "ALL",
    sortOrder: String = "SERIAL_ASC",
    searchHistory: List<SearchHistoryEntity> = emptyList(),
    maskedDisplay: Boolean,
    canCreate: Boolean,
    canImportPdf: Boolean = false,
    onQueryChange: (String) -> Unit,
    onSearchFieldChange: (String) -> Unit = {},
    onAreaFilterChange: (Long?) -> Unit,
    onGenderFilterChange: (String) -> Unit = {},
    onSortOrderChange: (String) -> Unit = {},
    onSaveSearchHistory: () -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    onResetFilters: () -> Unit = { onQueryChange(""); onAreaFilterChange(null); onGenderFilterChange("ALL"); onSearchFieldChange("ALL") },
    onLoadMore: () -> Unit = {},
    onOpenRecord: (Long) -> Unit,
    onOpenManagement: () -> Unit,
    onOpenPdfImport: () -> Unit = {}
) {
    val hasActiveFilter = searchQuery.isNotBlank() || selectedAreaId != null || genderFilter != "ALL" || searchField != "ALL"
    val hasMore = records.size < totalMatchingCount

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SearchField(
                    query = searchQuery,
                    onQueryChange = onQueryChange,
                    placeholder = stringResource(R.string.pdf_search_placeholder),
                    testTag = "record_search_input",
                    modifier = Modifier.weight(1f)
                )
                if (searchQuery.isNotBlank()) {
                    OutlinedButton(
                        onClick = onSaveSearchHistory,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("সংরক্ষণ") }
                }
            }
        }
        // Field selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("অনুসন্ধানের ক্ষেত্র:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SearchFieldOption.entries.forEach { opt ->
                        FilterChip(
                            selected = searchField == opt.code,
                            onClick = { onSearchFieldChange(opt.code) },
                            label = { Text(opt.labelBn) }
                        )
                    }
                }
            }
        }
        // Area selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("এলাকা (৬ নং ওয়ার্ড):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedAreaId == null,
                        onClick = { onAreaFilterChange(null) },
                        label = { Text("সব এলাকা") }
                    )
                    areas.filterNot { it.isMainArea }.forEach { area ->
                        FilterChip(
                            selected = selectedAreaId == area.id,
                            onClick = { onAreaFilterChange(area.id) },
                            label = { Text("${area.nameBn} (${HashUtils.toBengaliDigits(area.recordCountCached)})") }
                        )
                    }
                }
            }
        }
        // Gender + Sort row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GenderFilterOption.entries.forEach { g ->
                        FilterChip(
                            selected = genderFilter == g.code,
                            onClick = { onGenderFilterChange(g.code) },
                            label = { Text(g.labelBn) }
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SortOrderOption.entries.forEach { s ->
                        FilterChip(
                            selected = sortOrder == s.code,
                            onClick = { onSortOrderChange(s.code) },
                            label = { Text(s.labelBn) }
                        )
                    }
                }
            }
        }
        // Recent search history
        if (searchHistory.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("সাম্প্রতিক অনুসন্ধান:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = onClearSearchHistory, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.ClearAll, contentDescription = null)
                            Text(" মুছুন")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        searchHistory.take(6).forEach { h ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    onSearchFieldChange(h.searchField)
                                    onGenderFilterChange(h.genderFilter)
                                    onQueryChange(h.queryText)
                                },
                                label = { Text(h.queryText) }
                            )
                        }
                    }
                }
            }
        }
        // Counts + Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(
                    label = "মোট ${HashUtils.toBengaliDigits(totalMatchingCount)}টি রেকর্ড",
                    tone = BadgeTone.INFO
                )
                Row {
                    if (hasActiveFilter) {
                        TextButton(onClick = onResetFilters, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Text(" রিসেট")
                        }
                    }
                    if (canCreate) {
                        TextButton(onClick = onOpenManagement, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Text(" রেকর্ড যোগ")
                        }
                    }
                }
            }
        }
        if (records.isEmpty()) {
            item {
                if (hasActiveFilter) {
                    EmptyStateView(
                        title = "কোনো রেকর্ড পাওয়া যায়নি",
                        subtitle = "ভিন্ন কিওয়ার্ড দিয়ে অনুসন্ধান করুন বা ফিল্টার রিসেট করুন।",
                        actionLabel = "ফিল্টার পরিষ্কার করুন",
                        onAction = onResetFilters
                    )
                } else {
                    SectionCard(title = "প্রোডাকশন ডেটাবেস বর্তমানে খালি") {
                        Text(
                            "নিরাপত্তা ও স্বচ্ছতার কারণে প্রোডাকশন মোডে কোনো নকল বা ডেমো রেকর্ড রাখা হয়নি। অনুগ্রহ করে অনুমোদিত তথ্য ম্যানুয়ালি যোগ করুন অথবা PDF ইমপোর্ট অংশ ব্যবহার করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (canCreate) {
                                Button(onClick = onOpenManagement, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Text(" রেকর্ড যোগ")
                                }
                            }
                            if (canImportPdf) {
                                OutlinedButton(onClick = onOpenPdfImport, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                    Text(" PDF ইমপোর্ট")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // serialCode is unique (Room unique index); combining it with the row id keeps keys
            // distinct even for not-yet-saved records that share the default id 0 (A11Y-05 test).
            items(records, key = { "${it.id}:${it.serialCode}" }) { rec ->
                SectionCard(
                    title = rec.fullNameBn,
                    modifier = Modifier
                        .testTag("record_card_${rec.serialCode}")
                        .clickable { onOpenRecord(rec.id) },
                    trailing = {
                        StatusBadge(
                            label = if (rec.isSynthetic) "ডেমো" else verificationLabelBn(rec.verificationStatus),
                            tone = when {
                                rec.isSynthetic -> BadgeTone.WARNING
                                rec.verificationStatus == "VERIFIED" -> BadgeTone.SUCCESS
                                else -> BadgeTone.INFO
                            }
                        )
                    }
                ) {
                    val fatherLabel = rec.fatherNameBn.ifBlank { rec.guardianNameBn }
                    Text(
                        text = "ক্রমিক: ${rec.serialCode}  •  পিতা: $fatherLabel  •  ${genderLabelBn(rec.gender)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    if (rec.motherNameBn.isNotBlank()) {
                        Text("মাতা: ${rec.motherNameBn}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(3.dp))
                    val refText = if (maskedDisplay) {
                        rec.referenceMasked
                    } else {
                        "শেষ ৪: ${rec.referenceMasked.filter(Char::isDigit).takeLast(4).ifBlank { "****" }}"
                    }
                    Text(
                        text = "এলাকা: ${rec.areaNameBn}  •  হোল্ডিং: ${rec.householdNo}  •  রেফ: $refText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (hasMore) {
                item {
                    OutlinedButton(
                        onClick = onLoadMore,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("load_more_records_button")
                    ) {
                        Text("আরও দেখুন (${HashUtils.toBengaliDigits(records.size)} / ${HashUtils.toBengaliDigits(totalMatchingCount)})")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun RecordDetailsScreen(
    record: AuthorizedRecordEntity?,
    canEdit: Boolean,
    canDelete: Boolean,
    canGenerateDocs: Boolean = true,
    onEdit: () -> Unit,
    onDelete: (AuthorizedRecordEntity) -> Unit,
    onGenerateNeutralSlip: (AuthorizedRecordEntity) -> Unit = {},
    onBack: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    if (record == null) {
        EmptyStateView("রেকর্ড পাওয়া যায়নি", "রেকর্ডটি মুছে ফেলা হয়ে থাকতে পারে।", actionLabel = "ফিরে যান", onAction = onBack)
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = record.fullNameBn,
                trailing = {
                    StatusBadge(
                        label = if (record.isSynthetic) "সিন্থেটিক ডেমো" else verificationLabelBn(record.verificationStatus),
                        tone = if (record.isSynthetic) BadgeTone.WARNING else BadgeTone.SUCCESS
                    )
                }
            ) {
                DetailRow("ক্রমিক নম্বর", record.serialCode)
                DetailRow("লিঙ্গ", genderLabelBn(record.gender))
                DetailRow("পিতার নাম / অভিভাবক", record.fatherNameBn.ifBlank { record.guardianNameBn })
                DetailRow("মাতার নাম", record.motherNameBn.ifBlank { "অনির্ধারিত" })
                DetailRow("ওয়ার্ড", record.wardNumber)
                DetailRow("এলাকা / পাড়া", record.areaNameBn)
                DetailRow("ঠিকানা", record.addressBn.ifBlank { record.householdNo })
                DetailRow("বাড়ি / হোল্ডিং", record.householdNo)
                DetailRow("ভোটকেন্দ্র", record.pollingCentreName.ifBlank { "অনির্ধারিত" })
                DetailRow("মাস্কড রেফারেন্স", record.referenceMasked)
                DetailRow("তথ্যের উৎস", if (record.dataSource == "PDF_IMPORT") "PDF ইমপোর্ট" else "ম্যানুয়াল এন্ট্রি")
                DetailRow("উৎস নথি", "${record.sourceDocumentName} (পৃষ্ঠা ${HashUtils.toBengaliDigits(record.sourcePage)})")
                if (record.importDate > 0L) {
                    DetailRow("ইমপোর্ট তারিখ", HashUtils.formatTimestampBn(record.importDate))
                }
                DetailRow("তথ্য আত্মবিশ্বাস", "${HashUtils.toBengaliDigits((record.confidence * 100).toInt())}%")
                if (record.administrativeNote.isNotBlank()) {
                    DetailRow("প্রশাসনিক নোট", record.administrativeNote)
                }
            }
        }
        if (canGenerateDocs) {
            item {
                OutlinedButton(
                    onClick = { onGenerateNeutralSlip(record) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("neutral_slip_pdf_button")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null)
                    Text(" নিরপেক্ষ তথ্য স্লিপ PDF (A6)")
                }
            }
        }
        item {
            SectionCard(title = "গোপনীয়তা সুরক্ষা") {
                Text(
                    "দায়িত্বশীল ব্যবহারের নীতি অনুযায়ী ব্যক্তিগত ভোটের অবস্থা, পছন্দ বা কোনো রাজনৈতিক প্রচারণামূলক তথ্য ভোটার রেকর্ডের সাথে যুক্ত করা হয় না।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (canEdit || canDelete) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    if (canEdit) {
                        Button(onClick = onEdit, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = null)
                            Text(" সম্পাদনা")
                        }
                    }
                    if (canDelete) {
                        OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = null)
                            Text(" মুছে ফেলুন")
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("রেকর্ড মুছে ফেলবেন?") },
            text = { Text("${record.serialCode} (${record.fullNameBn}) স্থানীয় ডেটাবেস থেকে স্থায়ীভাবে মুছে যাবে।") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(record) }) { Text("মুছে ফেলুন") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("বাতিল") }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordManagementScreen(
    areas: List<AreaConfigurationEntity>,
    editingRecord: AuthorizedRecordEntity? = null,
    existingSerialCodes: Set<String> = emptySet(),
    onCancelEdit: () -> Unit = {},
    onSaveRecord: (AuthorizedRecordEntity) -> Unit,
    onAddArea: (code: String, nameBn: String, descBn: String) -> Unit
) {
    var serial by remember(editingRecord?.id) { mutableStateOf(editingRecord?.serialCode.orEmpty()) }
    var fullName by remember(editingRecord?.id) { mutableStateOf(editingRecord?.fullNameBn.orEmpty()) }
    var fatherName by remember(editingRecord?.id) { mutableStateOf(editingRecord?.fatherNameBn?.ifBlank { editingRecord.guardianNameBn }.orEmpty()) }
    var motherName by remember(editingRecord?.id) { mutableStateOf(editingRecord?.motherNameBn.orEmpty()) }
    var household by remember(editingRecord?.id) { mutableStateOf(editingRecord?.householdNo.orEmpty()) }
    var address by remember(editingRecord?.id) { mutableStateOf(editingRecord?.addressBn.orEmpty()) }
    var gender by remember(editingRecord?.id) { mutableStateOf(editingRecord?.gender ?: "UNKNOWN") }
    var pollingCentre by remember(editingRecord?.id) { mutableStateOf(editingRecord?.pollingCentreName.orEmpty()) }
    var verificationStatus by remember(editingRecord?.id) { mutableStateOf(editingRecord?.verificationStatus ?: "PENDING_REVIEW") }
    var refTail by remember(editingRecord?.id) {
        mutableStateOf(editingRecord?.referenceMasked?.filter(Char::isDigit)?.takeLast(4).orEmpty())
    }
    var note by remember(editingRecord?.id) { mutableStateOf(editingRecord?.administrativeNote.orEmpty()) }
    val selectableAreas = remember(areas) { areas.filterNot { it.isMainArea }.ifEmpty { areas } }
    var selectedArea by remember(selectableAreas, editingRecord?.id) {
        mutableStateOf(
            if (editingRecord != null) selectableAreas.firstOrNull { it.id == editingRecord.areaId } ?: selectableAreas.firstOrNull()
            else selectableAreas.firstOrNull()
        )
    }

    var newAreaCode by remember { mutableStateOf("") }
    var newAreaName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    val isEditing = editingRecord != null
    val isDuplicateSerial = !isEditing && serial.isNotBlank() && existingSerialCodes.contains(serial.trim())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(
                title = if (editingRecord != null) "রেকর্ড সম্পাদনা (${editingRecord.serialCode})" else "নতুন অনুমোদিত রেকর্ড যোগ করুন",
                trailing = if (isEditing) {
                    {
                        TextButton(onClick = onCancelEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("বাতিল")
                        }
                    }
                } else null
            ) {
                OutlinedTextField(
                    value = serial,
                    onValueChange = { serial = it.uppercase() },
                    label = { Text("ক্রমিক নম্বর (যেমন: W6-0001) *") },
                    isError = isDuplicateSerial,
                    supportingText = if (isDuplicateSerial) {
                        { Text("সতর্কতা: এই ক্রমিক নম্বরটি ইতিমধ্যে বিদ্যমান (ডুপ্লিকেট)।") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("record_serial_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(fullName, { fullName = it }, label = { Text("পূর্ণ নাম (বাংলা) *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("record_name_input"))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(fatherName, { fatherName = it }, label = { Text("পিতার নাম / অভিভাবক") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(motherName, { motherName = it }, label = { Text("মাতার নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("লিঙ্গ:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("MALE" to "পুরুষ", "FEMALE" to "মহিলা", "OTHER" to "অন্যান্য", "UNKNOWN" to "অনির্ধারিত").forEach { (code, label) ->
                        FilterChip(
                            selected = gender == code,
                            onClick = { gender = code },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(household, { household = it }, label = { Text("বাড়ি / হোল্ডিং নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(address, { address = it }, label = { Text("ঠিকানা (বাংলা)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(pollingCentre, { pollingCentre = it }, label = { Text("ভোটকেন্দ্রের নাম (ঐচ্ছিক)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(refTail, { refTail = it.filter(Char::isDigit).take(4) }, label = { Text("রেফারেন্স শেষ ৪ সংখ্যা (মাস্কড সংরক্ষিত)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("এলাকা নির্বাচন:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    selectableAreas.forEach { area ->
                        FilterChip(
                            selected = selectedArea?.id == area.id,
                            onClick = { selectedArea = area },
                            label = { Text(area.nameBn) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("যাচাই অবস্থা:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("VERIFIED" to "যাচাইকৃত", "PENDING_REVIEW" to "পর্যালোচনাধীন", "UNVERIFIED" to "অযাচাইকৃত").forEach { (code, label) ->
                        FilterChip(
                            selected = verificationStatus == code,
                            onClick = { verificationStatus = code },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(note, { note = it }, label = { Text("নিরপেক্ষ প্রশাসনিক নোট (ঐচ্ছিক)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val area = selectedArea ?: return@Button
                        val maskedRef = if (refTail.isNotBlank()) {
                            HashUtils.maskIdentifier(refTail)
                        } else {
                            editingRecord?.referenceMasked ?: HashUtils.maskIdentifier("0000")
                        }
                        onSaveRecord(
                            AuthorizedRecordEntity(
                                id = editingRecord?.id ?: 0L,
                                serialCode = serial.trim(),
                                fullNameBn = fullName.trim(),
                                guardianNameBn = fatherName.trim().ifBlank { "অনির্ধারিত" },
                                fatherNameBn = fatherName.trim(),
                                motherNameBn = motherName.trim(),
                                addressBn = address.trim().ifBlank { household.trim() },
                                wardNumber = "৬ নং ওয়ার্ড",
                                gender = gender,
                                pollingCentreName = pollingCentre.trim(),
                                verificationStatus = verificationStatus,
                                dataSource = editingRecord?.dataSource ?: "MANUAL_ENTRY",
                                importDate = editingRecord?.importDate ?: 0L,
                                areaId = area.id,
                                areaNameBn = area.nameBn,
                                householdNo = household.trim().ifBlank { "অনির্ধারিত" },
                                referenceMasked = maskedRef,
                                administrativeNote = note.trim(),
                                sourceDocumentName = editingRecord?.sourceDocumentName ?: "ম্যানুয়াল এন্ট্রি",
                                sourcePage = editingRecord?.sourcePage ?: 1,
                                confidence = editingRecord?.confidence ?: 1.0f,
                                isSynthetic = false,
                                createdByUid = editingRecord?.createdByUid ?: "local",
                                createdAt = editingRecord?.createdAt ?: System.currentTimeMillis()
                            )
                        )
                        message = if (isEditing) {
                            "রেকর্ড হালনাগাদ করা হয়েছে: ${serial.trim()}"
                        } else {
                            "রেকর্ড সংরক্ষণের জন্য পাঠানো হয়েছে: ${serial.trim()}"
                        }
                        if (!isEditing) {
                            serial = ""; fullName = ""; fatherName = ""; motherName = ""; household = ""; address = ""; pollingCentre = ""; refTail = ""; note = ""
                        }
                    },
                    enabled = serial.isNotBlank() && fullName.isNotBlank() && selectedArea != null && !isDuplicateSerial,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_record_button")
                ) {
                    Text(if (isEditing) "পরিবর্তন সংরক্ষণ করুন" else "স্থানীয় ডেটাবেসে সংরক্ষণ করুন")
                }
                if (message != null) {
                    Spacer(Modifier.height(8.dp))
                    StatusBadge(message.orEmpty(), BadgeTone.SUCCESS)
                }
            }
        }
        item {
            SectionCard(title = "নতুন উপ-এলাকা যোগ") {
                OutlinedTextField(newAreaCode, { newAreaCode = it.uppercase() }, label = { Text("এলাকা কোড (যেমন: W6-NEW)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(newAreaName, { newAreaName = it }, label = { Text("এলাকার নাম (বাংলা)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        onAddArea(newAreaCode, newAreaName, "৬ নং ওয়ার্ড")
                        newAreaCode = ""; newAreaName = ""
                    },
                    enabled = newAreaCode.isNotBlank() && newAreaName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("এলাকা সংরক্ষণ করুন")
                }
            }
        }
    }
}

@Composable
fun StatisticsDashboardScreen(
    records: List<AuthorizedRecordEntity>,
    areas: List<AreaConfigurationEntity>,
    documentsCount: Int,
    importsCount: Int
) {
    val total = records.size.coerceAtLeast(1)
    val maleCount = records.count { it.gender == "MALE" }
    val femaleCount = records.count { it.gender == "FEMALE" }
    val verifiedCount = records.count { it.verificationStatus == "VERIFIED" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("মোট রেকর্ড", HashUtils.toBengaliDigits(records.size), "Room SQLite", Icons.Rounded.Storage, Modifier.weight(1f))
                MetricCard("যাচাইকৃত", HashUtils.toBengaliDigits(verifiedCount), "মোটের মধ্যে", Icons.Rounded.BarChart, Modifier.weight(1f))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("পুরুষ", HashUtils.toBengaliDigits(maleCount), "মহিলা: ${HashUtils.toBengaliDigits(femaleCount)}", Icons.Rounded.LocationCity, Modifier.weight(1f))
                MetricCard("তৈরিকৃত নথি", HashUtils.toBengaliDigits(documentsCount), "ইমপোর্ট: ${HashUtils.toBengaliDigits(importsCount)}", Icons.Rounded.BarChart, Modifier.weight(1f))
            }
        }
        item {
            SectionCard(title = "এলাকাভিত্তিক রেকর্ড বন্টন (৬ নং ওয়ার্ড)") {
                areas.filterNot { it.isMainArea }.forEach { area ->
                    val areaRecords = records.filter { it.areaId == area.id }
                    val count = areaRecords.size
                    val aMale = areaRecords.count { it.gender == "MALE" }
                    val aFemale = areaRecords.count { it.gender == "FEMALE" }
                    val fraction = count.toFloat() / total.toFloat()
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(area.nameBn, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "${HashUtils.toBengaliDigits(count)}টি (পুরুষ ${HashUtils.toBengaliDigits(aMale)}, মহিলা ${HashUtils.toBengaliDigits(aFemale)})",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                    }
                }
            }
        }
        item {
            SectionCard(title = "তথ্যের প্রকৃতি") {
                val syntheticCount = records.count { it.isSynthetic }
                Text(
                    "বাস্তব রেকর্ড: ${HashUtils.toBengaliDigits(records.size - syntheticCount)}টি  •  সিন্থেটিক: ${HashUtils.toBengaliDigits(syntheticCount)}টি",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
