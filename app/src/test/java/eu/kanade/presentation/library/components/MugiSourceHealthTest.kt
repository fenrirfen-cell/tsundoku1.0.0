package eu.kanade.presentation.library.components

import eu.kanade.presentation.library.components.MugiSourceHealth.Health
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiSourceHealthTest {
    @Test
    fun eachKindOfProblemHasItsOwnStatus() {
        assertEquals(Health.TIMED_OUT, MugiSourceHealth.classify(20_000, null, true).first)
        assertEquals(Health.TIMED_OUT, MugiSourceHealth.classify(100, java.net.SocketTimeoutException(), false).first)
        assertEquals(Health.NO_CONNECTION, MugiSourceHealth.classify(100, java.net.UnknownHostException("x"), false).first)
        assertEquals(Health.NO_CONNECTION, MugiSourceHealth.classify(100, java.net.ConnectException(), false).first)
        assertEquals(Health.RATE_LIMITED, MugiSourceHealth.classify(100, Exception("HTTP error 429"), false).first)
        assertEquals(Health.AUTH_REQUIRED, MugiSourceHealth.classify(100, Exception("HTTP error 401"), false).first)
        assertEquals(Health.VERIFICATION_REQUIRED, MugiSourceHealth.classify(100, java.io.IOException("Failed to bypass Cloudflare"), false).first)
        assertEquals(Health.VERIFICATION_REQUIRED, MugiSourceHealth.classify(100, Exception("HTTP error 403: captcha"), false).first)
        assertEquals(0, MugiSourceHealth.merge(null, Health.VERIFICATION_REQUIRED, 100, 1_000, null).fails)
        // a bare 403 only says "refused": Access blocked (still not broken); with login words it's a login
        assertEquals(Health.ACCESS_BLOCKED, MugiSourceHealth.classify(100, eu.kanade.tachiyomi.network.HttpException(403), false).first)
        assertEquals(Health.AUTH_REQUIRED, MugiSourceHealth.classify(100, Exception("HTTP error 403: log in required"), false).first)
        val blocked = MugiSourceHealth.merge(null, Health.ACCESS_BLOCKED, 100, 1_000, "HTTP 403")
        assertEquals(0, blocked.fails)
        assertEquals(Health.UNAVAILABLE, MugiSourceHealth.classify(100, IllegalStateException("ReferenceError"), false).first)
        assertEquals(Health.UNAVAILABLE, MugiSourceHealth.classify(100, Exception("HTTP error 404"), false).first)
        assertEquals(Health.ONLINE, MugiSourceHealth.classify(500, null, false).first)
        assertEquals(Health.SLOW, MugiSourceHealth.classify(5_000, null, false).first)
    }

    @Test
    fun mostlyUnreachableIsAnOutage() {
        assertTrue(MugiSourceHealth.looksLikeOutage(List(5) { Health.NO_CONNECTION } + List(4) { Health.TIMED_OUT } + Health.ONLINE))
        assertFalse(MugiSourceHealth.looksLikeOutage(List(5) { Health.TIMED_OUT } + List(5) { Health.ONLINE }))
        assertFalse(MugiSourceHealth.looksLikeOutage(List(9) { Health.UNAVAILABLE } + Health.ONLINE)) // real failures aren't an outage
        assertFalse(MugiSourceHealth.looksLikeOutage(listOf(Health.TIMED_OUT, Health.TIMED_OUT)))
    }

    @Test
    fun lastSuccessAndLastAttemptAreKeptApart() {
        val ok = MugiSourceHealth.merge(null, Health.ONLINE, 300, 1_000, null)
        assertEquals(1_000, ok.lastOk)
        val f1 = MugiSourceHealth.merge(ok, Health.UNAVAILABLE, 300, 2_000, "Parse")
        val f2 = MugiSourceHealth.merge(f1, Health.UNAVAILABLE, 300, 3_000, "Parse")
        assertEquals(2, f2.fails)
        assertEquals(3_000, f2.at)
        assertEquals(1_000, f2.lastOk)
        // timeouts, no connection and rate limits never count as failures, however many in a row
        var t = f2
        repeat(5) { t = MugiSourceHealth.merge(t, Health.TIMED_OUT, 20_000, 4_000L + it, "Timed out") }
        assertEquals(Health.TIMED_OUT, t.status)
        assertEquals(2, t.fails)
        assertEquals(5, t.temp)
        assertEquals(1_000, t.lastOk)
        val back = MugiSourceHealth.merge(t, Health.SLOW, 4_000, 9_000, null)
        assertEquals(0, back.fails); assertEquals(0, back.temp); assertEquals(9_000, back.lastOk)
    }

    @Test
    fun oldResultsStayVisibleAndManualOffWins() {
        val day = 24 * 60 * 60 * 1000L
        val old = MugiSourceHealth.Result(Health.ONLINE, 300, 1_000, lastOk = 1_000)
        val i = MugiSourceHealth.infoFrom(7, old, manual = false, checkingNow = false, paused = false, now = 1_000 + 3 * day)
        assertEquals(Health.ONLINE, i.health)
        assertTrue(i.stale)
        assertEquals(1_000L, i.lastAttemptAt)
        assertEquals(Health.MANUALLY_DISABLED, MugiSourceHealth.infoFrom(7, old, manual = true, checkingNow = true, paused = true, now = 2_000).health)
        assertEquals(Health.CHECKING, MugiSourceHealth.infoFrom(7, old, manual = false, checkingNow = true, paused = false, now = 2_000).health)
        val never = MugiSourceHealth.infoFrom(8, null, false, false, false, 2_000)
        assertEquals(Health.NEVER_CHECKED, never.health)
        assertNull(never.lastAttemptAt)
        assertFalse(never.stale)
    }

    @Test
    fun loginPromptsAreNotGenuineFailuresAndGetAdvice() {
        val broken = MugiSourceHealth.merge(null, Health.UNAVAILABLE, 100, 1_000, "HTTP 500")
        assertEquals(1, broken.fails)
        val auth = MugiSourceHealth.merge(broken, Health.AUTH_REQUIRED, 100, 2_000, "Needs login")
        assertEquals(1, auth.fails) // left as it was: a login prompt never counts
        val i = MugiSourceHealth.infoFrom(9, auth, false, false, false, 2_000, needsLogin = true)
        assertTrue(MugiSourceHealth.advice(i)!!.contains("sign in"))
        assertTrue(MugiSourceHealth.describe(i, 2_000).contains("skipped in searches"))
        assertNull(MugiSourceHealth.advice(MugiSourceHealth.infoFrom(9, auth, true, false, false, 2_000, needsLogin = true)))
    }

    @org.junit.jupiter.api.Test
    fun `bad twice in a row is not working, one good answer brings it back`() {
        val once = MugiSourceHealth.merge(null, Health.TIMED_OUT, 1, 1_000, "Timed out")
        assertEquals(false, MugiSourceHealth.broken(once))
        val twice = MugiSourceHealth.merge(once, Health.NO_CONNECTION, 1, 2_000, "x")
        assertEquals(true, MugiSourceHealth.broken(twice))
        assertEquals(true, MugiSourceHealth.broken(MugiSourceHealth.merge(null, Health.UNAVAILABLE, 1, 1_000, "HTTP 500", tries = 2)))
        assertEquals(false, MugiSourceHealth.broken(MugiSourceHealth.merge(twice, Health.SLOW, 1, 3_000, null)))
        assertEquals(false, MugiSourceHealth.broken(MugiSourceHealth.merge(twice, Health.VERIFICATION_REQUIRED, 1, 3_000, null)))
        assertEquals(2_000L + 3 * 60_000, MugiSourceHealth.askAgainAt(twice))
    }

    @org.junit.jupiter.api.Test
    fun `an empty list is understood by asking the site`() {
        assertEquals(Health.NO_CONNECTION, MugiSourceHealth.empty(MugiSourceHealth.Site.GONE, true).first)
        assertEquals(Health.VERIFICATION_REQUIRED, MugiSourceHealth.empty(MugiSourceHealth.Site.HUMAN_CHECK, false).first)
        assertEquals(Health.UNAVAILABLE, MugiSourceHealth.empty(MugiSourceHealth.Site.THERE, true).first)
        assertEquals(Health.ONLINE, MugiSourceHealth.empty(MugiSourceHealth.Site.GONE, false).first)
    }
}
