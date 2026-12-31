package com.example.domain.usecase

/**
 * Bounds the offline revocation window (RBAC-09).
 *
 * Without Cloud Functions or custom claims (both forbidden by AGENTS.md) a suspension or role
 * downgrade cannot reach a device while it is offline, so a cached profile is honoured offline only
 * for a limited time after its last online verification. The decision is fail-closed: a cache
 * without a timestamp, or one that appears to come from the future (device clock moved back), is
 * treated as stale so the device must reconnect and re-verify.
 */
object OfflineProfilePolicy {
    /** Same validity as the 7-day invitation window used elsewhere in the app. */
    const val OFFLINE_GRACE_WINDOW_MS: Long = 7L * 24L * 60L * 60L * 1000L

    const val STALE_CACHE_MESSAGE_BN: String =
        "অফলাইনে থাকা অনুমোদনের মেয়াদ শেষ হয়েছে (৭ দিন)। নিরাপত্তার জন্য ইন্টারনেটে যুক্ত হয়ে আপনার প্রোফাইল পুনরায় যাচাই করুন।"

    sealed interface Decision {
        data object NoCache : Decision
        data class WithinWindow(val remainingMs: Long) : Decision
        data class Stale(val ageMs: Long) : Decision
    }

    fun evaluate(
        lastVerifiedAt: Long?,
        now: Long = System.currentTimeMillis(),
        windowMs: Long = OFFLINE_GRACE_WINDOW_MS
    ): Decision {
        if (lastVerifiedAt == null || lastVerifiedAt <= 0L) return Decision.NoCache
        val age = now - lastVerifiedAt
        if (age < 0L) return Decision.Stale(0L)
        if (age > windowMs) return Decision.Stale(age)
        return Decision.WithinWindow(windowMs - age)
    }

    fun canUseCachedProfileOffline(
        lastVerifiedAt: Long?,
        now: Long = System.currentTimeMillis(),
        windowMs: Long = OFFLINE_GRACE_WINDOW_MS
    ): Boolean = evaluate(lastVerifiedAt, now, windowMs) is Decision.WithinWindow
}
