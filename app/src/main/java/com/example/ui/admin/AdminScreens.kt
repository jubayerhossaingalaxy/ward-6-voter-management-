package com.example.ui.admin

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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.HashUtils
import com.example.core.navigation.AppRoute
import com.example.domain.model.AccountStatus
import com.example.domain.model.AuditLogDto
import com.example.domain.model.InvitationDto
import com.example.domain.model.InvitationStatus
import com.example.domain.model.Permission
import com.example.domain.model.ROLE_PERMISSIONS
import com.example.domain.model.RegistrationRequestDto
import com.example.domain.model.RequestStatus
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole
import com.example.domain.usecase.RbacEvaluator
import com.example.ui.components.ActionTile
import com.example.ui.components.AppConfirmationDialog
import com.example.ui.components.BadgeTone
import com.example.ui.components.DestructiveButton
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MetricCard
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusWarning

@Composable
fun AdminDashboardScreen(
    users: List<UserProfileDto>,
    pendingRequests: List<RegistrationRequestDto>,
    invitations: List<InvitationDto>,
    isOnline: Boolean,
    onNavigate: (AppRoute) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { OfflineBanner(visible = !isOnline) }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("মোট ব্যবহারকারী", HashUtils.toBengaliDigits(users.size), "Firestore RBAC", Icons.Rounded.Group, Modifier.weight(1f))
                MetricCard("অপেক্ষমাণ আবেদন", HashUtils.toBengaliDigits(pendingRequests.count { it.parsedStatus == RequestStatus.PENDING }), "অনুমোদনের অপেক্ষায়", Icons.Rounded.HowToReg, Modifier.weight(1f))
            }
        }
        item { ActionTile("ব্যবহারকারী ব্যবস্থাপনা", "তালিকা, রোল ও অ্যাকাউন্ট অবস্থা দেখুন", Icons.Rounded.Group, "admin_users_tile", accentColor = EmeraldPrimary) { onNavigate(AppRoute.USER_MANAGEMENT) } }
        item { ActionTile("আমন্ত্রণ কোড ব্যবস্থাপনা", "SHA-256 হ্যাশকৃত নতুন কোড তৈরি ও বাতিল (${HashUtils.toBengaliDigits(invitations.count { it.parsedStatus == InvitationStatus.OPEN })} উন্মুক্ত)", Icons.Rounded.Mail, "admin_invites_tile", accentColor = EmeraldSecondary) { onNavigate(AppRoute.INVITATION_MANAGEMENT) } }
        item { ActionTile("অপেক্ষমাণ নিবন্ধন আবেদন", "আবেদন যাচাই করে অনুমোদন বা প্রত্যাখ্যান করুন", Icons.Rounded.HowToReg, "admin_pending_tile", accentColor = StatusWarning) { onNavigate(AppRoute.PENDING_REQUESTS) } }
        item { ActionTile("রোল ব্যবস্থাপনা", "৫টি রোলের দায়িত্ব ও অনুমোদন পরিবর্তন", Icons.Rounded.Shield, "admin_roles_tile", accentColor = StatusInfo) { onNavigate(AppRoute.ROLE_MANAGEMENT) } }
        item { ActionTile("অনুমতি ম্যাট্রিক্স", "প্রতিটি রোলের বৈধ পারমিশন তালিকা", Icons.Rounded.Security, "admin_perms_tile", accentColor = EmeraldPrimary) { onNavigate(AppRoute.PERMISSION_MANAGEMENT) } }
        item { ActionTile("অপরিবর্তনীয় অডিট লগ", "সব প্রশাসনিক পরিবর্তনের ইতিহাস", Icons.Rounded.HistoryEdu, "admin_audit_tile", accentColor = EmeraldSecondary) { onNavigate(AppRoute.AUDIT_LOG) } }
        item { ActionTile("অ্যাকাউন্ট স্থগিত", "ব্যবহারকারীর প্রবেশাধিকার সাময়িক স্থগিত", Icons.Rounded.PauseCircle, "admin_suspend_tile", accentColor = StatusWarning) { onNavigate(AppRoute.ACCOUNT_SUSPENSION) } }
        item { ActionTile("অ্যাকাউন্ট বাতিল", "স্থায়ীভাবে প্রবেশাধিকার বাতিল (শুধু Super Admin)", Icons.Rounded.Block, "admin_revoke_tile", accentColor = StatusError) { onNavigate(AppRoute.ACCOUNT_REVOCATION) } }
    }
}

