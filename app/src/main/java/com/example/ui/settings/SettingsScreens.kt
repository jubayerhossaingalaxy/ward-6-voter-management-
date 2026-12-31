package com.example.ui.settings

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.datastore.ThemeMode
import com.example.domain.model.UserProfileDto
import com.example.ui.components.ActionTile
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmeraldHeroBanner
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    profile: UserProfileDto?,
    themeMode: ThemeMode,
    maskedDisplay: Boolean,
    isOnline: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
    onMaskingChange: (Boolean) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onSignOut: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (profile != null) {
            item {
                SectionCard(
                    title = profile.displayName,
                    trailing = { StatusBadge(profile.parsedRole.displayNameBn, BadgeTone.SUCCESS) }
                ) {
                    Text(profile.email, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "অবস্থা: ${profile.parsedStatus.displayNameBn} • নেটওয়ার্ক: ${if (isOnline) "অনলাইন" else "অফলাইন"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            SectionCard(title = "থিম নির্বাচন (Theme)") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("পছন্দের ইন্টারফেস মোড বেছে নিন", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onThemeChange(mode) },
                            label = { Text(mode.labelBn) },
                            modifier = Modifier.testTag("theme_chip_${mode.name}")
                        )
                    }
                }
            }
        }
        item {
            SectionCard(title = "গোপনীয়তা নিয়ন্ত্রণ") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("রেফারেন্স নম্বর মাস্ক করে দেখান", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = maskedDisplay, onCheckedChange = onMaskingChange)
                }
            }
        }
        item {
            ActionTile("অ্যাপ সম্পর্কে", "৬ নং ওয়ার্ড ভোটার অনুসন্ধান • নির্মাতা: মোঃ শাকিল", Icons.Rounded.Info, "settings_about_tile", accentColor = EmeraldPrimary, onClick = onOpenAbout)
        }
        item {
            ActionTile("গোপনীয়তা ও নিরাপত্তা নীতি", "স্থানীয় ডেটা, Firestore সীমা ও অফলাইন নোট", Icons.Rounded.PrivacyTip, "settings_privacy_tile", accentColor = EmeraldSecondary, onClick = onOpenPrivacy)
        }
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Text(" সাইন আউট করুন")
            }
        }
    }
}

@Composable
fun AboutAppScreen(onBack: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            EmeraldHeroBanner(
                title = "৬ নং ওয়ার্ড ভোটার অনুসন্ধান",
                subtitle = "সংস্করণ 1.0 • Native Android (Kotlin + Jetpack Compose)",
                creatorLabel = "নির্মাতা ও মালিকানা: মোঃ শাকিল",
                badgeText = "Local-First Architecture"
            )
        }
        item {
            SectionCard(title = "প্রযুক্তিগত বিবরণ") {
                Text("• UI: Jetpack Compose + Material 3 (Emerald Design System)", style = MaterialTheme.typography.bodySmall)
                Text("• টাইপোগ্রাফি: Hind Siliguri (বাংলা ইউনিকোড) ও JetBrains Mono", style = MaterialTheme.typography.bodySmall)
                Text("• স্থানীয় ডাটাবেস: Room SQLite (কোনো ক্লাউড সিঙ্ক নেই)", style = MaterialTheme.typography.bodySmall)
                Text("• ব্যবহারকারী ব্যবস্থাপনা: Firebase Auth (Google Sign-In) + Firestore Metadata Only", style = MaterialTheme.typography.bodySmall)
                Text("• ব্যাকআপ নিরাপত্তা: Android Keystore AES-256-GCM", style = MaterialTheme.typography.bodySmall)
                Text("• AI বুদ্ধিমত্তা: Firebase AI Logic (gemini-4-carbon, gemini-helium, gemini-3.5-flash-lite, gemini-nano-banana-3)", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Button(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("ফিরে যান") }
        }
    }
}

@Composable
fun PrivacyInfoScreen(onBack: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "ডেটা গোপনীয়তা ও দায়িত্বশীল ব্যবহার",
                trailing = { StatusBadge("Zero Cloud Voter DB", BadgeTone.SUCCESS, icon = Icons.Rounded.Security) }
            ) {
                Text(
                    "১. কোনো মূল ভোটার রেকর্ড, ব্যক্তিগত তথ্য বা PDF ফাইল Firebase Firestore বা Firebase Storage-এ আপলোড করা হয় না।\n\n" +
                        "২. Firestore শুধু ব্যবহারকারীর ভূমিকা, SHA-256 হ্যাশকৃত আমন্ত্রণ কোড, নিবন্ধন আবেদন ও অপরিবর্তনীয় অডিট লগ রাখে।\n\n" +
                        "৩. ব্যক্তিগত ভোটের অবস্থা, ভোটের পছন্দ বা রাজনৈতিক প্রোফাইলিং ডেটা কখনো সংগ্রহ বা সংরক্ষণ করা হয় না।\n\n" +
                        "৪. অফলাইন সীমাবদ্ধতা: ডিভাইস ইন্টারনেট-বিচ্ছিন্ন থাকলে দূরবর্তী অ্যাকাউন্ট স্থগিতকরণ তাৎক্ষণিকভাবে পৌঁছাতে পারে না। ডিভাইস অনলাইনে ফিরে এলে পুনরায় অনুমোদন যাচাই হয়।\n\n" +
                        "৫. প্রাথমিক ডেটাবেসে শুধুমাত্র সিন্থেটিক (নন-আইডেন্টিফাইং) ডেমো রেকর্ড যুক্ত আছে।",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        item {
            Button(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("বুঝেছি ও ফিরে যান") }
        }
    }
}
