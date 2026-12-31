package com.example.ui.demo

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.HashUtils
import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.BackupMetadataEntity
import com.example.core.database.CandidateProfileEntity
import com.example.core.database.DocumentTemplateEntity
import com.example.core.database.PrintHistoryEntity
import com.example.core.database.PrinterProfileEntity
import com.example.core.datastore.ThemeMode
import com.example.data.demo.DemoDataSource
import com.example.data.demo.DemoRealStats
import com.example.domain.model.AccountStatus
import com.example.domain.model.Permission
import com.example.domain.model.UserRole
import com.example.domain.usecase.RbacEvaluator
import com.example.ui.components.ActionTile
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AppIconSize
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.WardTheme

@Composable
fun DemoDesignStudioTab(
    templates: List<DocumentTemplateEntity>,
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
            SectionCard(title = "কাস্টম ডিজাইন স্টুডিও") {
                Text(
                    "সংরক্ষিত স্থানীয় টেমপ্লেটগুলোর রিড-অনলি তালিকা। নতুন টেমপ্লেট তৈরি বা সম্পাদনার জন্য অনুমোদিত লগইন প্রয়োজন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("নতুন ডিজাইন টেমপ্লেট তৈরি") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("নতুন টেমপ্লেট তৈরি (লগইন প্রয়োজন)")
                }
            }
        }
        if (templates.isEmpty()) {
            item {
                EmptyStateView(
                    title = "কোনো সংরক্ষিত টেমপ্লেট নেই",
                    subtitle = "এখনো কোনো বাস্তব ডকুমেন্ট টেমপ্লেট সংরক্ষণ করা হয়নি।",
                    icon = Icons.Rounded.Brush
                )
            }
        } else {
            item {
                SectionCard(title = "সংরক্ষিত টেমপ্লেট (${HashUtils.toBengaliDigits(templates.size)})") {
                    templates.forEachIndexed { idx, tpl ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(tpl.titleBn, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${tpl.templateType} • ${tpl.pageSize} • ${tpl.orientation}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < templates.lastIndex) HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.sm))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoCandidatesTab(
    candidates: List<CandidateProfileEntity>,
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
            SectionCard(title = "প্রার্থী তথ্য প্রোফাইল (পৃথক টেবিল)") {
                Text(
                    "ভোটার রেকর্ড থেকে সম্পূর্ণ আলাদা পাবলিক প্রোফাইল স্টোরেজ। কোনো কাল্পনিক প্রার্থী দেখানো হয় না।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("প্রার্থী প্রোফাইল সংরক্ষণ বা পরিবর্তন") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("প্রোফাইল যোগ করুন (লগইন প্রয়োজন)")
                }
            }
        }
        if (candidates.isEmpty()) {
            item {
                EmptyStateView(
                    title = "কোনো প্রার্থী প্রোফাইল সংরক্ষিত নেই",
                    subtitle = "প্রকৃত যাচাইকৃত পাবলিক তথ্য যুক্ত করলে এখানে প্রদর্শিত হবে।",
                    icon = Icons.Rounded.PersonOutline
                )
            }
        } else {
            item {
                SectionCard(title = "সংরক্ষিত প্রোফাইল (${HashUtils.toBengaliDigits(candidates.size)})") {
                    candidates.forEachIndexed { idx, profile ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(profile.candidateNameBn, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${profile.partyNameBn.ifBlank { "দল উল্লেখ নেই" }} • ${profile.constituencyBn.ifBlank { "৬ নং ওয়ার্ড" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < candidates.lastIndex) HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.sm))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoPrintHubTab(
    printers: List<PrinterProfileEntity>,
    history: List<PrintHistoryEntity>,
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
            SectionCard(title = "ইউনিভার্সাল প্রিন্ট হাব (রিড-অনলি)") {
                Text(
                    "Bluetooth, USB, Wi-Fi ও Android Print Framework ভিত্তিক প্রিন্টার ব্যবস্থাপনা। " +
                        "ডেমো মোডে প্রকৃত প্রিন্ট কমান্ড পাঠানো হয় না।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("প্রিন্টার স্ক্যান ও প্রিন্ট জব পাঠানো") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("প্রিন্টার সংযোগ / প্রিন্ট (লগইন প্রয়োজন)")
                }
            }
        }
        if (printers.isEmpty() && history.isEmpty()) {
            item {
                EmptyStateView(
                    title = "কোনো প্রিন্টার বা প্রিন্ট ইতিহাস নেই",
                    subtitle = "ডিভাইসে এখনো কোনো প্রিন্টার প্রোফাইল বা প্রিন্ট জব সংরক্ষিত হয়নি।",
                    icon = Icons.Rounded.Print
                )
            }
        } else {
            if (printers.isNotEmpty()) {
                item {
                    SectionCard(title = "সংরক্ষিত প্রিন্টার (${HashUtils.toBengaliDigits(printers.size)})") {
                        printers.forEachIndexed { idx, p ->
                            Text("${p.displayName} • ${p.transport} • ${p.paperWidthMm}mm", style = MaterialTheme.typography.bodySmall)
                            if (idx < printers.lastIndex) HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.xs))
                        }
                    }
                }
            }
            if (history.isNotEmpty()) {
                item {
                    SectionCard(title = "প্রিন্ট ইতিহাস (${HashUtils.toBengaliDigits(history.size)})") {
                        history.take(10).forEachIndexed { idx, h ->
                            Text("${h.documentLabel} • ${h.printerDisplayName} • ${h.status}", style = MaterialTheme.typography.bodySmall)
                            if (idx < minOf(history.size, 10) - 1) HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.xs))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoBackupTab(
    backups: List<BackupMetadataEntity>,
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
            SectionCard(title = "AES-256-GCM এনক্রিপ্টেড ব্যাকআপ ও রিস্টোর") {
                Text(
                    "Android Keystore ভিত্তিক স্থানীয় ব্যাকআপ। ডেমো মোডে ব্যাকআপ তৈরি বা রিস্টোর বন্ধ রাখা হয়েছে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("ব্যাকআপ তৈরি বা রিস্টোর") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("ব্যাকআপ তৈরি / রিস্টোর (লগইন প্রয়োজন)")
                }
            }
        }
        if (backups.isEmpty()) {
            item {
                EmptyStateView(
                    title = "কোনো ব্যাকআপ ফাইল পাওয়া যায়নি",
                    subtitle = "এখনো কোনো স্থানীয় এনক্রিপ্টেড ব্যাকআপ তৈরি করা হয়নি।",
                    icon = Icons.Rounded.Backup
                )
            }
        } else {
            item {
                SectionCard(title = "ব্যাকআপ মেটাডেটা (${HashUtils.toBengaliDigits(backups.size)})") {
                    backups.forEachIndexed { idx, b ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(b.fileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${b.recordCount} রেকর্ড • ${b.encryptionAlgo} • ${HashUtils.formatTimestampBn(b.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < backups.lastIndex) HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.sm))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoStatsTab(
    areas: List<AreaConfigurationEntity>,
    stats: DemoRealStats,
    importCount: Int,
    documentCount: Int,
    backupCount: Int,
    printJobCount: Int
) {
    val denom = stats.totalRecords.coerceAtLeast(1)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        item { Spacer(Modifier.height(AppSpacing.xs)) }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                MetricCard("মোট বাস্তব রেকর্ড", HashUtils.toBengaliDigits(stats.totalRecords), "Room SQLite", Icons.Rounded.BarChart, Modifier.weight(1f))
                MetricCard("PDF / ডকুমেন্ট", "${HashUtils.toBengaliDigits(importCount)} / ${HashUtils.toBengaliDigits(documentCount)}", "স্থানীয় মেটাডেটা", Icons.Rounded.Description, Modifier.weight(1f))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                MetricCard("পুরুষ / মহিলা", "${HashUtils.toBengaliDigits(stats.maleCount)} / ${HashUtils.toBengaliDigits(stats.femaleCount)}", "বাস্তব হিসাব", Icons.Rounded.PersonOutline, Modifier.weight(1f))
                MetricCard("ব্যাকআপ / প্রিন্ট", "${HashUtils.toBengaliDigits(backupCount)} / ${HashUtils.toBengaliDigits(printJobCount)}", "স্থানীয় মেটাডেটা", Icons.Rounded.Backup, Modifier.weight(1f))
            }
        }
        item {
            SectionCard(title = "এলাকাভিত্তিক বাস্তব বিতরণ") {
                if (areas.isEmpty()) {
                    Text("কোনো এলাকা কনফিগার করা নেই।", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    areas.forEach { area ->
                        val count = if (area.isMainArea) stats.totalRecords else (stats.countsByAreaId[area.id] ?: 0)
                        val ratio = if (stats.totalRecords == 0) 0f else count.toFloat() / denom.toFloat()
                        Column(modifier = Modifier.padding(vertical = AppSpacing.xs)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${area.nameBn} (${area.areaCode})", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${HashUtils.toBengaliDigits(count)} (${(ratio * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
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
        }
        item { Spacer(Modifier.height(AppSpacing.xl)) }
    }
}

@Composable
fun DemoAdminPreviewTab(
    simulatedRole: UserRole,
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
                label = "রিড-অনলি RBAC ম্যাট্রিক্স প্রিভিউ (${simulatedRole.displayNameBn}) — কোনো ভুয়া ব্যবহারকারী নেই",
                tone = BadgeTone.ERROR,
                icon = Icons.Rounded.Lock,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            SectionCard(title = "বাস্তব রোল-অনুমতি ম্যাট্রিক্স (${Permission.entries.size}টি পারমিশন)") {
                Permission.entries.forEachIndexed { idx, perm ->
                    val allowed = RbacEvaluator.hasPermission(
                        role = simulatedRole,
                        status = AccountStatus.ACTIVE,
                        permission = perm,
                        isOnline = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(perm.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        StatusBadge(
                            label = if (allowed) "অনুমোদিত" else "সীমিত",
                            tone = if (allowed) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                        )
                    }
                    if (idx < Permission.entries.lastIndex) HorizontalDivider()
                }
            }
        }
        item {
            SectionCard(title = "লাইভ ব্যবহারকারী, আমন্ত্রণ ও অডিট লগ") {
                Text(
                    "নিরাপত্তার কারণে প্রকৃত Firestore ব্যবহারকারী, আমন্ত্রণ কোড, আবেদন ও অডিট লগ শুধুমাত্র অনুমোদিত অনলাইন অ্যাডমিন লগইনের পরই দেখা যায়।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("ব্যবহারকারী ব্যবস্থাপনা ও অডিট লগ অ্যাক্সেস") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget).testTag("demo_blocked_role_change_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("অ্যাডমিন কার্যক্রম (অনলাইন লগইন প্রয়োজন)")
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
    isRealDbConnected: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
    onRoleChange: (UserRole) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenPrivacy: () -> Unit,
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
                        "লাইট, ডার্ক ও সিস্টেম থিম তাৎক্ষণিক পরীক্ষা করুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(AppSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
            SectionCard(title = "ভূমিকা UI প্রিভিউ (কোনো প্রকৃত অধিকার নেই)") {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
            SectionCard(title = "ডেটা ও নিরাপত্তা অবস্থা") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = WardTheme.semantic.success)
                    Text(
                        if (isRealDbConnected) {
                            "বাস্তব Room DB (${DemoDataSource.REAL_DB_NAME}) রিড-অনলি সংযুক্ত। কোনো ভুয়া ডেটা নেই।"
                        } else {
                            "কোনো ভুয়া বা কাল্পনিক ডেটা তৈরি করা হয়নি।"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(AppSpacing.md))
                OutlinedButton(
                    onClick = { onBlockedAction("প্রকৃত ডেটা এক্সপোর্ট বা ব্যাকআপ") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text("প্রকৃত ডেটা এক্সপোর্ট (লগইন প্রয়োজন)")
                }
            }
        }
        item {
            ActionTile("অ্যাপ সম্পর্কে", "৬ নং ওয়ার্ড ভোটার অনুসন্ধান • নির্মাতা: মোঃ শাকিল", Icons.Rounded.Info, "demo_about_tile", accentColor = MaterialTheme.colorScheme.primary, onClick = onOpenAbout)
        }
        item {
            ActionTile("গোপনীয়তা ও নিরাপত্তা নীতি", "রিড-অনলি ডেমো ও স্থানীয় ডেটা সুরক্ষা", Icons.Rounded.PrivacyTip, "demo_privacy_tile", accentColor = MaterialTheme.colorScheme.secondary, onClick = onOpenPrivacy)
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
                    Text("ডেমো UI রিসেট করুন (ডেটাবেস অক্ষত)")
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
