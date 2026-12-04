package eu.kanade.presentation.components

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SilentHoldTest {
    @Test fun `hold reveals when both switches are on`() = assertTrue(silentHoldAllowed(holdOn = true, silentRevealOn = true, revealed = false))

    @Test fun `master off blocks a reveal`() = assertFalse(silentHoldAllowed(holdOn = true, silentRevealOn = false, revealed = false))

    @Test fun `hold off blocks a reveal`() = assertFalse(silentHoldAllowed(holdOn = false, silentRevealOn = true, revealed = false))

    @Test fun `master off while revealed still allows one hide`() = assertTrue(silentHoldAllowed(holdOn = true, silentRevealOn = false, revealed = true))

    @Test fun `after that hide the hold cannot reveal again`() = assertFalse(silentHoldAllowed(holdOn = true, silentRevealOn = false, revealed = false))
}
