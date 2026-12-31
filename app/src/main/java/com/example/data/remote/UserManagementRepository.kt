package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.core.common.HashUtils
import com.example.domain.model.AccountStatus
import com.example.domain.model.AuditLogDto
import com.example.domain.model.InvitationDto
import com.example.domain.model.InvitationStatus
import com.example.domain.model.RegistrationRequestDto
import com.example.domain.model.RequestStatus
import com.example.domain.model.UserProfileDto
import com.example.domain.model.UserRole
import com.example.domain.usecase.RbacEvaluator
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

/**
 * Cloud Firestore repository strictly limited to user-management metadata:
 * users, invitations (SHA-256 hashed), registrationRequests, and immutable auditLogs.
 * NEVER stores voter records, PDFs, or personal documents.
 */
class UserManagementRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("অনুগ্রহ করে প্রথমে Google অ্যাকাউন্টে সাইন ইন করুন।")
    }

    fun observeOwnProfile(uid: String): Flow<UserProfileDto?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeAllUsers(actorUid: String): Flow<List<UserProfileDto>> = flow {
        if (actorUid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.parsedRole.rank }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "users", actorUid)
                    throw error
                }
        )
    }

    fun observeInvitations(actorUid: String): Flow<List<InvitationDto>> = flow {
        if (actorUid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("invitations")
                .snapshots()
                .map { snap ->
                    snap.toObjects(InvitationDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "invitations", actorUid)
                    throw error
                }
        )
    }

    fun observeRegistrationRequests(actorUid: String): Flow<List<RegistrationRequestDto>> = flow {
        if (actorUid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("registrationRequests")
                .snapshots()
                .map { snap ->
                    snap.toObjects(RegistrationRequestDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "registrationRequests", actorUid)
                    throw error
                }
        )
    }

    fun observeAuditLogs(actorUid: String): Flow<List<AuditLogDto>> = flow {
        if (actorUid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("auditLogs")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AuditLogDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "auditLogs", actorUid)
                    throw error
                }
        )
    }

    suspend fun bootstrapOrFetchOwnProfile(): Result<UserProfileDto?> {
        val currentUser = auth.currentUser ?: return Result.success(null)
        val uid = currentUser.uid
        val email = currentUser.email.orEmpty().lowercase()
        val displayName = (currentUser.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@"))
            .take(80)
        val docPath = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                Result.success(
                    snap.toObject(UserProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                )
            } else if (currentUser.isEmailVerified && email == RbacEvaluator.OWNER_BOOTSTRAP_EMAIL) {
                val payload = mapOf(
                    "uid" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "role" to UserRole.SUPER_ADMIN.name,
                    "status" to AccountStatus.ACTIVE.name,
                    "permissionVersion" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                writeAuditLog(uid, uid, "SUPER_ADMIN_BOOTSTRAP", "SUCCESS", "Initial owner SUPER_ADMIN bootstrapped")
                Result.success(
                    UserProfileDto(
                        uid = uid,
                        displayName = displayName,
                        email = email,
                        role = UserRole.SUPER_ADMIN.name,
                        status = AccountStatus.ACTIVE.name,
                        permissionVersion = 1L
                    )
                )
            } else {
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun createInvitation(
        invitedEmail: String,
        assignedRole: UserRole,
        validDays: Int = 7
    ): Result<String> {
        val docPath = "invitations"
        return try {
            val actorUid = requireUserId()
            val normalizedEmail = invitedEmail.trim().lowercase()
            require(normalizedEmail.contains("@") && normalizedEmail.length in 5..160) {
                "সঠিক ইমেইল ঠিকানা লিখুন।"
            }
            val plainCode = HashUtils.generateInvitationCode()
            val codeHash = HashUtils.sha256Hex(plainCode)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + validDays * 86_400_000L))
            val payload = mapOf(
                "codeHash" to codeHash,
                "invitedEmail" to normalizedEmail,
                "assignedRole" to assignedRole.name,
                "createdBy" to actorUid,
                "status" to InvitationStatus.OPEN.name,
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("invitations").document(codeHash).set(payload).await()
            writeAuditLog(
                actorUid = actorUid,
                targetUid = normalizedEmail.take(40).replace("@", "_").replace(".", "_"),
                action = "INVITATION_CREATED",
                result = "SUCCESS",
                summary = "Role ${assignedRole.name} invitation issued"
            )
            Result.success(plainCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun revokeInvitation(codeHash: String): Result<Unit> {
        val docPath = "invitations/$codeHash"
        return try {
            val actorUid = requireUserId()
            db.collection("invitations").document(codeHash).update(
                mapOf(
                    "status" to InvitationStatus.REVOKED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(actorUid, codeHash.take(24), "INVITATION_REVOKED", "SUCCESS", "Invitation revoked")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun redeemInvitationAndSubmitRequest(
        rawCode: String,
        displayName: String
    ): Result<RegistrationRequestDto> {
        val normalizedCode = HashUtils.normalizeInvitationCode(rawCode)
        val codeHash = HashUtils.sha256Hex(normalizedCode)
        val docPath = "invitations/$codeHash"
        return try {
            val currentUser = auth.currentUser ?: error("প্রথমে সাইন ইন করুন।")
            val uid = currentUser.uid
            val email = currentUser.email.orEmpty().lowercase()
            require(currentUser.isEmailVerified) { "আগে ইমেইল যাচাই সম্পন্ন করুন।" }
            val safeName = displayName.trim().ifBlank { email.substringBefore("@") }.take(80)

            val inviteRef = db.collection("invitations").document(codeHash)
            val reqRef = db.collection("registrationRequests").document(uid)
            val userRef = db.collection("users").document(uid)

            val requestedRole = db.runTransaction { tx ->
                val inviteSnap = tx.get(inviteRef)
                require(inviteSnap.exists()) { "আমন্ত্রণ কোডটি সঠিক নয়।" }
                val invitedEmail = inviteSnap.getString("invitedEmail").orEmpty().lowercase()
                val status = inviteSnap.getString("status").orEmpty()
                val expiresAt = inviteSnap.getTimestamp("expiresAt")
                val roleRaw = inviteSnap.getString("assignedRole") ?: UserRole.VIEWER.name
                require(invitedEmail == email) { "এই আমন্ত্রণ কোডটি আপনার ইমেইলের জন্য নয়।" }
                require(status == InvitationStatus.OPEN.name) { "এই আমন্ত্রণ কোডটি আগে ব্যবহৃত বা বাতিল হয়েছে।" }
                require(expiresAt != null && expiresAt.toDate().after(Date())) { "আমন্ত্রণ কোডের মেয়াদ শেষ হয়েছে।" }

                tx.update(
                    inviteRef,
                    mapOf(
                        "status" to InvitationStatus.REDEEMED.name,
                        "redeemedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val existingUser = tx.get(userRef)
                if (!existingUser.exists()) {
                    tx.set(
                        userRef,
                        mapOf(
                            "uid" to uid,
                            "displayName" to safeName,
                            "email" to email,
                            "role" to UserRole.VIEWER.name,
                            "status" to AccountStatus.PENDING.name,
                            "permissionVersion" to 1L,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    reqRef,
                    mapOf(
                        "uid" to uid,
                        "email" to email,
                        "displayName" to safeName,
                        "invitationHash" to codeHash,
                        "requestedRole" to roleRaw,
                        "status" to RequestStatus.PENDING.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                roleRaw
            }.await()

            writeAuditLog(uid, uid, "REGISTRATION_SUBMITTED", "SUCCESS", "Invitation redeemed for $requestedRole")
            Result.success(
                RegistrationRequestDto(
                    uid = uid,
                    email = email,
                    displayName = safeName,
                    invitationHash = codeHash,
                    requestedRole = requestedRole,
                    status = RequestStatus.PENDING.name
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun reviewRegistrationRequest(
        targetUid: String,
        approvedRole: UserRole,
        approve: Boolean,
        notes: String = ""
    ): Result<Unit> {
        val docPath = "registrationRequests/$targetUid"
        return try {
            val actorUid = requireUserId()
            val reqRef = db.collection("registrationRequests").document(targetUid)
            val userRef = db.collection("users").document(targetUid)

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val currentVersion = userSnap.getLong("permissionVersion") ?: 1L
                tx.update(
                    reqRef,
                    mapOf(
                        "status" to if (approve) RequestStatus.APPROVED.name else RequestStatus.REJECTED.name,
                        "reviewedBy" to actorUid,
                        "notes" to notes.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    userRef,
                    mapOf(
                        "role" to if (approve) approvedRole.name else UserRole.VIEWER.name,
                        "status" to if (approve) AccountStatus.ACTIVE.name else AccountStatus.REJECTED.name,
                        "approvedBy" to actorUid,
                        "approvedAt" to FieldValue.serverTimestamp(),
                        "permissionVersion" to currentVersion + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            writeAuditLog(
                actorUid = actorUid,
                targetUid = targetUid,
                action = if (approve) "USER_APPROVED" else "USER_REJECTED",
                result = "SUCCESS",
                summary = if (approve) "Approved as ${approvedRole.name}" else "Registration rejected"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * LC-07: purges a REJECTED `registrationRequests/{uid}` document so the same Google account
     * can redeem a brand-new invitation (requests are keyed by uid, so the stale document would
     * otherwise block re-registration). `firestore.rules` permits this only for an active SUPER_ADMIN.
     */
    suspend fun deleteRegistrationRequest(targetUid: String, requestStatus: String): Result<Unit> {
        val docPath = "registrationRequests/$targetUid"
        return try {
            val actorUid = requireUserId()
            require(requestStatus == RequestStatus.REJECTED.name) {
                "শুধুমাত্র প্রত্যাখ্যাত আবেদন মুছে ফেলা যায়।"
            }
            db.collection("registrationRequests").document(targetUid).delete().await()
            writeAuditLog(actorUid, targetUid, "REJECTED_REQUEST_PURGED", "SUCCESS", "Rejected registration request removed to allow re-invitation")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateUserRoleOrStatus(
        targetUid: String,
        newRole: UserRole,
        newStatus: AccountStatus,
        currentPermissionVersion: Long,
        actionLabel: String
    ): Result<Unit> {
        val docPath = "users/$targetUid"
        return try {
            val actorUid = requireUserId()
            db.collection("users").document(targetUid).update(
                mapOf(
                    "role" to newRole.name,
                    "status" to newStatus.name,
                    "permissionVersion" to currentPermissionVersion + 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                actorUid = actorUid,
                targetUid = targetUid,
                action = actionLabel,
                result = "SUCCESS",
                summary = "Role=${newRole.name}, Status=${newStatus.name}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateOwnDisplayName(newName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Signed out"))
        val safeName = newName.trim().take(80)
        if (safeName.isBlank()) return Result.failure(IllegalArgumentException("নাম খালি রাখা যাবে না।"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    private suspend fun writeAuditLog(
        actorUid: String,
        targetUid: String,
        action: String,
        result: String,
        summary: String
    ) {
        runCatching {
            val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(24)}"
            db.collection("auditLogs").document(eventId).set(
                mapOf(
                    "actorUid" to actorUid,
                    "targetUid" to targetUid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128),
                    "action" to action.take(80),
                    "result" to result,
                    "summary" to summary.take(240),
                    "timestamp" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure { e ->
            if (e is CancellationException) throw e
            handleFirestoreError(e, OperationType.CREATE, "auditLogs")
        }
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
