package com.example.core.security

import android.content.Context
import android.net.Uri
import com.example.core.common.HashUtils
import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.BackupMetadataEntity
import com.example.core.database.WardDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class BackupPreview(
    val uri: Uri,
    val fileName: String,
    val formatVersion: Int,
    val exportedAt: Long,
    val recordCount: Int,
    val areaCount: Int,
    val sha256Verified: Boolean,
    val decryptedPayload: String
)

/**
 * Local-only encrypted backup & 9-step transactional restore engine.
 * Strictly zero cloud/Firebase Storage uploads.
 */
class BackupManager(
    private val context: Context,
    private val db: WardDatabase,
    private val cryptoManager: BackupCipher = CryptoManager()
) {
    private val backupDir: File
        get() = File(context.filesDir, "backups").apply { mkdirs() }

    suspend fun createEncryptedBackup(isSafetyBackup: Boolean = false): Result<BackupMetadataEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val areas = db.areaDao().getAreasOnce()
                val records = db.recordDao().getAllOnce()

                val root = JSONObject().apply {
                    put("magic", BACKUP_MAGIC)
                    put("formatVersion", CURRENT_FORMAT_VERSION)
                    put("exportedAt", System.currentTimeMillis())
                    put("areas", JSONArray().apply {
                        areas.forEach { a ->
                            put(JSONObject().apply {
                                put("areaCode", a.areaCode)
                                put("nameBn", a.nameBn)
                                put("wardNo", a.wardNo)
                                put("descriptionBn", a.descriptionBn)
                                put("parentAreaCode", a.parentAreaCode ?: "")
                                put("isMainArea", a.isMainArea)
                            })
                        }
                    })
                    put("records", JSONArray().apply {
                        records.forEach { r ->
                            put(JSONObject().apply {
                                put("serialCode", r.serialCode)
                                put("fullNameBn", r.fullNameBn)
                                put("guardianNameBn", r.guardianNameBn)
                                put("fatherNameBn", r.fatherNameBn)
                                put("motherNameBn", r.motherNameBn)
                                put("addressBn", r.addressBn)
                                put("wardNumber", r.wardNumber)
                                put("gender", r.gender)
                                put("pollingCentreName", r.pollingCentreName)
                                put("verificationStatus", r.verificationStatus)
                                put("dataSource", r.dataSource)
                                put("importDate", r.importDate)
                                put("areaCode", areas.firstOrNull { it.id == r.areaId }?.areaCode ?: "W6")
                                put("areaNameBn", r.areaNameBn)
                                put("householdNo", r.householdNo)
                                put("referenceMasked", r.referenceMasked)
                                put("administrativeNote", r.administrativeNote)
                                put("sourceDocumentName", r.sourceDocumentName)
                                put("sourcePage", r.sourcePage)
                                put("confidence", r.confidence.toDouble())
                                put("isSynthetic", r.isSynthetic)
                            })
                        }
                    })
                }

                val plainBytes = root.toString().toByteArray(Charsets.UTF_8)
                val encryptedBytes = cryptoManager.encrypt(plainBytes)
                val checksum = HashUtils.sha256HexBytes(encryptedBytes)

                val envelope = JSONObject().apply {
                    put("magic", ENVELOPE_MAGIC)
                    put("version", CURRENT_FORMAT_VERSION)
                    put("algorithm", "AES-256-GCM")
                    put("sha256", checksum)
                    put("payload", android.util.Base64.encodeToString(encryptedBytes, android.util.Base64.NO_WRAP))
                }

                val prefix = if (isSafetyBackup) "safety_backup_" else "ward6_backup_"
                val fileName = "${prefix}${System.currentTimeMillis()}.w6bak"
                val outFile = File(backupDir, fileName)
                outFile.writeText(envelope.toString(), Charsets.UTF_8)

                val meta = BackupMetadataEntity(
                    fileName = fileName,
                    localPath = outFile.absolutePath,
                    formatVersion = CURRENT_FORMAT_VERSION,
                    recordCount = records.size,
                    sizeBytes = outFile.length(),
                    sha256Checksum = checksum,
                    isSafetyBackup = isSafetyBackup
                )
                val id = db.backupDao().insert(meta)
                meta.copy(id = id)
            }
        }

    suspend fun inspectBackupFile(file: File): Result<BackupPreview> =
        inspectBackupBytes(Uri.fromFile(file), file.name, file.readBytes())

    suspend fun inspectBackupUri(uri: Uri, displayName: String): Result<BackupPreview> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("ব্যাকআপ ফাইলটি পড়া যায়নি।")
                inspectBackupBytes(uri, displayName, bytes).getOrThrow()
            }
        }

    private suspend fun inspectBackupBytes(
        uri: Uri,
        fileName: String,
        rawBytes: ByteArray
    ): Result<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val envelopeText = String(rawBytes, Charsets.UTF_8)
            val envelope = JSONObject(envelopeText)
            require(envelope.optString("magic") == ENVELOPE_MAGIC) {
                "অবৈধ ব্যাকআপ ফরম্যাট।"
            }
            val version = envelope.optInt("version", -1)
            require(version == CURRENT_FORMAT_VERSION) {
                "অসমর্থিত ব্যাকআপ সংস্করণ: v$version"
            }
            val expectedHash = envelope.optString("sha256")
            val payloadBase64 = envelope.optString("payload")
            val encryptedBytes = android.util.Base64.decode(payloadBase64, android.util.Base64.NO_WRAP)
            val actualHash = HashUtils.sha256HexBytes(encryptedBytes)
            val hashesMatch = expectedHash.isNotBlank() && MessageDigest.isEqual(
                expectedHash.lowercase().toByteArray(Charsets.US_ASCII),
                actualHash.lowercase().toByteArray(Charsets.US_ASCII)
            )
            require(hashesMatch) {
                "ব্যাকআপ ফাইলটির অখণ্ডতা (SHA-256) যাচাই ব্যর্থ হয়েছে।"
            }

            val decryptedBytes = cryptoManager.decrypt(encryptedBytes)
            val json = JSONObject(String(decryptedBytes, Charsets.UTF_8))
            require(json.optString("magic") == BACKUP_MAGIC) {
                "ডিক্রিপ্টেড ডেটা ফরম্যাট সঠিক নয়।"
            }
            val areas = json.getJSONArray("areas")
            val records = json.getJSONArray("records")
            BackupPreview(
                uri = uri,
                fileName = fileName,
                formatVersion = version,
                exportedAt = json.optLong("exportedAt", System.currentTimeMillis()),
                recordCount = records.length(),
                areaCount = areas.length(),
                sha256Verified = true,
                decryptedPayload = json.toString()
            )
        }
    }

    /**
     * Executes Steps 7-9 of the Restore workflow:
     * creates a local safety backup, restores transactionally, and verifies row counts.
     */
    suspend fun restoreFromPreview(preview: BackupPreview, actorUid: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(preview.sha256Verified) { "যাচাইকৃত ব্যাকআপ ছাড়া রিস্টোর করা যাবে না।" }
                createEncryptedBackup(isSafetyBackup = true).getOrThrow()

                val json = JSONObject(preview.decryptedPayload)
                val areasJson = json.getJSONArray("areas")
                val recordsJson = json.getJSONArray("records")

                db.withTransaction {
                    db.recordDao().clearAll()
                    val areaList = mutableListOf<AreaConfigurationEntity>()
                    for (i in 0 until areasJson.length()) {
                        val o = areasJson.getJSONObject(i)
                        areaList.add(
                            AreaConfigurationEntity(
                                areaCode = o.getString("areaCode"),
                                nameBn = o.getString("nameBn"),
                                wardNo = o.optString("wardNo", "৬ নং ওয়ার্ড"),
                                descriptionBn = o.optString("descriptionBn", ""),
                                parentAreaCode = o.optString("parentAreaCode", "").ifBlank { null },
                                isMainArea = o.optBoolean("isMainArea", o.getString("areaCode") == "W6")
                            )
                        )
                    }
                    db.areaDao().insertAll(areaList)
                    val areaIdMap = db.areaDao().getAreasOnce().associate { it.areaCode to it.id }

                    val recordList = mutableListOf<AuthorizedRecordEntity>()
                    for (i in 0 until recordsJson.length()) {
                        val o = recordsJson.getJSONObject(i)
                        val areaCode = o.optString("areaCode", "W6")
                        val areaId = areaIdMap[areaCode] ?: areaIdMap.values.first()
                        recordList.add(
                            AuthorizedRecordEntity(
                                serialCode = o.getString("serialCode"),
                                fullNameBn = o.getString("fullNameBn"),
                                guardianNameBn = o.getString("guardianNameBn"),
                                fatherNameBn = o.optString("fatherNameBn", o.getString("guardianNameBn")),
                                motherNameBn = o.optString("motherNameBn", ""),
                                addressBn = o.optString("addressBn", o.getString("householdNo")),
                                wardNumber = o.optString("wardNumber", "৬ নং ওয়ার্ড"),
                                gender = o.optString("gender", "UNKNOWN"),
                                pollingCentreName = o.optString("pollingCentreName", ""),
                                verificationStatus = o.optString("verificationStatus", "PENDING_REVIEW"),
                                dataSource = o.optString("dataSource", "MANUAL_ENTRY"),
                                importDate = o.optLong("importDate", 0L),
                                areaId = areaId,
                                areaNameBn = o.getString("areaNameBn"),
                                householdNo = o.getString("householdNo"),
                                referenceMasked = o.getString("referenceMasked"),
                                administrativeNote = o.optString("administrativeNote", ""),
                                sourceDocumentName = o.optString("sourceDocumentName", "রিস্টোরকৃত ব্যাকআপ"),
                                sourcePage = o.optInt("sourcePage", 1),
                                confidence = o.optDouble("confidence", 1.0).toFloat(),
                                isSynthetic = o.optBoolean("isSynthetic", false),
                                createdByUid = actorUid
                            )
                        )
                    }
                    db.recordDao().insertAll(recordList)
                    db.areaDao().refreshAreaCounts()
                    db.areaDao().refreshMainAreaTotal()
                }

                val restoredCount = db.recordDao().getAllOnce().size
                require(restoredCount == preview.recordCount) {
                    "রিস্টোর পরবর্তী রেকর্ড সংখ্যা মেলেনি ($restoredCount != ${preview.recordCount})।"
                }
                restoredCount
            }
        }

    companion object {
        const val ENVELOPE_MAGIC = "WVS_ENC_ENVELOPE"
        const val BACKUP_MAGIC = "WVS_LOCAL_DATA"
        const val CURRENT_FORMAT_VERSION = 1
    }
}
