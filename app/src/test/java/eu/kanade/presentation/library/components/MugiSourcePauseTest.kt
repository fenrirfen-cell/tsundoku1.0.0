package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiSourcePauseTest {
    @Test
    fun `script errors and dead pages count as broken`() {
        assertTrue(MugiSourcePause.brokenRule("Exception", "ReferenceError: window is not defined at <anonymous> (main.js:1:101407)"))
        assertTrue(MugiSourcePause.brokenRule("Exception", "HTTP error 404"))
        assertTrue(MugiSourcePause.brokenRule("Exception", "HTTP error 503"))
        assertTrue(MugiSourcePause.brokenRule("JsonDecodingException", "Unexpected JSON token"))
    }

    @Test
    fun `connection trouble never pauses a source`() {
        assertFalse(MugiSourcePause.brokenRule("Exception", "timeout"))
        assertFalse(MugiSourcePause.brokenRule("Exception", "Unable to resolve host example.com"))
        assertFalse(MugiSourcePause.brokenRule("Exception", "HTTP error 429"))
        assertFalse(MugiSourcePause.brokenRule("Exception", "HTTP error 401"))
    }

    @Test
    fun `login and verification prompts are not broken`() {
        assertFalse(MugiSourcePause.brokenRule("Exception", "HTTP error 403"))
        assertFalse(MugiSourcePause.brokenRule("IOException", "Failed to bypass Cloudflare"))
        assertTrue(MugiSourcePause.authRule("HTTP error 403"))
        assertTrue(MugiSourcePause.authRule("HTTP error 407"))
        assertTrue(MugiSourcePause.authRule("Please log in to continue"))
        assertTrue(MugiSourcePause.isAuth(eu.kanade.tachiyomi.network.HttpException(401)))
        // a script error that mentions "login" is still a broken script
        assertFalse(MugiSourcePause.authRule("ReferenceError: login is not defined"))
        assertFalse(MugiSourcePause.authRule("HTTP error 404"))
    }

    @Test
    fun `needing a login holds a source back for a while, never pauses it, and comes back on success`() {
        val id = 987_654_321L
        val now = 1_000_000L
        val auth = eu.kanade.tachiyomi.network.HttpException(403)
        repeat(5) { MugiSourcePause.recordFailure(id, auth, now) }
        assertFalse(MugiSourcePause.isPaused(id, now)) // never counted as broken
        assertTrue(MugiSourcePause.needsLogin(id, now)) // held back from searches
        assertTrue(id in MugiSourcePause.skippedIds(now))
        assertFalse(MugiSourcePause.needsLogin(id, now + 7 * 60 * 60 * 1000L)) // tried again after a few hours
        MugiSourcePause.recordSuccess(id)
        assertFalse(id in MugiSourcePause.skippedIds(now))
    }

    @Test
    fun `one login prompt alone doesn't hold a source back`() {
        val id = 987_654_322L
        MugiSourcePause.recordNeedsLogin(id, 1_000L)
        assertFalse(MugiSourcePause.needsLogin(id, 1_000L))
        MugiSourcePause.recordSuccess(id)
    }
}
