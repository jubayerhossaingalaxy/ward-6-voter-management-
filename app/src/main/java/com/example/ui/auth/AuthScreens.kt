package com.example.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmeraldHeroBanner
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.BackgroundDark
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldMintSoft
import com.example.ui.theme.EmeraldPrimary

@Composable
fun SplashScreen(statusText: String = "অ্যাপ ও স্থানীয় ডেটাবেস প্রস্তুত হচ্ছে…") {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(EmeraldPrimary, BackgroundDark))
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_ward_emblem_1798665709997),
                contentDescription = "৬ নং ওয়ার্ড অ্যাপ প্রতীক",
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = "৬ নং ওয়ার্ড ভোটার অনুসন্ধান",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "নির্মাতা: মোঃ শাকিল",
                style = MaterialTheme.typography.labelLarge,
                color = EmeraldAccent
            )
            Spacer(Modifier.height(28.dp))
            CircularProgressIndicator(color = EmeraldAccent, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = EmeraldMintSoft
            )
        }
    }
}

@Composable
fun OnboardingScreen(
    onContinue: () -> Unit,
    onExploreDemo: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))
        EmeraldHeroBanner(
            title = "নিরাপদ ও স্থানীয়-প্রথম রেকর্ড ব্যবস্থা",
            subtitle = "সব রেকর্ড, PDF ও এনক্রিপ্টেড ব্যাকআপ শুধুমাত্র এই ডিভাইসে সংরক্ষিত থাকে।",
            badgeText = "এন্টারপ্রাইজ সিকিউরিটি"
        )
        SectionCard(title = "মূল বৈশিষ্ট্যসমূহ") {
            OnboardingRow(Icons.Rounded.Security, "স্থানীয় Room ডেটাবেস", "কোনো মূল রেকর্ড বা PDF ক্লাউডে আপলোড হয় না।")
            Spacer(Modifier.height(12.dp))
            OnboardingRow(Icons.Rounded.VerifiedUser, "৫-স্তরের RBAC অনুমোদন", "SUPER_ADMIN, ADMIN, MANAGER, DATA_ENTRY ও VIEWER।")
            Spacer(Modifier.height(12.dp))
            OnboardingRow(Icons.Rounded.Key, "AES-256-GCM এনক্রিপ্টেড ব্যাকআপ", "Android Keystore দ্বারা সুরক্ষিত ম্যানুয়াল ব্যাকআপ ও রিস্টোর।")
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .heightIn(min = 52.dp)
                .testTag("onboarding_continue_button")
        ) {
            Text("শুরু করুন", style = MaterialTheme.typography.titleSmall)
        }
        OutlinedButton(
            onClick = onExploreDemo,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .heightIn(min = 52.dp)
                .testTag("onboarding_explore_demo_button")
        ) {
            Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("ডেমো দেখুন (Explore Demo)", style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun OnboardingRow(icon: ImageVector, title: String, desc: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun LoginScreen(
    onAuthSuccess: () -> Unit,
    onShowHelp: () -> Unit,
    onShowPrivacy: () -> Unit,
    onExploreDemo: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_ward_emblem_1798665709997),
                contentDescription = "অ্যাপ লোগো",
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Text(
                text = "৬ নং ওয়ার্ড ভোটার অনুসন্ধান",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "নির্মাতা: মোঃ শাকিল  •  নিরাপদ প্রবেশাধিকার",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            SectionCard(title = "অনুমোদিত লগইন") {
                Text(
                    text = "এই পরিবেশে Firebase Google Sign-In (Credential Manager) ব্যবহৃত হচ্ছে। " +
                        "আমন্ত্রণবিহীন নতুন ব্যবহারকারীর জন্য অ্যাডমিন অনুমোদন বাধ্যতামূলক।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                if (errorMessage != null) {
                    StatusBadge(label = errorMessage.orEmpty(), tone = BadgeTone.ERROR)
                    Spacer(Modifier.height(10.dp))
                }
                Button(
                    onClick = {
                        isLoading = true
                        errorMessage = null
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            onAuthCancelled = {
                                isLoading = false
                            }
                        )
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("যাচাই করা হচ্ছে…")
                    } else {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Google অ্যাকাউন্ট দিয়ে প্রবেশ করুন")
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onExploreDemo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("explore_demo_button")
                ) {
                    Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ডেমো দেখুন (Explore Demo)")
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "কোনো Gmail, পাসওয়ার্ড, OTP বা আমন্ত্রণ কোড ছাড়াই বাস্তব স্থানীয় কাঠামো ও বৈশিষ্ট্য দেখুন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onShowHelp, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("প্রবেশ সহায়তা")
                    }
                    TextButton(onClick = onShowPrivacy, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("গোপনীয়তা নীতি")
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "নোট: মূল ভোটার/প্রশাসনিক রেকর্ড ও PDF ফাইল শুধুমাত্র আপনার ফোনেই (Room SQLite) থাকে; " +
                        "Firestore-এ শুধু ব্যবহারকারীর ভূমিকা, আমন্ত্রণ ও অডিট মেটাডেটা সংরক্ষিত হয়।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun AccountStatusScreen(
    titleBn: String,
    badgeLabel: String,
    tone: BadgeTone,
    icon: ImageVector,
    messageBn: String,
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
    onSignOut: () -> Unit,
    onRefresh: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = titleBn, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        StatusBadge(label = badgeLabel, tone = tone)
        Spacer(Modifier.height(12.dp))
        Text(
            titleBn,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            messageBn,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp)
        )
        Spacer(Modifier.height(24.dp))
        if (primaryLabel != null && onPrimary != null) {
            Button(
                onClick = onPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .heightIn(min = 48.dp)
            ) {
                Text(primaryLabel)
            }
            Spacer(Modifier.height(10.dp))
        }
        if (onRefresh != null) {
            OutlinedButton(
                onClick = onRefresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .heightIn(min = 48.dp)
            ) {
                Text("অবস্থা পুনরায় যাচাই করুন")
            }
            Spacer(Modifier.height(10.dp))
        }
        TextButton(onClick = onSignOut, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("সাইন আউট করুন")
        }
    }
}

@Composable
fun InvitationRedeemScreen(
    email: String,
    defaultDisplayName: String,
    isSubmitting: Boolean,
    errorMessage: String?,
    onSubmit: (code: String, displayName: String) -> Unit,
    onSignOut: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var displayName by remember(defaultDisplayName) { mutableStateOf(defaultDisplayName) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        EmeraldHeroBanner(
            title = "আমন্ত্রণ কোড যাচাই",
            subtitle = "সাইন ইনকৃত ইমেইল: $email",
            badgeText = "আমন্ত্রণ-ভিত্তিক নিবন্ধন"
        )
        SectionCard(title = "নিবন্ধন আবেদন জমা দিন") {
            Text(
                text = "অ্যাডমিনের কাছ থেকে প্রাপ্ত একক-ব্যবহারযোগ্য আমন্ত্রণ কোডটি দিন। " +
                    "নিরাপত্তার জন্য Firestore-এ কোডের শুধু SHA-256 হ্যাশ সংরক্ষিত থাকে।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("পূর্ণ নাম") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("registration_name_input")
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.uppercase() },
                label = { Text("আমন্ত্রণ কোড (যেমন: AB12C-DE34F)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("invitation_code_input")
            )
            if (errorMessage != null) {
                Spacer(Modifier.height(10.dp))
                StatusBadge(label = errorMessage, tone = BadgeTone.ERROR)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onSubmit(code, displayName) },
                enabled = !isSubmitting && code.isNotBlank() && displayName.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("submit_invitation_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text("কোড যাচাই ও আবেদন পাঠান")
                }
            }
        }
        TextButton(onClick = onSignOut, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("অন্য অ্যাকাউন্ট দিয়ে সাইন ইন করুন")
        }
    }
}

@Composable
fun ForgotPasswordInfoScreen(onBack: () -> Unit) {
    AccountStatusScreen(
        titleBn = "অ্যাকাউন্ট প্রবেশ সহায়তা",
        badgeLabel = "Google Sign-In",
        tone = BadgeTone.INFO,
        icon = Icons.Rounded.MarkEmailRead,
        messageBn = "এই অ্যাপটি Google Sign-In ব্যবহার করে, তাই পাসওয়ার্ড রিসেট আপনার Google অ্যাকাউন্টের নিরাপত্তা সেটিংস থেকে করতে হবে। " +
            "আমন্ত্রণ কোড বা রোল সংক্রান্ত সহায়তার জন্য ৬ নং ওয়ার্ডের অ্যাডমিনের সাথে যোগাযোগ করুন।",
        primaryLabel = "লগইন পর্দায় ফিরে যান",
        onPrimary = onBack,
        onSignOut = onBack
    )
}

@Composable
fun PendingApprovalScreen(onRefresh: () -> Unit, onSignOut: () -> Unit) = AccountStatusScreen(
    titleBn = "অ্যাকাউন্ট অনুমোদনের অপেক্ষায়",
    badgeLabel = "অপেক্ষমাণ (PENDING)",
    tone = BadgeTone.WARNING,
    icon = Icons.Rounded.HourglassTop,
    messageBn = "আপনার নিবন্ধন আবেদন সফলভাবে জমা হয়েছে। অ্যাডমিন আপনার পরিচয় ও আমন্ত্রণ কোড যাচাই করে অনুমোদন দিলে ড্যাশবোর্ড চালু হবে।",
    onRefresh = onRefresh,
    onSignOut = onSignOut
)

@Composable
fun RejectedAccountScreen(onSignOut: () -> Unit) = AccountStatusScreen(
    titleBn = "আবেদন প্রত্যাখ্যাত হয়েছে",
    badgeLabel = "প্রত্যাখ্যাত (REJECTED)",
    tone = BadgeTone.ERROR,
    icon = Icons.Rounded.Block,
    messageBn = "দুঃখিত, আপনার অ্যাকাউন্ট আবেদনটি অ্যাডমিন কর্তৃক প্রত্যাখ্যাত হয়েছে। প্রয়োজনে নতুন আমন্ত্রণ কোডের জন্য যোগাযোগ করুন।",
    onSignOut = onSignOut
)

@Composable
fun SuspendedAccountScreen(onRefresh: () -> Unit, onSignOut: () -> Unit) = AccountStatusScreen(
    titleBn = "অ্যাকাউন্ট সাময়িকভাবে স্থগিত",
    badgeLabel = "স্থগিত (SUSPENDED)",
    tone = BadgeTone.ERROR,
    icon = Icons.Rounded.PauseCircle,
    messageBn = "প্রশাসনিক নির্দেশনায় আপনার অ্যাকাউন্টটি স্থগিত করা হয়েছে। আপনার স্থানীয় অসমাপ্ত কাজ নিরাপদে সংরক্ষিত আছে।",
    onRefresh = onRefresh,
    onSignOut = onSignOut
)

@Composable
fun EmailVerificationScreen(email: String, onRefresh: () -> Unit, onSignOut: () -> Unit) = AccountStatusScreen(
    titleBn = "ইমেইল যাচাই প্রয়োজন",
    badgeLabel = "যাচাই বাকি",
    tone = BadgeTone.WARNING,
    icon = Icons.Rounded.CheckCircle,
    messageBn = "আপনার অ্যাকাউন্ট ($email) এখনো যাচাইকৃত নয়। যাচাইকৃত ইমেইল ছাড়া অনুমোদন সম্পন্ন করা যাবে না।",
    onRefresh = onRefresh,
    onSignOut = onSignOut
)

@Composable
fun SessionExpiredScreen(messageBn: String? = null, onReLogin: () -> Unit) = AccountStatusScreen(
    titleBn = "সেশন মেয়াদোত্তীর্ণ হয়েছে",
    badgeLabel = "সেশন শেষ",
    tone = BadgeTone.WARNING,
    icon = Icons.Rounded.LockClock,
    // Shows the concrete reason (e.g. stale offline cache) instead of a generic instruction
    messageBn = messageBn?.takeIf { it.isNotBlank() }
        ?: "নিরাপত্তার জন্য পুনরায় আপনার Google অ্যাকাউন্ট দিয়ে সাইন ইন করে অনুমোদন যাচাই করুন।",
    primaryLabel = "পুনরায় সাইন ইন করুন",
    onPrimary = onReLogin,
    onSignOut = onReLogin
)
