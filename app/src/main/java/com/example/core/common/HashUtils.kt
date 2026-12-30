package com.example.core.common

import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object HashUtils {
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256HexBytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun generateInvitationCode(length: Int = 10): String {
        val chars = CharArray(length) {
            CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)]
        }
        val raw = String(chars)
        return if (length == 10) "${raw.substring(0, 5)}-${raw.substring(5)}" else raw
    }

    fun normalizeInvitationCode(raw: String): String {
        return raw.trim().uppercase(Locale.US).replace(" ", "")
    }

    fun maskIdentifier(raw: String): String {
        val clean = raw.trim()
        if (clean.length <= 4) return "****"
        return "***-****-${clean.takeLast(4)}"
    }

    fun formatTimestampBn(epochMillis: Long): String {
        val formatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
        return formatter.format(Date(epochMillis))
    }

    fun toBengaliDigits(value: Int): String = toBengaliDigits(value.toString())

    fun toBengaliDigits(value: String): String {
        val bn = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
        val out = StringBuilder(value.length)
        for (ch in value) {
            if (ch in '0'..'9') out.append(bn[ch - '0']) else out.append(ch)
        }
        return out.toString()
    }
}
