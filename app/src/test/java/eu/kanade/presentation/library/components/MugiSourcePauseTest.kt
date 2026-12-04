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
}
