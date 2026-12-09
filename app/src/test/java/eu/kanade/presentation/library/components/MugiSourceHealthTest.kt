package eu.kanade.presentation.library.components

import eu.kanade.presentation.library.components.MugiSourceHealth.Status
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiSourceHealthTest {
    @Test
    fun networkProblemsAndRateLimitsAreTemporary() {
        assertEquals(Status.OFFLINE, MugiSourceHealth.classify(100, java.net.UnknownHostException("x"), false).first)
        assertEquals(Status.OFFLINE, MugiSourceHealth.classify(100, java.net.SocketTimeoutException(), false).first)
        assertEquals(Status.OFFLINE, MugiSourceHealth.classify(20_000, null, true).first)
        assertEquals(Status.RATE_LIMITED, MugiSourceHealth.classify(100, Exception("HTTP error 429"), false).first)
        assertEquals(Status.UNAVAILABLE, MugiSourceHealth.classify(100, IllegalStateException("ReferenceError"), false).first)
        assertEquals(Status.WORKING, MugiSourceHealth.classify(500, null, false).first)
        assertEquals(Status.SLOW, MugiSourceHealth.classify(5_000, null, false).first)
    }

    @Test
    fun mostlyOfflineIsAnOutage() {
        assertTrue(MugiSourceHealth.looksLikeOutage(List(9) { Status.OFFLINE } + Status.WORKING))
        assertFalse(MugiSourceHealth.looksLikeOutage(List(5) { Status.OFFLINE } + List(5) { Status.WORKING }))
        assertFalse(MugiSourceHealth.looksLikeOutage(listOf(Status.OFFLINE, Status.OFFLINE))) // too few to tell
    }

    @Test
    fun failuresInARowAndLastSuccess() {
        val ok = MugiSourceHealth.merge(null, Status.WORKING, 300, 1_000, null)
        assertEquals(1_000, ok.lastOk)
        val f1 = MugiSourceHealth.merge(ok, Status.UNAVAILABLE, 300, 2_000, "Parse")
        val f2 = MugiSourceHealth.merge(f1, Status.UNAVAILABLE, 300, 3_000, "Parse")
        assertEquals(2, f2.fails)
        assertEquals(1_000, f2.lastOk)
        // a rate limit or one offline answer doesn't add a failure
        assertEquals(2, MugiSourceHealth.merge(f2, Status.RATE_LIMITED, 300, 4_000, null).fails)
        assertEquals(0, MugiSourceHealth.merge(MugiSourceHealth.merge(null, Status.WORKING, 1, 1, null), Status.OFFLINE, 1, 2, "x").fails)
        // working again resets
        assertEquals(0, MugiSourceHealth.merge(f2, Status.SLOW, 4_000, 5_000, null).fails)
    }

    @Test
    fun unreachableTwiceWhileOthersAnswerIsUnavailable() {
        val first = MugiSourceHealth.merge(null, Status.OFFLINE, 20_000, 1_000, "Timed out")
        assertEquals(Status.OFFLINE, first.status)
        val second = MugiSourceHealth.merge(first, Status.OFFLINE, 20_000, 2_000, "Timed out")
        assertEquals(Status.UNAVAILABLE, second.status)
    }
}
