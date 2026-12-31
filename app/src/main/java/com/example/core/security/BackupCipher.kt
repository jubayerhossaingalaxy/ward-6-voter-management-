package com.example.core.security

/**
 * Symmetric AEAD boundary used by [BackupManager] for the local backup envelope.
 *
 * Wire format: `[1-byte IV length][IV][ciphertext + 16-byte GCM tag]`.
 * Production uses Android Keystore AES-256-GCM through [CryptoManager]. Because no Keystore
 * exists on a plain JVM, tests substitute a software AES-256-GCM key to verify the envelope,
 * integrity check and restore flow end to end (the Keystore key itself is verified on device).
 */
interface BackupCipher {
    fun encrypt(plaintext: ByteArray): ByteArray
    fun decrypt(payload: ByteArray): ByteArray
}
