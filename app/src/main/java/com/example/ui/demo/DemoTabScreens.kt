package com.example.ui.demo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.datastore.ThemeMode
import com.example.data.demo.DemoAdminInvitation
import com.example.data.demo.DemoAdminRequest
import com.example.data.demo.DemoAdminUser
import com.example.data.demo.DemoArea
import com.example.data.demo.DemoAuditEntry
import com.example.data.demo.DemoGeneratedReport
import com.example.data.demo.DemoImportJob
import com.example.data.demo.DemoPdfFixture
import com.example.data.demo.DemoRecord
import com.example.domain.model.UserRole
import com.example.ui.components.ActionTile
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmeraldHeroBanner
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MetricCard
import com.example.ui.components.SearchField
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AppIconSize
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.WardTheme

@Composable
fun DemoHomeTab(
    simulatedRole: UserRole,
    recordCount: Int,
    areaCount: Int,
    importCount: Int,
    reportCount: Int,
    canPreviewAdmin: Boolean,
    activities: List<String>,
    onSelectRole: (UserRole) -> Unit,
    onNavigateTab: (DemoTab) -> Unit
) {
    val semantic = WardTheme.semantic
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item { Spacer(Modifier.height(AppSpacing.xs)) }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserRole.entries.forEach { role ->
                    FilterChip(
                        selected = simulatedRole == role,
                        onClick = { onSelectRole(role) },
                        label = { Text(role.name, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier
                            .heightIn(min = AppSpacing.minTouchTarget)
                            .testTag("demo_role_chip_${role.name}")
                    )
                }
            }
        }
        item {
            EmeraldHeroBanner(
                title = "৬ নং ওয়ার্ড ডেমো ড্যাশবোর্ড",
                subtitle = "লগইন ও ইন্টারনেট ছাড়াই কাল্পনিক নমুনা তথ্য দিয়ে সব বৈশিষ্ট্য ঘুরে দেখুন।",
                badgeText = "DEMO MODE • ${simulatedRole.displayNameBn} (সিমুলেটেড)"
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                MetricCard(
                    title = "কাল্পনিক রেকর্ড",
                    value = "$recordCount",
                    subtitle = "ইন-মেমরি নমুনা",
                    icon = Icons.Rounded.Search,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTab(DemoTab.SEARCH) }
                )
                MetricCard(
                    title = "নমুনা এলাকা",
                    value = "$areaCount",
                    subtitle = "DEMO-N/S/E/W",
                    icon = Icons.Rounded.LocationCity,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTab(DemoTab.AREAS) }
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                MetricCard(
                    title = "PDF প্রিভিউ",
                    value = "$importCount",
                    subtitle = "সিমুলেটেড জব",
                    icon = Icons.Rounded.PictureAsPdf,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTab(DemoTab.PDF) }
                )
                MetricCard(
                    title = "নমুনা রিপোর্ট",
                    value = "$reportCount",
                    subtitle = "ফাইল তৈরি হয় না",
                    icon = Icons.Rounded.Description,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTab(DemoTab.REPORTS) }
                )
            }
        }
        item {
            ActionTile(
                title = "কাল্পনিক রেকর্ড অনুসন্ধান",
                subtitle = "নাম, পিতা/মাতা, রেফারেন্স কোড বা এলাকা দিয়ে খুঁজুন",
                icon = Icons.Rounded.Search,
                testTag = "demo_tile_search",
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = { onNavigateTab(DemoTab.SEARCH) }
            )
        }
        item {
            ActionTile(
                title = "এলাকা ব্যবস্থাপনা (ডেমো)",
                subtitle = "নমুনা এলাকা দেখুন বা মেমরিতে নতুন এলাকা যোগ করুন",
                icon = Icons.Rounded.LocationCity,
                testTag = "demo_tile_areas",
                accentColor = semantic.info,
                onClick = { onNavigateTab(DemoTab.AREAS) }
            )
        }
        item {
            ActionTile(
                title = "PDF ইমপোর্ট ও কলাম প্রিভিউ (সিমুলেটেড)",
                subtitle = "১, ২ ও ৩ কলামের কাল্পনিক PDF লেআউট পরীক্ষা করুন",
                icon = Icons.Rounded.PictureAsPdf,
                testTag = "demo_tile_pdf",
                accentColor = semantic.warning,
                onClick = { onNavigateTab(DemoTab.PDF) }
            )
        }
        item {
            ActionTile(
                title = "রিপোর্ট জেনারেটর (সিমুলেটেড)",
                subtitle = "প্রশাসনিক নমুনা রিপোর্টের পূর্বরূপ তৈরি করুন",
                icon = Icons.Rounded.Description,
                testTag = "demo_tile_reports",
                accentColor = MaterialTheme.colorScheme.secondary,
                onClick = { onNavigateTab(DemoTab.REPORTS) }
            )
        }
        item {
            ActionTile(
                title = "পরিসংখ্যান ড্যাশবোর্ড",
                subtitle = "কাল্পনিক এলাকাভিত্তিক রেকর্ডের অনুপাত দেখুন",
                icon = Icons.Rounded.BarChart,
                testTag = "demo_tile_stats",
                accentColor = semantic.success,
                onClick = { onNavigateTab(DemoTab.STATS) }
            )
        }
        if (canPreviewAdmin) {
            item {
                ActionTile(
                    title = "অ্যাডমিন প্যানেল প্রিভিউ (রিড-অনলি)",
                    subtitle = "${simulatedRole.displayNameBn} সিমুলেশনে কাল্পনিক ব্যবহারকারী ও লগ",
                    icon = Icons.Rounded.AdminPanelSettings,
                    testTag = "demo_tile_admin",
                    accentColor = semantic.error,
                    onClick = { onNavigateTab(DemoTab.ADMIN) }
                )
            }
        }
        item {
            ActionTile(
                title = "ডেমো সেটিংস ও থিম",
                subtitle = "প্রোডাকশন সেটিংস না ছুঁয়ে শুধু ডেমো থিম বদলান",
                icon = Icons.Rounded.Settings,
                testTag = "demo_tile_settings",
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = { onNavigateTab(DemoTab.SETTINGS) }
            )
        }
        item {
            SectionCard(title = "সাম্প্রতিক ডেমো কার্যক্রম") {
                activities.take(5).forEachIndexed { idx, entry ->
                    Text(
                        text = "• $entry",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (idx < minOf(activities.size, 5) - 1) {
                        Spacer(Modifier.height(AppSpacing.xs))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoSearchTab(
    records: List<DemoRecord>,
    areas: List<DemoArea>,
    searchQuery: String,
    selectedAreaId: Long?,
    selectedRecord: DemoRecord?,
    onQueryChange: (String) -> Unit,
    onAreaFilterChange: (Long?) -> Unit,
    onSelectRecord: (DemoRecord?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg)
    ) {
        Spacer(Modifier.height(AppSpacing.sm))
        SearchField(
            query = searchQuery,
            onQueryChange = onQueryChange,
            placeholder = "নাম, পিতা/মাতা, DEMO-REF বা ঠিকানা",
            testTag = "demo_search_input"
        )
        Spacer(Modifier.height(AppSpacing.sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            FilterChip(
                selected = selectedAreaId == null,
                onClick = { onAreaFilterChange(null) },
                label = { Text("সব এলাকা") },
                modifier = Modifier
                    .heightIn(min = AppSpacing.minTouchTarget)
                    .testTag("demo_filter_all")
            )
            areas.forEach { area ->
                FilterChip(
                    selected = selectedAreaId == area.id,
                    onClick = { onAreaFilterChange(area.id) },
                    label = { Text(area.nameBn) },
                    modifier = Modifier
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_filter_area_${area.areaCode}")
                )
            }
        }
        Spacer(Modifier.height(AppSpacing.xs))
        Text(
            text = "মোট ${records.size}টি কাল্পনিক নমুনা রেকর্ড",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        Spacer(Modifier.height(AppSpacing.sm))

        if (records.isEmpty()) {
            EmptyStateView(
                title = "কোনো নমুনা রেকর্ড মেলেনি",
                subtitle = "ভিন্ন নাম, পিতা/মাতার নাম বা রেফারেন্স কোড দিয়ে আবার চেষ্টা করুন।",
                icon = Icons.Rounded.Search,
                actionLabel = "ফিল্টার মুছুন",
                onAction = {
                    onQueryChange("")
                    onAreaFilterChange(null)
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm + 2.dp)
            ) {
                items(records, key = { it.id }) { rec ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("demo_record_card_${rec.referenceCode}")
                            .clickable { onSelectRecord(rec) },
                        shape = RoundedCornerShape(AppRadius.large),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.lg)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = rec.fullNameBn,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(label = rec.referenceCode, tone = BadgeTone.WARNING)
                            }
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text(
                                text = "পিতা: ${rec.fatherNameBn}  •  মাতা: ${rec.motherNameBn}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${rec.areaNameBn}  •  ${rec.householdNo}  •  ${rec.addressBn}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(AppSpacing.xl)) }
            }
        }
    }

    if (selectedRecord != null) {
        AlertDialog(
            onDismissRequest = { onSelectRecord(null) },
            title = { Text(selectedRecord.fullNameBn, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    StatusBadge(label = "কাল্পনিক নমুনা — আসল NID নয়", tone = BadgeTone.WARNING)
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text("রেফারেন্স কোড: ${selectedRecord.referenceCode}", style = MaterialTheme.typography.bodyMedium)
                    Text("পিতার নাম: ${selectedRecord.fatherNameBn}", style = MaterialTheme.typography.bodyMedium)
                    Text("মাতার নাম: ${selectedRecord.motherNameBn}", style = MaterialTheme.typography.bodyMedium)
                    Text("এলাকা: ${selectedRecord.areaNameBn}", style = MaterialTheme.typography.bodyMedium)
                    Text("হোল্ডিং: ${selectedRecord.householdNo}", style = MaterialTheme.typography.bodyMedium)
                    Text("ঠিকানা: ${selectedRecord.addressBn}", style = MaterialTheme.typography.bodyMedium)
                    Text("উৎস নমুনা ফাইল: ${selectedRecord.sourceDocumentName}", style = MaterialTheme.typography.bodySmall)
                    Text("আত্মবিশ্বাস স্কোর (সিমুলেটেড): ${(selectedRecord.confidence * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onSelectRecord(null) },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)
                ) {
                    Text("বন্ধ করুন")
                }
            }
        )
    }
}

@Composable
fun DemoAreasTab(
    areas: List<DemoArea>,
    records: List<DemoRecord>,
    onAddDemoArea: (code: String, nameBn: String, descBn: String) -> Unit,
    onSelectAreaForSearch: (Long) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item { Spacer(Modifier.height(AppSpacing.xs)) }
        item {
            SectionCard(title = "নতুন কাল্পনিক এলাকা যোগ (শুধু মেমরিতে)") {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("এলাকা কোড (যেমন: DEMO-C)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("demo_area_code_input")
                )
                Spacer(Modifier.height(AppSpacing.sm))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("এলাকার নাম (বাংলা)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("demo_area_name_input")
                )
                Spacer(Modifier.height(AppSpacing.sm))
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("বিবরণ (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(AppSpacing.md))
                Button(
                    onClick = {
                        onAddDemoArea(code, name, desc)
                        if (code.isNotBlank() && name.isNotBlank()) {
                            code = ""
                            name = ""
                            desc = ""
                        }
                    },
                    enabled = code.isNotBlank() && name.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_add_area_button")
                ) {
                    Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("ডেমো এলাকা যোগ করুন")
                }
            }
        }
        items(areas, key = { it.id }) { area ->
            val count = records.count { it.areaId == area.id }
            ActionTile(
                title = "${area.nameBn} (${area.areaCode})",
                subtitle = "${area.descriptionBn} • $count টি কাল্পনিক রেকর্ড",
                icon = Icons.Rounded.LocationCity,
                testTag = "demo_area_item_${area.areaCode}",
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = { onSelectAreaForSearch(area.id) }
            )
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoPdfTab(
    fixtures: List<DemoPdfFixture>,
    selectedFixture: DemoPdfFixture,
    importJobs: List<DemoImportJob>,
    onSelectFixture: (DemoPdfFixture) -> Unit,
    onRunSimulation: (DemoPdfFixture) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item { Spacer(Modifier.height(AppSpacing.xs)) }
        item {
            StatusBadge(
                label = "সিমুলেটেড প্রিভিউ — কোনো আসল PDF ফাইল প্রসেস করা হয়নি",
                tone = BadgeTone.WARNING,
                icon = Icons.Rounded.Info,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            SectionCard(title = "কাল্পনিক PDF ফিক্সচার নির্বাচন করুন") {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    fixtures.forEach { fx ->
                        val isSelected = fx.id == selectedFixture.id
                        OutlinedButton(
                            onClick = { onSelectFixture(fx) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppSpacing.minTouchTarget)
                                .testTag("demo_fixture_${fx.id}"),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Text(
                                text = "${fx.titleBn} • ${fx.fileName} (${fx.pageCount} পৃষ্ঠা, ${fx.sizeKb} KB)",
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Spacer(Modifier.height(AppSpacing.xs))
                    Button(
                        onClick = { onRunSimulation(selectedFixture) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = AppSpacing.minTouchTarget)
                            .testTag("demo_run_pdf_sim_button")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                        Spacer(Modifier.width(AppSpacing.sm))
                        Text("সিমুলেটেড প্রিভিউ ও ইমপোর্ট চালান")
                    }
                }
            }
        }
        item {
            SectionCard(title = "প্রিভিউ: ${selectedFixture.layoutLabelBn}") {
                Text(
                    text = selectedFixture.noteBn,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(AppSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    selectedFixture.previewColumns.forEachIndexed { colIndex, colLines ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(AppRadius.medium),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(modifier = Modifier.padding(AppSpacing.sm)) {
                                Text(
                                    text = "কলাম ${colIndex + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(AppSpacing.xs))
                                colLines.forEach { line ->
                                    Text(text = line, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            SectionCard(title = "সিমুলেটেড ইমপোর্ট ইতিহাস (${importJobs.size})") {
                importJobs.forEachIndexed { idx, job ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(job.fileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${job.layoutLabelBn} • ${job.pageCount} পৃষ্ঠা • ${job.simulatedRecordCount}টি নমুনা লাইন",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StatusBadge(label = job.statusBn, tone = BadgeTone.INFO)
                    }
                    if (idx < importJobs.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.sm))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoReportsTab(
    recordCount: Int,
    reports: List<DemoGeneratedReport>,
    onGenerateReport: (title: String, subtitle: String, perPage: Int) -> Unit
) {
    var title by remember { mutableStateOf("৬ নং ওয়ার্ড কাল্পনিক সংকলন") }
    var subtitle by remember { mutableStateOf("সিমুলেটেড প্রশাসনিক রিপোর্ট প্রিভিউ") }
    var perPage by remember { mutableIntStateOf(6) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item { Spacer(Modifier.height(AppSpacing.xs)) }
        item {
            StatusBadge(
                label = "সিমুলেটেড রিপোর্ট — কোনো আসল ফাইল ডিভাইসে বা ক্লাউডে সংরক্ষিত হয় না",
                tone = BadgeTone.WARNING,
                icon = Icons.Rounded.Info,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            SectionCard(title = "নমুনা প্রশাসনিক রিপোর্ট তৈরি (ডেমো)") {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("রিপোর্টের শিরোনাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("demo_report_title_input")
                )
                Spacer(Modifier.height(AppSpacing.sm))
                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = { Text("উপ-শিরোনাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(AppSpacing.sm))
                Text(
                    "প্রতি পৃষ্ঠায় কাল্পনিক রেকর্ড: $perPage (মোট রেকর্ড: $recordCount)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    listOf(4, 6, 10).forEach { count ->
                        FilterChip(
                            selected = perPage == count,
                            onClick = { perPage = count },
                            label = { Text("$count") },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)
                        )
                    }
                }
                Spacer(Modifier.height(AppSpacing.md))
                Button(
                    onClick = { onGenerateReport(title, subtitle, perPage) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_generate_report_button")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("নমুনা রিপোর্ট জেনারেট করুন (সিমুলেটেড)")
                }
            }
        }
        if (reports.isEmpty()) {
            item {
                EmptyStateView(
                    title = "এখনো কোনো ডেমো রিপোর্ট তৈরি হয়নি",
                    subtitle = "উপরের বাটনে ট্যাপ করে একটি সিমুলেটেড প্রশাসনিক রিপোর্ট দেখুন।",
                    icon = Icons.Rounded.Description
                )
            }
        } else {
            items(reports, key = { it.id }) { rep ->
                SectionCard(title = rep.titleBn) {
                    Text(rep.subtitleBn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(
                        "মোট ${rep.recordCount}টি কাল্পনিক রেকর্ড • আনুমানিক ${rep.pageCount} পৃষ্ঠা",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(AppSpacing.xs))
                    StatusBadge(label = rep.summaryBn, tone = BadgeTone.INFO)
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoStatsTab(
    areas: List<DemoArea>,
    records: List<DemoRecord>,
    importCount: Int,
    reportCount: Int
) {
    val total = records.size.coerceAtLeast(1)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item { Spacer(Modifier.height(AppSpacing.xs)) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                MetricCard(
                    title = "মোট নমুনা রেকর্ড",
                    value = "${records.size}",
                    subtitle = "কাল্পনিক ডেটা",
                    icon = Icons.Rounded.BarChart,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "এলাকা / PDF / রিপোর্ট",
                    value = "${areas.size}/$importCount/$reportCount",
                    subtitle = "শুধু মেমরিতে",
                    icon = Icons.Rounded.Description,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            SectionCard(title = "এলাকাভিত্তিক কাল্পনিক বিতরণ") {
                areas.forEach { area ->
                    val count = records.count { it.areaId == area.id }
                    val ratio = count.toFloat() / total.toFloat()
                    Column(modifier = Modifier.padding(vertical = AppSpacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${area.nameBn} (${area.areaCode})", style = MaterialTheme.typography.bodyMedium)
                            Text("$count (${(ratio * 100).toInt()}%)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(AppSpacing.xs))
                        LinearProgressIndicator(
                            progress = { ratio.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoAdminPreviewTab(
    simulatedRole: UserRole,
    users: List<DemoAdminUser>,
    invitations: List<DemoAdminInvitation>,
    requests: List<DemoAdminRequest>,
    auditLogs: List<DemoAuditEntry>,
    onBlockedAction: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item { Spacer(Modifier.height(AppSpacing.xs)) }
        item {
            StatusBadge(
                label = "রিড-অনলি অ্যাডমিন প্রিভিউ (${simulatedRole.displayNameBn}) — প্রকৃত Firebase ডেটা নয়",
                tone = BadgeTone.ERROR,
                icon = Icons.Rounded.Lock,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            SectionCard(title = "কাল্পনিক ব্যবহারকারী তালিকা (${users.size})") {
                users.forEachIndexed { idx, user ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusBadge(label = user.role.displayNameBn, tone = BadgeTone.NEUTRAL)
                    }
                    if (idx < users.lastIndex) HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.sm))
                }
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("আসল ব্যবহারকারীর রোল/স্ট্যাটাস পরিবর্তন") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_blocked_role_change_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("রোল পরিবর্তন করুন (ডেমোতে বন্ধ)")
                }
            }
        }
        item {
            SectionCard(title = "নমুনা আমন্ত্রণ কোড ও আবেদন") {
                invitations.forEach { inv ->
                    Text(
                        text = "• ${inv.invitedEmail} (${inv.assignedRole.displayNameBn}) — ${inv.codeHashPreview} [${inv.status.displayNameBn}]",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(AppSpacing.sm))
                requests.forEach { req ->
                    Text(
                        text = "• আবেদন: ${req.displayName} (${req.requestedRole.displayNameBn}) [${req.status.displayNameBn}]",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("আসল নিবন্ধন অনুমোদন বা আমন্ত্রণ বাতিল") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_blocked_approve_button")
                ) {
                    Text("আবেদন অনুমোদন (ডেমোতে বন্ধ)")
                }
            }
        }
        item {
            SectionCard(title = "সিমুলেটেড অডিট লগ") {
                auditLogs.forEach { entry ->
                    Text("• [${entry.action}] ${entry.summaryBn}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoSettingsTab(
    demoThemeMode: ThemeMode,
    simulatedRole: UserRole,
    onThemeChange: (ThemeMode) -> Unit,
    onRoleChange: (UserRole) -> Unit,
    onBlockedAction: (String) -> Unit,
    onResetDemo: () -> Unit,
    onExitDemo: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item { Spacer(Modifier.height(AppSpacing.xs)) }
        item {
            SectionCard(title = "ডেমো থিম (প্রোডাকশন সেটিংস অপরিবর্তিত)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "এই থিম পরিবর্তন শুধু ডেমো সেশনে কার্যকর।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(AppSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = demoThemeMode == mode,
                            onClick = { onThemeChange(mode) },
                            label = { Text(mode.labelBn) },
                            modifier = Modifier
                                .heightIn(min = AppSpacing.minTouchTarget)
                                .testTag("demo_theme_chip_${mode.name}")
                        )
                    }
                }
            }
        }
        item {
            SectionCard(title = "ভূমিকা সিমুলেশন (কোনো আসল অধিকার নেই)") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    UserRole.entries.forEach { role ->
                        FilterChip(
                            selected = simulatedRole == role,
                            onClick = { onRoleChange(role) },
                            label = { Text(role.name) },
                            modifier = Modifier
                                .heightIn(min = AppSpacing.minTouchTarget)
                                .testTag("demo_settings_role_${role.name}")
                        )
                    }
                }
            }
        }
        item {
            SectionCard(title = "নিরাপত্তা ও বিচ্ছিন্নতা নিশ্চয়তা") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = WardTheme.semantic.success)
                    Text(
                        "ডেমো মোড প্রোডাকশন Room ডেটাবেস, Firebase Auth, Firestore বা আসল ব্যক্তিগত তথ্যে প্রবেশ করে না।",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("আসল ব্যক্তিগত তথ্য এক্সপোর্ট বা ব্যাকআপ") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("প্রোডাকশন ডেটা এক্সপোর্ট (ডেমোতে নিষিদ্ধ)")
                }
            }
        }
        item {
            SectionCard(title = "সেশন নিয়ন্ত্রণ") {
                OutlinedButton(
                    onClick = onResetDemo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_settings_reset_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("ডেমো সেশন রিসেট করুন")
                }
                Spacer(Modifier.height(AppSpacing.sm))
                Button(
                    onClick = onExitDemo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_settings_exit_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("ডেমো থেকে বের হয়ে লগইনে ফিরুন")
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}
