package com.example.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.HashUtils
import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.LocalActivityLogEntity
import com.example.core.navigation.AppRoute
import com.example.domain.model.Permission
import com.example.domain.model.UserProfileDto
import com.example.domain.usecase.RbacEvaluator
import com.example.ui.components.ActionTile
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmeraldHeroBanner
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MetricCard
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.ui.components.AppIcons
import com.example.ui.components.SectionHeader
import com.example.ui.theme.EmeraldMintSoft
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.WardTheme

@Composable
fun DashboardScreen(
    profile: UserProfileDto,
    recordCount: Int,
    importCount: Int,
    pendingRequestsCount: Int,
    recentLogs: List<LocalActivityLogEntity>,
    isOnline: Boolean,
    onNavigate: (AppRoute) -> Unit
) {
    val can = { perm: Permission ->
        RbacEvaluator.hasPermission(profile, perm, isOnline = isOnline)
    }
    val semantic = WardTheme.semantic
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        item {
            OfflineBanner(visible = !isOnline)
        }

        item {
            EmeraldHeroBanner(
                title = stringResource(R.string.app_name),
                subtitle = stringResource(R.string.app_subtitle_home),
                creatorLabel = stringResource(R.string.app_creator_label),
                badgeText = profile.parsedRole.displayNameBn,
                trailingContent = {
                    Icon(
                        imageVector = AppIcons.Verified,
                        contentDescription = "সক্রিয় সেশন",
                        tint = EmeraldMintSoft,
                        modifier = Modifier.size(38.dp)
                    )
                }
            )
        }

        item {
            StatusBadge(
                label = stringResource(R.string.local_db_health_label),
                tone = BadgeTone.SUCCESS,
                icon = AppIcons.Storage
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "অনুমোদিত রেকর্ড",
                    value = HashUtils.toBengaliDigits(recordCount),
                    subtitle = "স্থানীয় Room DB",
                    icon = Icons.Rounded.Storage,
                    modifier = Modifier.weight(1f),
                    onClick = { if (can(Permission.SEARCH_RECORDS)) onNavigate(AppRoute.RECORD_SEARCH) }
                )
                MetricCard(
                    title = "PDF ইমপোর্ট",
                    value = HashUtils.toBengaliDigits(importCount),
                    subtitle = "মোট প্রক্রিয়াকরণ",
                    icon = Icons.Rounded.PictureAsPdf,
                    modifier = Modifier.weight(1f),
                    onClick = { if (can(Permission.IMPORT_PDF)) onNavigate(AppRoute.IMPORT_HISTORY) }
                )
            }
        }

        if (can(Permission.VIEW_ADMIN_DASHBOARD)) {
            item {
                MetricCard(
                    title = "অপেক্ষমাণ আবেদন (Admin)",
                    value = HashUtils.toBengaliDigits(pendingRequestsCount),
                    subtitle = if (isOnline) "যাচাইয়ের জন্য প্রস্তুত" else "অফলাইনে পর্যালোচনা বন্ধ",
                    icon = Icons.Rounded.AdminPanelSettings,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onNavigate(AppRoute.PENDING_REQUESTS) }
                )
            }
        }

        item {
            SectionHeader(
                title = "প্রধান কার্যক্রম",
                subtitle = "আপনার অনুমোদিত রোল অনুযায়ী প্রদর্শিত"
            )
        }

        if (can(Permission.SEARCH_RECORDS)) {
            item {
                ActionTile(
                    title = "অনুসন্ধান ও রেকর্ড",
                    subtitle = "নাম, ক্রমিক, বাড়ি বা এলাকা অনুযায়ী দ্রুত স্থানীয় অনুসন্ধান",
                    icon = Icons.Rounded.Search,
                    testTag = "dash_search_tile",
                    accentColor = primaryColor,
                    onClick = { onNavigate(AppRoute.RECORD_SEARCH) }
                )
            }
        }

        if (can(Permission.IMPORT_PDF)) {
            item {
                ActionTile(
                    title = "PDF ইমপোর্ট ও লেআউট ইঞ্জিন",
                    subtitle = "১/২/৩-কলাম পৃথকীকরণ, প্রিভিউ ও ১০-ফিক্সচার রিগ্রেশন টেস্ট",
                    icon = Icons.Rounded.PictureAsPdf,
                    testTag = "dash_pdf_import_tile",
                    accentColor = secondaryColor,
                    onClick = { onNavigate(AppRoute.PDF_IMPORT) }
                )
            }
        }

        if (can(Permission.GENERATE_DOCUMENTS)) {
            item {
                ActionTile(
                    title = "ডকুমেন্ট জেনারেটর (A4/A5/A6 PDF)",
                    subtitle = "নিরপেক্ষ প্রশাসনিক রিপোর্ট, ল্যান্ডস্কেপ ও প্রিন্ট",
                    icon = Icons.Rounded.Description,
                    testTag = "dash_doc_gen_tile",
                    accentColor = semantic.info,
                    onClick = { onNavigate(AppRoute.DOCUMENT_GENERATOR) }
                )
            }
            item {
                ActionTile(
                    title = "কাস্টম ডিজাইন স্টুডিও",
                    subtitle = "স্থানীয় টেমপ্লেট এডিটর, লোগো, Undo/Redo ও PDF রপ্তানি",
                    icon = Icons.Rounded.Brush,
                    testTag = "dash_design_studio_tile",
                    accentColor = primaryColor,
                    onClick = { onNavigate(AppRoute.DESIGN_STUDIO) }
                )
            }
            item {
                ActionTile(
                    title = "প্রার্থী তথ্য প্রোফাইল (পৃথক)",
                    subtitle = "ভোটার রেকর্ড থেকে সম্পূর্ণ আলাদা যাচাইকৃত পাবলিক প্রোফাইল",
                    icon = Icons.Rounded.PersonOutline,
                    testTag = "dash_candidate_profiles_tile",
                    accentColor = secondaryColor,
                    onClick = { onNavigate(AppRoute.CANDIDATE_PROFILES) }
                )
            }
        }

        if (can(Permission.USE_AI_TOOLS)) {
            item {
                ActionTile(
                    title = "AI বুদ্ধিমত্তা ও ব্যানার স্টুডিও",
                    subtitle = "High Thinking বিশ্লেষণ ও 1K/2K/4K প্রশাসনিক ব্যানার তৈরি",
                    icon = Icons.Rounded.AutoAwesome,
                    testTag = "dash_ai_tile",
                    accentColor = GoldAccent,
                    onClick = { onNavigate(AppRoute.AI_ASSISTANT) }
                )
            }
        }

        if (can(Permission.VIEW_STATISTICS)) {
            item {
                ActionTile(
                    title = "পরিসংখ্যান ড্যাশবোর্ড",
                    subtitle = "এলাকাভিত্তিক রেকর্ড বন্টন ও স্থানীয় ডেটাবেস স্বাস্থ্য",
                    icon = Icons.Rounded.BarChart,
                    testTag = "dash_stats_tile",
                    accentColor = secondaryColor,
                    onClick = { onNavigate(AppRoute.STATISTICS) }
                )
            }
        }

        if (can(Permission.VIEW_ADMIN_DASHBOARD)) {
            item {
                ActionTile(
                    title = "ব্যবহারকারী ব্যবস্থাপনা ও RBAC",
                    subtitle = "আমন্ত্রণ কোড, রোল নির্ধারণ, অনুমোদন ও অডিট লগ",
                    icon = Icons.Rounded.AdminPanelSettings,
                    testTag = "dash_admin_tile",
                    accentColor = primaryColor,
                    onClick = { onNavigate(AppRoute.ADMIN_DASHBOARD) }
                )
            }
        }

        if (can(Permission.MANAGE_BACKUP)) {
            item {
                ActionTile(
                    title = "এনক্রিপ্টেড ব্যাকআপ ও রিস্টোর",
                    subtitle = "Android Keystore AES-256-GCM স্থানীয় ব্যাকআপ",
                    icon = Icons.Rounded.Backup,
                    testTag = "dash_backup_tile",
                    accentColor = semantic.info,
                    onClick = { onNavigate(AppRoute.BACKUP) }
                )
            }
        }

        item {
            ActionTile(
                title = "সেটিংস ও গোপনীয়তা",
                subtitle = "থিম (সিস্টেম/লাইট/ডার্ক), মাস্কিং ও অফলাইন নীতি",
                icon = Icons.Rounded.Settings,
                testTag = "dash_settings_tile",
                accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onNavigate(AppRoute.SETTINGS) }
            )
        }

        item {
            SectionCard(
                title = "সাম্প্রতিক কার্যক্রম",
                trailing = {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            ) {
                if (recentLogs.isEmpty()) {
                    Text(
                        "এখনো কোনো কার্যক্রম নথিভুক্ত হয়নি।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    recentLogs.take(5).forEachIndexed { idx, log ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.descriptionBn, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    HashUtils.formatTimestampBn(log.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(
                                label = if (log.status == "SUCCESS") "সফল" else "সতর্কতা",
                                tone = if (log.status == "SUCCESS") BadgeTone.SUCCESS else BadgeTone.WARNING
                            )
                        }
                        if (idx < minOf(recentLogs.size, 5) - 1) HorizontalDivider()
                    }
                }
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
fun AreaSelectionScreen(
    areas: List<AreaConfigurationEntity>,
    selectedAreaCode: String?,
    onSelectArea: (String?) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "এলাকা নির্বাচন করুন") {
                Text(
                    "অনুসন্ধান ও পরিসংখ্যানের জন্য একটি নির্দিষ্ট পাড়া/এলাকা নির্বাচন করুন অথবা 'সব এলাকা' রাখুন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            ActionTile(
                title = "সব এলাকা",
                subtitle = "৬ নং ওয়ার্ডের সব পাড়া একত্রে দেখুন",
                icon = Icons.Rounded.LocationCity,
                testTag = "area_all_tile",
                accentColor = if (selectedAreaCode == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onSelectArea(null) }
            )
        }
        if (areas.isEmpty()) {
            item {
                EmptyStateView(
                    title = "কোনো এলাকা কনফিগার করা নেই",
                    subtitle = "নতুন এলাকা যোগ করুন।"
                )
            }
        } else {
            items(areas, key = { it.id }) { area ->
                val isSelected = selectedAreaCode == area.areaCode
                SectionCard(
                    title = "${area.nameBn} (${area.areaCode})",
                    modifier = Modifier.clickable { onSelectArea(area.areaCode) },
                    trailing = {
                        StatusBadge(
                            label = if (isSelected) "নির্বাচিত" else "${HashUtils.toBengaliDigits(area.recordCountCached)} রেকর্ড",
                            tone = if (isSelected) BadgeTone.SUCCESS else BadgeTone.INFO
                        )
                    }
                ) {
                    Text(area.descriptionBn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