@Composable
fun UserManagementScreen(
    actorProfile: UserProfileDto,
    users: List<UserProfileDto>,
    isOnline: Boolean,
    onOpenUser: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { OfflineBanner(visible = !isOnline) }
        if (users.isEmpty()) {
            item { EmptyStateView("কোনো ব্যবহারকারী পাওয়া যায়নি", "আমন্ত্রণ কোড তৈরি করে নতুন সদস্য যুক্ত করুন।") }
        } else {
            items(users, key = { it.uid }) { user ->
                SectionCard(
                    title = user.displayName,
                    trailing = {
                        StatusBadge(
                            label = user.parsedStatus.displayNameBn,
                            tone = when (user.parsedStatus) {
                                AccountStatus.ACTIVE -> BadgeTone.SUCCESS
                                AccountStatus.PENDING -> BadgeTone.WARNING
                                else -> BadgeTone.ERROR
                            }
                        )
                    }
                ) {
                    Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(label = user.parsedRole.displayNameBn, tone = BadgeTone.INFO)
                        if (actorProfile.uid != user.uid) {
                            OutlinedButton(
                                onClick = { onOpenUser(user.uid) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("পরিচালনা") }
                        } else {
                            Text("আপনার অ্যাকাউন্ট", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvitationManagementScreen(
    actorRole: UserRole,
    invitations: List<InvitationDto>,
    lastGeneratedCode: String?,
    statusMessage: String?,
    isOnline: Boolean,
    onCreateInvitation: (email: String, role: UserRole) -> Unit,
    onRevoke: (String) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.VIEWER) }
    val assignableRoles = remember(actorRole) {
        UserRole.entries.filter { RbacEvaluator.canAssignRole(actorRole, null, it) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { OfflineBanner(visible = !isOnline) }
        item {
            SectionCard(title = "নতুন আমন্ত্রণ কোড তৈরি") {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("আমন্ত্রিত ইমেইল") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invite_email_input")
                )
                Spacer(Modifier.height(10.dp))
                Text("নির্ধারিত রোল:", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    assignableRoles.forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            onClick = { selectedRole = role },
                            label = { Text(role.displayNameBn) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onCreateInvitation(email, selectedRole); email = "" },
                    enabled = isOnline && email.contains("@"),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("create_invite_button")
                ) {
                    Text("নিরাপদ কোড তৈরি করুন (৭ দিন মেয়াদ)")
                }
                if (lastGeneratedCode != null) {
                    Spacer(Modifier.height(10.dp))
                    StatusBadge("একবারের কোড (নোট করে রাখুন): $lastGeneratedCode", BadgeTone.SUCCESS, icon = Icons.Rounded.CheckCircle)
                }
                if (statusMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(invitations, key = { it.codeHash }) { invite ->
            SectionCard(
                title = invite.invitedEmail,
                trailing = {
                    StatusBadge(
                        label = invite.parsedStatus.displayNameBn,
                        tone = when (invite.parsedStatus) {
                            InvitationStatus.OPEN -> BadgeTone.INFO
                            InvitationStatus.REDEEMED -> BadgeTone.SUCCESS
                            else -> BadgeTone.ERROR
                        }
                    )
                }
            ) {
                Text("রোল: ${invite.parsedRole.displayNameBn}", style = MaterialTheme.typography.bodySmall)
                Text("হ্যাশ: ${invite.codeHash.take(18)}…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (invite.parsedStatus == InvitationStatus.OPEN && isOnline) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { onRevoke(invite.codeHash) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("কোড বাতিল করুন")
                    }
                }
            }
        }
    }
}

@Composable
fun PendingRequestsScreen(
    requests: List<RegistrationRequestDto>,
    isOnline: Boolean,
    actorProfile: UserProfileDto? = null,
    onReview: (targetUid: String, role: UserRole, approve: Boolean) -> Unit,
    onDeleteRejected: (RegistrationRequestDto) -> Unit = {}
) {
    val pending = requests.filter { it.parsedStatus == RequestStatus.PENDING }
    val rejected = requests.filter { it.parsedStatus == RequestStatus.REJECTED }
    // Only a SUPER_ADMIN can purge stale requests, so the section is not rendered for anyone else.
    val canSeeRejected = actorProfile?.parsedRole == UserRole.SUPER_ADMIN
    var pendingPurge by remember { mutableStateOf<RegistrationRequestDto?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { OfflineBanner(visible = !isOnline) }
        if (pending.isEmpty()) {
            item { EmptyStateView("কোনো অপেক্ষমাণ আবেদন নেই", "নতুন নিবন্ধন আবেদন এলে এখানে দেখা যাবে।") }
        } else {
            items(pending, key = { it.uid }) { req ->
                val canReview = actorProfile == null || RbacEvaluator.canReviewRequest(
                    actor = actorProfile,
                    targetUid = req.uid,
                    requestedRole = req.parsedRole,
                    isOnline = isOnline
                )
                SectionCard(
                    title = req.displayName,
                    trailing = { StatusBadge(req.parsedRole.displayNameBn, BadgeTone.WARNING) }
                ) {
                    Text(req.email, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    if (canReview) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onReview(req.uid, req.parsedRole, true) },
                                enabled = isOnline,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("অনুমোদন") }
                            OutlinedButton(
                                onClick = { onReview(req.uid, req.parsedRole, false) },
                                enabled = isOnline,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("প্রত্যাখ্যান") }
                        }
                    } else {
                        StatusBadge("এই আবেদন পর্যালোচনার অনুমতি নেই", BadgeTone.ERROR)
                    }
                }
            }
        }
        if (canSeeRejected && rejected.isNotEmpty()) {
            item(key = "rejected_header") {
                SectionCard(title = "প্রত্যাখ্যাত আবেদন (পুনরায় আমন্ত্রণের পূর্বশর্ত)") {
                    Text(
                        "নিবন্ধন আবেদন অ্যাকাউন্ট অনুযায়ী (uid) সংরক্ষিত। প্রত্যাখ্যাত আবেদন রেখে একই Google অ্যাকাউন্টের জন্য নতুন আমন্ত্রণ কোড ব্যবহার করা যায় না — আবেদন মুছে ফেললে নতুন কোড তৈরি করা যাবে। এই কাজ অডিট লগে নথিভুক্ত হবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(rejected, key = { "rejected_${it.uid}" }) { req ->
                val canDelete = RbacEvaluator.canDeleteRegistrationRequest(actorProfile, req, isOnline)
                SectionCard(
                    title = req.displayName,
                    trailing = { StatusBadge(RequestStatus.REJECTED.displayNameBn, BadgeTone.ERROR) }
                ) {
                    Text(req.email, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    DestructiveButton(
                        label = "আবেদন মুছে ফেলুন",
                        onClick = { pendingPurge = req },
                        enabled = canDelete && isOnline,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        testTag = "purge_request_${req.uid}"
                    )
                }
            }
        }
    }

    pendingPurge?.let { req ->
        AppConfirmationDialog(
            title = "প্রত্যাখ্যাত আবেদন মুছে ফেলবেন?",
            message = "${req.displayName} (${req.email}) এর প্রত্যাখ্যাত আবেদন মুছে ফেলা হবে, যাতে তাকে নতুন আমন্ত্রণ কোড দেওয়া যায়। অ্যাকাউন্টের প্রোফাইল অপরিবর্তিত থাকবে।",
            confirmLabel = "মুছে ফেলুন",
            isDestructive = true,
            onConfirm = {
                pendingPurge = null
                onDeleteRejected(req)
            },
            onDismiss = { pendingPurge = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoleManagementScreen(
    actorProfile: UserProfileDto,
    users: List<UserProfileDto>,
    filterTargetUid: String? = null,
    isOnline: Boolean,
    onChangeRoleOrStatus: (UserProfileDto, UserRole, AccountStatus, String) -> Unit
) {
    val displayed = if (filterTargetUid != null) users.filter { it.uid == filterTargetUid } else users
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { OfflineBanner(visible = !isOnline) }
        items(displayed, key = { it.uid }) { user ->
            val canManage = actorProfile.uid != user.uid &&
                (!RbacEvaluator.isOwnerEmail(user.email) || RbacEvaluator.isOwnerEmail(actorProfile.email)) &&
                (actorProfile.parsedRole == UserRole.SUPER_ADMIN || user.parsedRole != UserRole.SUPER_ADMIN)
            SectionCard(
                title = user.displayName,
                trailing = { StatusBadge(user.parsedStatus.displayNameBn, BadgeTone.INFO) }
            ) {
                Text("${user.email}  •  বর্তমান রোল: ${user.parsedRole.displayNameBn}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                if (canManage) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UserRole.entries
                            .filter { RbacEvaluator.canAssignRole(actorProfile.parsedRole, user.parsedRole, it) }
                            .forEach { role ->
                                FilterChip(
                                    selected = user.parsedRole == role,
                                    enabled = isOnline,
                                    onClick = { onChangeRoleOrStatus(user, role, user.parsedStatus, "ROLE_CHANGED") },
                                    label = { Text(role.displayNameBn) }
                                )
                            }
                    }
                } else {
                    Text("এই ব্যবহারকারীর রোল পরিবর্তনের অনুমতি নেই।", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun PermissionMatrixScreen() {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(UserRole.entries, key = { it.name }) { role ->
            val perms = ROLE_PERMISSIONS[role].orEmpty()
            SectionCard(
                title = "${role.displayNameBn} (${role.name})",
                trailing = { StatusBadge("${HashUtils.toBengaliDigits(perms.size)}/${HashUtils.toBengaliDigits(Permission.entries.size)}", BadgeTone.INFO) }
            ) {
                perms.forEach { p ->
                    Text("• ${p.labelBn}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun AuditLogScreen(logs: List<AuditLogDto>, isOnline: Boolean) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { OfflineBanner(visible = !isOnline) }
        if (logs.isEmpty()) {
            item { EmptyStateView("কোনো অডিট রেকর্ড নেই", "প্রশাসনিক কার্যক্রম সম্পন্ন হলে অপরিবর্তনীয় লগ এখানে দেখাবে।") }
        } else {
            items(logs.size) { idx ->
                val log = logs[idx]
                SectionCard(
                    title = log.action,
                    trailing = {
                        StatusBadge(
                            label = log.result,
                            tone = if (log.result == "SUCCESS") BadgeTone.SUCCESS else BadgeTone.ERROR
                        )
                    }
                ) {
                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    Text("Actor: ${log.actorUid.take(12)}…  →  Target: ${log.targetUid.take(12)}…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (log.timestamp != null) {
                        Text(HashUtils.formatTimestampBn(log.timestamp.toDate().time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (idx < logs.lastIndex) HorizontalDivider()
            }
        }
    }
}

@Composable
fun AccountActionListScreen(
    actorProfile: UserProfileDto,
    users: List<UserProfileDto>,
    isRevocation: Boolean,
    isOnline: Boolean,
    onAction: (UserProfileDto, AccountStatus) -> Unit
) {
    val targetStatus = if (isRevocation) AccountStatus.REVOKED else AccountStatus.SUSPENDED
    val title = if (isRevocation) "অ্যাকাউন্ট বাতিল (REVOKE)" else "অ্যাকাউন্ট স্থগিত (SUSPEND)"
    val buttonLabel = if (isRevocation) "বাতিল করুন" else "স্থগিত করুন"
    var pendingTarget by remember { mutableStateOf<Pair<UserProfileDto, AccountStatus>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { OfflineBanner(visible = !isOnline) }
        item {
            SectionCard(title = title) {
                Text(
                    "নিরাপত্তা নোট: অফলাইন ডিভাইসে পূর্বের ক্যাশড অনুমতি সর্বোচ্চ ৭ দিন পর্যন্ত বলবৎ থাকতে পারে; ডিভাইস অনলাইনে ফিরলে সাথে সাথে প্রোফাইল পুনরায় যাচাই হয়ে নতুন অবস্থা কার্যকর হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(users.filter { it.uid != actorProfile.uid }, key = { it.uid }) { user ->
            val canAct = RbacEvaluator.canModifyUser(
                actor = actorProfile,
                target = user,
                newRole = user.parsedRole,
                newStatus = targetStatus,
                isOnline = isOnline
            )
            val isProtectedOwner = RbacEvaluator.isOwnerEmail(user.email)
            SectionCard(
                title = user.displayName,
                trailing = { StatusBadge(user.parsedStatus.displayNameBn, BadgeTone.WARNING) }
            ) {
                Text("${user.email} • ${user.parsedRole.displayNameBn}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                if (isProtectedOwner && !RbacEvaluator.isOwnerEmail(actorProfile.email)) {
                    StatusBadge("মূল মালিক (সুরক্ষিত অ্যাকাউন্ট)", BadgeTone.INFO)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DestructiveButton(
                            label = buttonLabel,
                            onClick = { pendingTarget = user to targetStatus },
                            enabled = canAct && user.parsedStatus != targetStatus,
                            modifier = Modifier.weight(1f),
                            testTag = "admin_action_${user.uid}"
                        )
                        if (user.parsedStatus != AccountStatus.ACTIVE && RbacEvaluator.canModifyUser(actorProfile, user, user.parsedRole, AccountStatus.ACTIVE, isOnline)) {
                            OutlinedButton(
                                onClick = { pendingTarget = user to AccountStatus.ACTIVE },
                                enabled = isOnline,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("পুনঃসক্রিয়") }
                        }
                    }
                }
            }
        }
    }

    pendingTarget?.let { (user, status) ->
        val destructive = status != AccountStatus.ACTIVE
        AppConfirmationDialog(
            title = if (destructive) "$buttonLabel নিশ্চিত করবেন?" else "পুনঃসক্রিয় নিশ্চিত করবেন?",
            message = "${user.displayName} (${user.email}) এর অবস্থা ‘${status.displayNameBn}’ করা হবে এবং অডিট লগে নথিভুক্ত থাকবে।",
            confirmLabel = if (destructive) buttonLabel else "পুনঃসক্রিয় করুন",
            isDestructive = destructive,
            onConfirm = {
                pendingTarget = null
                onAction(user, status)
            },
            onDismiss = { pendingTarget = null }
        )
    }
}
