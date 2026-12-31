package com.example

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.HashUtils
import com.example.core.database.SyntheticSeedData
import com.example.core.database.WardDatabase
import com.example.core.security.BackupCipher
import com.example.core.security.BackupManager
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupSecurityAndEdgeCasesTest {

    private lateinit var context: Context
    private lateinit var db: WardDatabase
    private lateinit var keyA: SecretKey
    private lateinit var keyB: SecretKey

    private class SoftwareAesGcmCipher(private val key: SecretKey) : BackupCipher {
        override fun encrypt(plaintext: ByteArray): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ct = cipher.doFinal(plaintext)
            return byteArrayOf(iv.size.toByte()) + iv + ct
        }

        override fun decrypt(payload: ByteArray): ByteArray {
            val ivLen = payload[0].toInt() and 0xFF
            val iv = payload.copyOfRange(1, 1 + ivLen)
            val ct = payload.copyOfRange(1 + ivLen, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            return cipher.doFinal(ct)
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, WardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        keyA = kg.generateKey()
        keyB = kg.generateKey()
    }

    @After
    fun tearDown() {
        db.close()
        File(context.filesDir, "backups").deleteRecursively()
    }

    @Test
    fun backupCreatedWithKeyA_failsSafelyWhenOpenedWithDifferentKey() = runTest {
        db.areaDao().insertAll(SyntheticSeedData.productionAreas)
        val mgrA = BackupManager(context, db, SoftwareAesGcmCipher(keyA))
        val mgrB = BackupManager(context, db, SoftwareAesGcmCipher(keyB))

        val meta = mgrA.createEncryptedBackup().getOrThrow()
        val inspectResult = mgrB.inspectBackupFile(File(meta.localPath))
        assertTrue("Decrypting with wrong/invalidated key must fail", inspectResult.isFailure)
    }

    @Test
    fun tamperedCiphertextPayload_failsIntegrityVerification() = runTest {
        db.areaDao().insertAll(SyntheticSeedData.productionAreas)
        val mgr = BackupManager(context, db, SoftwareAesGcmCipher(keyA))
        val meta = mgr.createEncryptedBackup().getOrThrow()

        val file = File(meta.localPath)
        val env = JSONObject(file.readText(Charsets.UTF_8))
        val bytes = Base64.decode(env.getString("payload"), Base64.NO_WRAP)
        bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0xFF).toByte()
        env.put("payload", Base64.encodeToString(bytes, Base64.NO_WRAP))
        file.writeText(env.toString(), Charsets.UTF_8)

        assertTrue(mgr.inspectBackupFile(file).isFailure)
    }

    @Test
    fun wrongChecksumCaseOrLength_failsConstantTimeCheckProperly() = runTest {
        db.areaDao().insertAll(SyntheticSeedData.productionAreas)
        val mgr = BackupManager(context, db, SoftwareAesGcmCipher(keyA))
        val meta = mgr.createEncryptedBackup().getOrThrow()

        val file = File(meta.localPath)
        val env = JSONObject(file.readText(Charsets.UTF_8))
        // Uppercase equivalent hash verifies cleanly (hex case-insensitive)
        env.put("sha256", env.getString("sha256").uppercase())
        file.writeText(env.toString(), Charsets.UTF_8)
        assertTrue(mgr.inspectBackupFile(file).isSuccess)

        // Wrong length hash fails cleanly
        env.put("sha256", "abcd")
        file.writeText(env.toString(), Charsets.UTF_8)
        assertTrue(mgr.inspectBackupFile(file).isFailure)
    }

    @Test
    fun corruptedMagicVersionAndTruncatedPayload_failWithoutCrash() = runTest {
        val mgr = BackupManager(context, db, SoftwareAesGcmCipher(keyA))
        val dir = File(context.filesDir, "backups").apply { mkdirs() }

        val badMagic = File(dir, "bad_magic.w6bak").apply {
            writeText("""{"magic":"WRONG","version":1,"sha256":"abc","payload":"AA=="}""")
        }
        assertTrue(mgr.inspectBackupFile(badMagic).isFailure)

        val badVersion = File(dir, "bad_ver.w6bak").apply {
            writeText("""{"magic":"WVS_ENC_ENVELOPE","version":99,"sha256":"abc","payload":"AA=="}""")
        }
        assertTrue(mgr.inspectBackupFile(badVersion).isFailure)

        val truncated = File(dir, "trunc.w6bak").apply {
            val tiny = byteArrayOf(12, 1, 2, 3)
            val hash = HashUtils.sha256HexBytes(tiny)
            val b64 = Base64.encodeToString(tiny, Base64.NO_WRAP)
            writeText("""{"magic":"WVS_ENC_ENVELOPE","version":1,"sha256":"$hash","payload":"$b64"}""")
        }
        assertTrue(mgr.inspectBackupFile(truncated).isFailure)

        val junk = File(dir, "junk.w6bak").apply { writeText("not-json-at-all{{{") }
        assertTrue(mgr.inspectBackupFile(junk).isFailure)
    }

    @Test
    fun emptyRecordsBackupAndRestore_preservesWard6Areas() = runTest {
        val prodAreas = SyntheticSeedData.productionAreas
        db.areaDao().insertAll(prodAreas)
        val mgr = BackupManager(context, db, SoftwareAesGcmCipher(keyA))

        val meta = mgr.createEncryptedBackup().getOrThrow()
        assertEquals(0, meta.recordCount)

        val preview = mgr.inspectBackupFile(File(meta.localPath)).getOrThrow()
        assertEquals(0, preview.recordCount)
        assertEquals(prodAreas.size, preview.areaCount)
        assertTrue(preview.sha256Verified)

        val restored = mgr.restoreFromPreview(preview, actorUid = "test_admin").getOrThrow()
        assertEquals(0, restored)
        assertEquals(prodAreas.size, db.areaDao().getAreasOnce().size)
    }
}
