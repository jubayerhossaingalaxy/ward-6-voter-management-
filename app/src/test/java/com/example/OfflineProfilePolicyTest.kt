package com.example

import com.example.domain.usecase.OfflineProfilePolicy
import com.example.domain.usecase.OfflineProfilePolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RBAC-09: instant offline revocation is impossible without Cloud Functions (forbidden), so the
 * cached-profile window is bounded and fail-closed. These tests pin the policy the ViewModel uses.
 */
class OfflineProfilePolicyTest {
    private val day = 24L * 60L * 60L * 1000L
    private val now = 1_800_000_000_000L

    @Test
    fun window_isSevenDays() {
        assertEquals(7L * day, OfflineProfilePolicy.OFFLINE_GRACE_WINDOW_MS)
    }

    @Test
    fun freshlyVerifiedCache_isUsableOffline() {
        val d = OfflineProfilePolicy.evaluate(lastVerifiedAt = now - 1_000L, now = now)
        assertTrue(d is Decision.WithinWindow)
        assertEquals(OfflineProfilePolicy.OFFLINE_GRACE_WINDOW_MS - 1_000L, (d as Decision.WithinWindow).remainingMs)
        assertTrue(OfflineProfilePolicy.canUseCachedProfileOffline(now - 1_000L, now))
    }

    @Test
    fun boundary_exactlyAtWindowIsUsable_oneMsBeyondIsStale() {
        assertTrue(OfflineProfilePolicy.evaluate(now - 7 * day, now) is Decision.WithinWindow)
        val stale = OfflineProfilePolicy.evaluate(now - 7 * day - 1, now)
        assertTrue(stale is Decision.Stale)
        assertEquals(7 * day + 1, (stale as Decision.Stale).ageMs)
        assertFalse(OfflineProfilePolicy.canUseCachedProfileOffline(now - 7 * day - 1, now))
    }

    @Test
    fun longOfflineDevice_losesCachedAccess() {
        for (days in listOf(8L, 30L, 365L)) {
            assertTrue("$days days offline must be stale", OfflineProfilePolicy.evaluate(now - days * day, now) is Decision.Stale)
            assertFalse(OfflineProfilePolicy.canUseCachedProfileOffline(now - days * day, now))
        }
    }

    @Test
    fun missingOrZeroTimestamp_isNotTrusted() {
        assertTrue(OfflineProfilePolicy.evaluate(null, now) is Decision.NoCache)
        assertTrue(OfflineProfilePolicy.evaluate(0L, now) is Decision.NoCache)
        assertTrue(OfflineProfilePolicy.evaluate(-5L, now) is Decision.NoCache)
        assertFalse(OfflineProfilePolicy.canUseCachedProfileOffline(null, now))
        assertFalse(OfflineProfilePolicy.canUseCachedProfileOffline(0L, now))
    }

    @Test
    fun clockMovedBack_failsClosed() {
        // Device clock set before the last verification: the cache must never become "infinitely fresh"
        for (skew in listOf(1L, day, 100 * day)) {
            assertTrue("future cache must be stale", OfflineProfilePolicy.evaluate(now + skew, now) is Decision.Stale)
            assertFalse(OfflineProfilePolicy.canUseCachedProfileOffline(now + skew, now))
        }
    }

    @Test
    fun customWindow_isRespected() {
        val hour = 60L * 60L * 1000L
        assertTrue(OfflineProfilePolicy.evaluate(now - 2 * hour, now, windowMs = 3 * hour) is Decision.WithinWindow)
        assertTrue(OfflineProfilePolicy.evaluate(now - 4 * hour, now, windowMs = 3 * hour) is Decision.Stale)
    }

    @Test
    fun staleMessage_isUserFacingBengaliAndNamesTheWindow() {
        val msg = OfflineProfilePolicy.STALE_CACHE_MESSAGE_BN
        assertTrue(msg.isNotBlank())
        assertTrue(msg.contains("অফলাইন"))
        assertTrue(msg.contains("পুনরায় যাচাই"))
        assertTrue("message names the window the policy enforces", msg.contains("৭ দিন"))
        assertEquals(7L * 24L, OfflineProfilePolicy.OFFLINE_GRACE_WINDOW_MS / 3_600_000L)
    }
}
