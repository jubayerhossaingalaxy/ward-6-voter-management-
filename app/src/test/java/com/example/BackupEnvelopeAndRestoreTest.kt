package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.security.BackupCipher
import com.example.core.security.BackupManager
import com.example.core.database.WardDatabase
import com.example.data.repository.LocalWardRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/**
 * BAK-01: verifies the AES-256-GCM backup envelope, SHA-256 integrity check and the 9-step restore
 * on real Room SQLite. The Android Keystore cannot be created on a JVM, so the same wire format is
 * exercised with a software AES-256-GCM key injected through [BackupCipher]; the Keystore-backed
 * [com.example.core.security.CryptoManager] itself remains a device test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupEnvelopeAndRestoreTest {

    /** Same wire format as CryptoManager: [1-byte IV length][12-byte IV][ciphertext + 16-byte tag]. */
    private class SoftwareAesGcmCipher : BackupCipher {
        private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

        override fun encrypt(plaintext: ByteArray): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext)
            return byteArrayOf(iv.size.toByte()) + iv + ciphertext
        }

        override fun decrypt(payload: ByteArray): ByteArray {
            val ivLength = payload[0].toInt() and 0xFF
            val iv = payload.copyOfRange(1, 1 + ivLength)
            val ciphertext = payload.copyOfRange(1 + ivLength, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            return cipher.doFinal(ciphertext)
        }
    }

    private lateinit var db: WardDatabase
    private lateinit var repo: LocalWardRepository
    private lateinit var context: Context
    private lateinit var cipher: SoftwareAesGcmCipher
    private lateinit var backupManager: BackupManager

    private fun sampleRecord(serial: String, name: String, gender: String, areaId: Long, areaName: String) =
        AuthorizedRecordEntity(
            serialCode = serial,
            fullNameBn = name,
            guardianNameBn = "নমুনা অভিভাবক",
            fatherNameBn = "নমুনা পিতা",
            motherNameBn = "নমুনা মাতা",
            addressBn = "নমুনা ঠিকানা $serial",
            wardNumber = "৬ নং ওয়ার্ড",
            gender = gender,
            pollingCentreName = "নমুনা কেন্দ্র",
            verificationStatus = "VERIFIED",
            dataSource = "MANUAL_ENTRY",
            importDate = 1_700_000_000_000L,
            areaId = areaId,
            areaNameBn = areaName,
            householdNo = "H-$serial",
            referenceMasked = "***-****-${serial.takeLast(4).padStart(4, '0')}",
            administrativeNote = "নমুনা নোট",
            sourceDocumentName = "source.pdf",
            sourcePage = 3,
            confidence = 0.9f
        )

    @Before
    fun setup() {
        runBlocking {
            context = ApplicationProvider.getApplicationContext()
            db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java).allowMainThreadQueries().build()
            repo = LocalWardRepository(db)
            repo.ensureProductionAreasInitialized()
            // one key per test: every BackupManager in the test must decrypt what the others wrote
            cipher = SoftwareAesGcmCipher()
            backupManager = BackupManager(context, db, cipher)
            // Robolectric keeps filesDir between tests inside the same JVM; start clean
            File(context.filesDir, "backups").deleteRecursively()
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun encryptedBackup_envelopeIsCiphertextAndInspectionVerifiesSha256() = runBlocking {
        val areaId = repo.getAreasOnce().first { it.areaCode == "W6-PODUGHAR" }.id
        repo.upsertRecord(sampleRecord("B-0001", "নমুনা ব্যক্তি এক", "MALE", areaId, "পদুঘর"), "u_admin")
        repo.upsertRecord(sampleRecord("B-0002", "নমুনা ব্যক্তি দুই", "FEMALE", areaId, "পদুঘর"), "u_admin")

        val meta = backupManager.createEncryptedBackup().getOrThrow()
        val file = File(meta.localPath)
        assertTrue("backup file must exist in filesDir/backups", file.exists())
        assertTrue(file.absolutePath.contains("/files/backups/"))
        assertTrue(file.name.startsWith("ward6_backup_") && file.name.endsWith(".w6bak"))
        assertEquals(2, meta.recordCount)
        assertEquals(2, db.recordDao().getAllOnce().size)

        val raw = file.readText()
        // Ciphertext only: no plaintext field names, values or JSON braces from the payload
        listOf("নমুনা ব্যক্তি এক", "fullNameBn", "referenceMasked", "WVS_LOCAL_DATA", "H-B-0001").forEach {
            assertFalse("plaintext '$it' leaked into the backup file", raw.contains(it))
        }
        val envelope = JSONObject(raw)
        assertEquals(BackupManager.ENVELOPE_MAGIC, envelope.getString("magic"))
        assertEquals(BackupManager.CURRENT_FORMAT_VERSION, envelope.getInt("version"))
        assertEquals("AES-256-GCM", envelope.getString("algorithm"))
        assertEquals(64, envelope.getString("sha256").length)
        assertEquals(com.example.core.common.HashUtils.sha256HexBytes(
            android.util.Base64.decode(envelope.getString("payload"), android.util.Base64.NO_WRAP)
        ), envelope.getString("sha256"))

        // Step 5/6 of the restore workflow: inspect decrypts and verifies the envelope
        val preview = backupManager.inspectBackupFile(file).getOrThrow()
        assertTrue(preview.sha256Verified)
        assertEquals(2, preview.recordCount)
        assertEquals(repo.getAreasOnce().size, preview.areaCount)
        assertEquals(BackupManager.CURRENT_FORMAT_VERSION, preview.formatVersion)
        assertTrue(preview.decryptedPayload.contains("নমুনা ব্যক্তি এক"))
    }

    @Test
    fun integrity_tamperedPayloadOrChecksumIsRejectedBeforeDecryption() = runBlocking {
        val areaId = repo.getAreasOnce().first { it.areaCode == "W6-ULAK" }.id
        repo.upsertRecord(sampleRecord("B-0100", "নমুনা ব্যক্তি", "MALE", areaId, "উলাক"), "u_admin")
        val meta = backupManager.createEncryptedBackup().getOrThrow()
        val original = File(meta.localPath).readText()

        // 1) flip one base64 character in the middle of the payload -> SHA-256 mismatch
        val envelope = JSONObject(original)
        val payload = envelope.getString("payload")
        val idx = payload.length / 2
        val flipped = payload.substring(0, idx) + (if (payload[idx] == 'A') 'B' else 'A') + payload.substring(idx + 1)
        val tamperedPayload = JSONObject(original).put("payload", flipped).toString()
        val tamperedPayloadResult = backupManager.inspectBackupFile(File(context.filesDir, "backups/x1.w6bak").apply { writeText(tamperedPayload) })
        assertTrue(tamperedPayloadResult.isFailure)
        assertTrue(tamperedPayloadResult.exceptionOrNull()!!.message!!.contains("SHA-256"))

        // 2) alter the recorded checksum -> mismatch
        val tamperedHash = JSONObject(original).put("sha256", "0".repeat(64)).toString()
        val tamperedHashResult = backupManager.inspectBackupFile(File(context.filesDir, "backups/x2.w6bak").apply { writeText(tamperedHash) })
        assertTrue(tamperedHashResult.isFailure)
        assertTrue(tamperedHashResult.exceptionOrNull()!!.message!!.contains("SHA-256"))

        // 3) wrong magic / unknown version are rejected before any crypto
        val badMagic = backupManager.inspectBackupFile(File(context.filesDir, "backups/x3.w6bak").apply { writeText(JSONObject(original).put("magic", "NOPE").toString()) })
        assertTrue(badMagic.isFailure && badMagic.exceptionOrNull()!!.message!!.contains("অবৈধ ব্যাকআপ"))
        val badVersion = backupManager.inspectBackupFile(File(context.filesDir, "backups/x4.w6bak").apply { writeText(JSONObject(original).put("version", 99).toString()) })
        assertTrue(badVersion.isFailure && badVersion.exceptionOrNull()!!.message!!.contains("সংস্করণ"))

        // 4) a verified checksum but a validly re-encoded, modified payload (GCM tag must fail)
        val envelopeBytes = android.util.Base64.decode(payload, android.util.Base64.NO_WRAP)
        envelopeBytes[envelopeBytes.size - 1] = (envelopeBytes[envelopeBytes.size - 1].toInt() xor 0x01).toByte()
        val rehashed = JSONObject(original)
            .put("payload", android.util.Base64.encodeToString(envelopeBytes, android.util.Base64.NO_WRAP))
            .put("sha256", com.example.core.common.HashUtils.sha256HexBytes(envelopeBytes))
            .toString()
        val gcmResult = backupManager.inspectBackupFile(File(context.filesDir, "backups/x5.w6bak").apply { writeText(rehashed) })
        assertTrue("GCM authentication must reject a modified ciphertext", gcmResult.isFailure)

        // the untouched file still verifies
        assertTrue(backupManager.inspectBackupFile(File(meta.localPath)).isSuccess)
    }

    @Test
    fun restore_replacesRecordsKeepsAllV3FieldsAndCreatesSafetyBackupFirst() = runBlocking {
        val podughar = repo.getAreasOnce().first { it.areaCode == "W6-PODUGHAR" }.id
        val barikhali = repo.getAreasOnce().first { it.areaCode == "W6-BARIKHALI" }.id
        repo.upsertRecord(sampleRecord("R-0001", "নমুনা রেকর্ড এক", "MALE", podughar, "পদুঘর"), "u_admin")
        repo.upsertRecord(sampleRecord("R-0002", "নমুনা রেকর্ড দুই", "FEMALE", barikhali, "বাড়ীখালী"), "u_admin")

        val backupManagerForRestore = BackupManager(context, db, cipher)
        val meta = backupManagerForRestore.createEncryptedBackup().getOrThrow()
        val preview = backupManagerForRestore.inspectBackupFile(File(meta.localPath)).getOrThrow()

        // Diverge the live database (as if a bad edit happened after the backup)
        val first = db.recordDao().getAllOnce().first { it.serialCode == "R-0001" }
        db.recordDao().deleteById(first.id)
        repo.upsertRecord(sampleRecord("R-0003", "পরিবর্তিত রেকর্ড", "OTHER", podughar, "পদুঘর"), "u_admin")
        assertEquals(2, db.recordDao().getAllOnce().size)

        val restored = backupManagerForRestore.restoreFromPreview(preview, "u_restorer").getOrThrow()
        assertEquals(2, restored)
        val after = db.recordDao().getAllOnce().sortedBy { it.serialCode }
        assertEquals(listOf("R-0001", "R-0002"), after.map { it.serialCode })
        val one = after[0]
        assertEquals("নমুনা পিতা", one.fatherNameBn)
        assertEquals("নমুনা মাতা", one.motherNameBn)
        assertEquals("নমুনা ঠিকানা R-0001", one.addressBn)
        assertEquals("MALE", one.gender)
        assertEquals("নমুনা কেন্দ্র", one.pollingCentreName)
        assertEquals("VERIFIED", one.verificationStatus)
        assertEquals(1_700_000_000_000L, one.importDate)
        assertEquals("***-****-0001", one.referenceMasked)
        assertEquals(3, one.sourcePage)
        assertEquals("u_restorer", one.createdByUid)
        assertEquals(podughar, one.areaId)

        // Step 7: a safety backup of the pre-restore state was created before the replace
        val backups = db.backupDao().observeBackups().first()
        val safety = backups.filter { it.isSafetyBackup }
        assertEquals(1, safety.size)
        assertTrue(safety.single().fileName.startsWith("safety_backup_"))
        assertEquals("pre-restore state had 2 records", 2, safety.single().recordCount)
        val safetyPreview = backupManagerForRestore.inspectBackupFile(File(safety.single().localPath)).getOrThrow()
        assertTrue(safetyPreview.sha256Verified)
        assertTrue("safety backup holds the pre-restore content", safetyPreview.decryptedPayload.contains("পরিবর্তিত রেকর্ড"))
        assertFalse(safetyPreview.decryptedPayload.contains("R-0001"))

        // Unverified previews are refused
        val refused = backupManagerForRestore.restoreFromPreview(preview.copy(sha256Verified = false), "u_admin")
        assertTrue(refused.isFailure)
        assertEquals(2, db.recordDao().getAllOnce().size)
    }
}
