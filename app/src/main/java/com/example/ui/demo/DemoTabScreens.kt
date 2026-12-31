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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.HashUtils
import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.DocumentMetadataEntity
import com.example.core.database.ImportJobEntity
import com.example.data.demo.DemoActivityItem
import com.example.data.demo.DemoDataSource
import com.example.data.demo.DemoRealStats
import com.example.data.demo.DemoRecordSummary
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
    documentCount: Int,
    templateCount: Int,
    backupCount: Int,
    printerCount: Int,
    candidateCount: Int,
    canPreviewAdmin: Boolean,
    isRealDbConnected: Boolean,
    sessionNotes: List<String>,
    recentActivityMeta: List<DemoActivityItem>,
    onSelectRole: (UserRole) -> Unit,
    onNavigateTab: (DemoTab) -> Unit
) {
    val semantic = WardTheme.semantic
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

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
                subtitle = if (isRealDbConnected) {
                    "প্রকৃত স্থানীয় Room ডেটাবেস (${DemoDataSource.REAL_DB_NAME}) রিড-অনলি সংযুক্ত — কোনো ভুয়া ডেটা নেই।"
                } else {
                    "রিড-অনলি UI প্রিভিউ — কোনো ভুয়া বা কাল্পনিক রেকর্ড তৈরি হয় না।"
                },
                badgeText = "DEMO • ${simulatedRole.displayNameBn} (রিড-অনলি)"
            )
        }
        item {
            StatusBadge(
                label = DemoDataSource.PRIVACY_MASK_NOTICE,
                tone = BadgeTone.INFO,
                icon = Icons.Rounded.Lock,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                MetricCard(
                    title = "বাস্তব রেকর্ড",
                    value = HashUtils.toBengaliDigits(recordCount),
                    subtitle = "Room DB (সুরক্ষিত)",
                    icon = Icons.Rounded.Search,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTab(DemoTab.SEARCH) }
                )
                MetricCard(
                    title = "এলাকা কাঠামো",
                    value = HashUtils.toBengaliDigits(areaCount),
                    subtitle = "৬ নং ওয়ার্ড",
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
                    title = "PDF / ডকুমেন্ট",
                    value = "${HashUtils.toBengaliDigits(importCount)} / ${HashUtils.toBengaliDigits(documentCount)}",
                    subtitle = "ইমপোর্ট ও তৈরি নথি",
                    icon = Icons.Rounded.PictureAsPdf,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTab(DemoTab.PDF) }
                )
                MetricCard(
                    title = "ব্যাকআপ / প্রিন্টার",
                    value = "${HashUtils.toBengaliDigits(backupCount)} / ${HashUtils.toBengaliDigits(printerCount)}",
                    subtitle = "সংরক্ষিত মেটাডেটা",
                    icon = Icons.Rounded.Backup,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTab(DemoTab.BACKUP) }
                )
            }
        }
        item {
            ActionTile("রেকর্ড অনুসন্ধান (মাস্ককৃত)", "বাস্তব Room DB সংখ্যা ও সুরক্ষিত ফিল্টার প্রিভিউ", Icons.Rounded.Search, "demo_tile_search", accentColor = primary) { onNavigateTab(DemoTab.SEARCH) }
        }
        item {
            ActionTile("এলাকা ব্যবস্থাপনা", "৬ নং ওয়ার্ড, পদুঘর, উলাক ও বাড়ীখালী বাস্তব সংখ্যা", Icons.Rounded.LocationCity, "demo_tile_areas", accentColor = semantic.info) { onNavigateTab(DemoTab.AREAS) }
        }
        item {
            ActionTile("PDF ইমপোর্ট ও OCR ইতিহাস", "বাস্তব PDF ইমপোর্ট জব (${HashUtils.toBengaliDigits(importCount)}টি)", Icons.Rounded.PictureAsPdf, "demo_tile_pdf", accentColor = semantic.warning) { onNavigateTab(DemoTab.PDF) }
        }
        item {
            ActionTile("ডকুমেন্ট জেনারেটর ও রিপোর্ট", "তৈরিকৃত বাস্তব নথি মেটাডেটা (${HashUtils.toBengaliDigits(documentCount)}টি)", Icons.Rounded.Description, "demo_tile_reports", accentColor = secondary) { onNavigateTab(DemoTab.REPORTS) }
        }
        item {
            ActionTile("কাস্টম ডিজাইন স্টুডিও", "সংরক্ষিত বাস্তব টেমপ্লেট (${HashUtils.toBengaliDigits(templateCount)}টি)", Icons.Rounded.Brush, "demo_tile_studio", accentColor = primary) { onNavigateTab(DemoTab.DESIGN_STUDIO) }
        }
        item {
            ActionTile("প্রার্থী তথ্য প্রোফাইল", "পৃথক পাবলিক প্রোফাইল (${HashUtils.toBengaliDigits(candidateCount)}টি)", Icons.Rounded.PersonOutline, "demo_tile_candidates", accentColor = secondary) { onNavigateTab(DemoTab.CANDIDATES) }
        }
        item {
            ActionTile("ইউনিভার্সাল প্রিন্ট হাব", "সংরক্ষিত প্রিন্টার ও প্রিন্ট ইতিহাস প্রিভিউ", Icons.Rounded.Print, "demo_tile_print", accentColor = semantic.info) { onNavigateTab(DemoTab.PRINT_HUB) }
        }
        item {
            ActionTile("এনক্রিপ্টেড ব্যাকআপ ও রিস্টোর", "AES-256-GCM বাস্তব ব্যাকআপ তালিকা (${HashUtils.toBengaliDigits(backupCount)}টি)", Icons.Rounded.Backup, "demo_tile_backup", accentColor = semantic.info) { onNavigateTab(DemoTab.BACKUP) }
        }
        item {
            ActionTile("পরিসংখ্যান ড্যাশবোর্ড", "Room DB থেকে লাইভ হিসাবকৃত এলাকা ও যাচাই অনুপাত", Icons.Rounded.BarChart, "demo_tile_stats", accentColor = semantic.success) { onNavigateTab(DemoTab.STATS) }
        }
        if (canPreviewAdmin) {
            item {
                ActionTile("অ্যাডমিন ও RBAC ম্যাট্রিক্স (প্রিভিউ)", "${simulatedRole.displayNameBn} অনুমতির আসল তালিকা", Icons.Rounded.AdminPanelSettings, "demo_tile_admin", accentColor = semantic.error) { onNavigateTab(DemoTab.ADMIN) }
            }
        }
        item {
            ActionTile("সেটিংস, থিম ও নীতি", "লাইট/ডার্ক থিম, নিরাপত্তা ও অ্যাপ তথ্য", Icons.Rounded.Settings, "demo_tile_settings", accentColor = primary) { onNavigateTab(DemoTab.SETTINGS) }
        }
        item {
            SectionCard(title = "বাস্তব কার্যক্রম মেটাডেটা (${recentActivityMeta.size})") {
                if (recentActivityMeta.isEmpty()) {
                    Text(
                        "এখনো স্থানীয় ডেটাবেসে কোনো কার্যক্রম নথিভুক্ত নেই।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    recentActivityMeta.take(5).forEachIndexed { idx, act ->
                        Text(
                            text = "• [${act.actionType}] ${HashUtils.formatTimestampBn(act.timestamp)} (${act.status})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (idx < minOf(recentActivityMeta.size, 5) - 1) Spacer(Modifier.height(AppSpacing.xs))
                    }
                }
            }
        }
        item {
            SectionCard(title = "সেশন নোট") {
                sessionNotes.take(3).forEach { note ->
                    Text("• $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoSearchTab(
    records: List<DemoRecordSummary>,
    totalDbCount: Int,
    areas: List<AreaConfigurationEntity>,
    searchQuery: String,
    selectedAreaId: Long?,
    selectedGender: String,
    selectedRecord: DemoRecordSummary?,
    onQueryChange: (String) -> Unit,
    onAreaFilterChange: (Long?) -> Unit,
    onGenderFilterChange: (String) -> Unit,
    onSelectRecord: (DemoRecordSummary?) -> Unit,
    onBlockedAction: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg)
    ) {
        Spacer(Modifier.height(AppSpacing.sm))
        StatusBadge(
            label = DemoDataSource.PRIVACY_MASK_NOTICE,
            tone = BadgeTone.WARNING,
            icon = Icons.Rounded.Lock,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(AppSpacing.sm))
        SearchField(
            query = searchQuery,
            onQueryChange = onQueryChange,
            placeholder = "মাস্ককৃত কোড, এলাকা বা উৎস ফাইল",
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            listOf("ALL" to "সব", "MALE" to "পুরুষ", "FEMALE" to "মহিলা").forEach { (code, label) ->
                FilterChip(
                    selected = selectedGender == code,
                    onClick = { onGenderFilterChange(code) },
                    label = { Text(label) },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)
                )
            }
        }
        Spacer(Modifier.height(AppSpacing.xs))
        Text(
            text = "মোট ${HashUtils.toBengaliDigits(totalDbCount)}টি বাস্তব রেকর্ডের মধ্যে ${HashUtils.toBengaliDigits(records.size)}টি মিলছে (ব্যক্তিগত তথ্য সুরক্ষিত)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        Spacer(Modifier.height(AppSpacing.sm))

        if (totalDbCount == 0) {
            EmptyStateView(
                title = "কোনো বাস্তব রেকর্ড এখনো যুক্ত করা হয়নি",
                subtitle = "এই অ্যাপ কোনো ভুয়া বা কাল্পনিক রেকর্ড তৈরি করে না। অনুমোদিত লগইন করে PDF ইমপোর্ট বা ম্যানুয়াল এন্ট্রির মাধ্যমে প্রকৃত তথ্য যুক্ত করুন।",
                icon = Icons.Rounded.Search,
                actionLabel = "অনুমোদিত লগইন প্রয়োজন",
                onAction = { onBlockedAction("নতুন রেকর্ড যুক্ত বা PDF ইমপোর্ট") },
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        } else if (records.isEmpty()) {
            EmptyStateView(
                title = "ফিল্টারের সাথে কোনো রেকর্ড মেলেনি",
                subtitle = "ভিন্ন এলাকা, লিঙ্গ বা অনুসন্ধান শব্দ চেষ্টা করুন।",
                icon = Icons.Rounded.Search,
                actionLabel = "ফিল্টার পরিষ্কার করুন",
                onAction = {
                    onQueryChange("")
                    onAreaFilterChange(null)
                    onGenderFilterChange("ALL")
                },
                modifier = Modifier.verticalScroll(rememberScrollState())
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
                            .testTag("demo_record_card_${rec.id}")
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
                                    text = "কোড: ${rec.maskedSerial}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(label = rec.verificationLabelBn, tone = BadgeTone.INFO)
                            }
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text(
                                text = "ব্যক্তিগত নাম ও ঠিকানা: ${DemoDataSource.maskDisplayLabel(rec.maskedSerial)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${rec.areaNameBn} • ${rec.genderLabelBn} • ${rec.dataSourceLabelBn}",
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
            title = { Text("মাস্ককৃত রেকর্ড সারাংশ", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    StatusBadge(label = "ব্যক্তিগত তথ্য লুকানো (লগইন প্রয়োজন)", tone = BadgeTone.WARNING)
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text("মাস্ককৃত কোড: ${selectedRecord.maskedSerial}", style = MaterialTheme.typography.bodyMedium)
                    Text("এলাকা: ${selectedRecord.areaNameBn}", style = MaterialTheme.typography.bodyMedium)
                    Text("লিঙ্গ: ${selectedRecord.genderLabelBn}", style = MaterialTheme.typography.bodyMedium)
                    Text("যাচাই অবস্থা: ${selectedRecord.verificationLabelBn}", style = MaterialTheme.typography.bodyMedium)
                    Text("উৎস: ${selectedRecord.dataSourceLabelBn} (${selectedRecord.sourceDocumentName})", style = MaterialTheme.typography.bodySmall)
                    Text("আত্মবিশ্বাস স্কোর: ${(selectedRecord.confidence * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onSelectRecord(null) },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)
                ) { Text("বন্ধ করুন") }
            }
        )
    }
}

@Composable
fun DemoAreasTab(
    areas: List<AreaConfigurationEntity>,
    stats: DemoRealStats,
    onSelectAreaForSearch: (Long) -> Unit,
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
            SectionCard(title = "বাস্তব এলাকা কাঠামো (${HashUtils.toBengaliDigits(areas.size)})") {
                Text(
                    "নিচের এলাকা ও রেকর্ড সংখ্যা সরাসরি স্থানীয় Room SQLite ডেটাবেস থেকে নেওয়া হয়েছে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(AppSpacing.sm))
                OutlinedButton(
                    onClick = { onBlockedAction("নতুন এলাকা যুক্ত করা") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_blocked_add_area_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("নতুন এলাকা যোগ (লগইন প্রয়োজন)")
                }
            }
        }
        if (areas.isEmpty()) {
            item {
                EmptyStateView(
                    title = "কোনো এলাকা পাওয়া যায়নি",
                    subtitle = "ডেটাবেস প্রস্তুত হলে ৬ নং ওয়ার্ডের এলাকা কাঠামো এখানে দেখা যাবে।",
                    icon = Icons.Rounded.LocationCity
                )
            }
        } else {
            items(areas, key = { it.id }) { area ->
                val count = if (area.isMainArea) stats.totalRecords else (stats.countsByAreaId[area.id] ?: area.recordCountCached)
                ActionTile(
                    title = "${area.nameBn} (${area.areaCode})",
                    subtitle = "${area.descriptionBn} • ${HashUtils.toBengaliDigits(count)}টি বাস্তব রেকর্ড",
                    icon = Icons.Rounded.LocationCity,
                    testTag = "demo_area_item_${area.areaCode}",
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = { onSelectAreaForSearch(area.id) }
                )
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoPdfTab(
    importJobs: List<ImportJobEntity>,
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
            SectionCard(title = "বাংলা PDF ইমপোর্ট ও OCR ইঞ্জিন") {
                Text(
                    "১, ২ ও ৩ কলাম পৃথকীকরণ, প্রাক-প্রসেসিং ও স্থানীয় Tesseract OCR পাইপলাইন। " +
                        "ডেমো মোডে নতুন ফাইল ইমপোর্ট বন্ধ রাখা হয়েছে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("PDF ফাইল নির্বাচন ও OCR ইমপোর্ট") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_blocked_pdf_import_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("PDF ইমপোর্ট শুরু করুন (লগইন প্রয়োজন)")
                }
            }
        }
        if (importJobs.isEmpty()) {
            item {
                EmptyStateView(
                    title = "কোনো PDF ইমপোর্ট ইতিহাস নেই",
                    subtitle = "ডেটাবেসে এখনো কোনো আসল PDF ফাইল ইমপোর্ট করা হয়নি। কোনো ভুয়া ফাইল দেখানো হচ্ছে না।",
                    icon = Icons.Rounded.PictureAsPdf
                )
            }
        } else {
            item {
                SectionCard(title = "বাস্তব ইমপোর্ট ইতিহাস (${HashUtils.toBengaliDigits(importJobs.size)})") {
                    importJobs.forEachIndexed { idx, job ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(job.sourceFileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${job.detectedLayout} • ${job.totalPages} পৃষ্ঠা • ${job.extractedRecordsCount} রেকর্ড • ${job.detectedColumns} কলাম",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusBadge(label = job.status, tone = if (job.status == "COMPLETED") BadgeTone.SUCCESS else BadgeTone.INFO)
                        }
                        if (idx < importJobs.lastIndex) HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.sm))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoReportsTab(
    documents: List<DocumentMetadataEntity>,
    recordCount: Int,
    onOpenStudio: () -> Unit,
    onOpenPrintHub: () -> Unit,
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
            SectionCard(title = "ডকুমেন্ট ও রিপোর্ট জেনারেটর (A4/A5/A6)") {
                Text(
                    "বর্তমান বাস্তব রেকর্ড সংখ্যা: ${HashUtils.toBengaliDigits(recordCount)}। " +
                        "নতুন PDF তৈরি বা এক্সপোর্ট করতে অনুমোদিত লগইন প্রয়োজন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(AppSpacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    OutlinedButton(
                        onClick = onOpenStudio,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget)
                    ) { Text("ডিজাইন স্টুডিও") }
                    OutlinedButton(
                        onClick = onOpenPrintHub,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget)
                    ) { Text("প্রিন্ট হাব") }
                }
                Spacer(Modifier.height(AppSpacing.sm))
                OutlinedButton(
                    onClick = { onBlockedAction("নতুন প্রশাসনিক PDF রিপোর্ট তৈরি") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSpacing.minTouchTarget)
                        .testTag("demo_blocked_generate_doc_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("নতুন রিপোর্ট তৈরি (লগইন প্রয়োজন)")
                }
            }
        }
        if (documents.isEmpty()) {
            item {
                EmptyStateView(
                    title = "কোনো তৈরিকৃত ডকুমেন্ট নেই",
                    subtitle = "এখনো কোনো বাস্তব PDF রিপোর্ট তৈরি করা হয়নি।",
                    icon = Icons.Rounded.Description
                )
            }
        } else {
            item {
                SectionCard(title = "বাস্তব নথি তালিকা (${HashUtils.toBengaliDigits(documents.size)})") {
                    documents.forEachIndexed { idx, doc ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(doc.titleBn, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${doc.fileName} • ${doc.pageCount} পৃষ্ঠা • ${doc.recordCount} রেকর্ড",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusBadge(label = doc.docType, tone = BadgeTone.INFO)
                        }
                        if (idx < documents.lastIndex) HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.sm))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}
