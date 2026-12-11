package eu.kanade.presentation.more

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BookIdentityAccessGuardTest {
    @Test
    fun deniedAccessDoesNotInvokeRequestOrCacheFetch() = runBlocking {
        var invoked = false
        withContext(MugiCatalogs.AccessGuard { false }) {
            assertNull(MugiCatalogs.paced("identity-test", 0) { invoked = true; "unexpected" })
            assertEquals(null to false, MugiCatalogs.cached("identity-test", 1) { invoked = true; "unexpected" })
        }
        assertFalse(invoked)
    }
    @Test
    fun revokedGuardCannotResumeWithinSameOperation() {
        var permitted = true
        val guard = MugiCatalogs.AccessGuard { permitted }
        org.junit.jupiter.api.Assertions.assertTrue(guard.allowed())
        permitted = false
        assertFalse(guard.allowed())
        permitted = true
        assertFalse(guard.allowed())
    }
}
