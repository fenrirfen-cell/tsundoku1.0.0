package mihon.domain.migration

import mihon.domain.migration.MigrationPrivacy.Decision
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MigrationPrivacyTest {
    @Test
    fun aPrivateBooksNewEditionIsFlaggedBeforeItJoinsTheLibrary() {
        assertEquals(Decision.FlagTargetFirst, MigrationPrivacy.decide(currentPrivate = true, targetFavorite = false, targetPrivate = false))
    }

    @Test
    fun refusedWhenTheNewEditionIsAlreadyARegularLibraryBook() {
        assertEquals(Decision.Refuse, MigrationPrivacy.decide(currentPrivate = true, targetFavorite = true, targetPrivate = false))
    }

    @Test
    fun alreadyPrivateTargetsAndPublicBooksProceed() {
        assertEquals(Decision.Proceed, MigrationPrivacy.decide(currentPrivate = true, targetFavorite = true, targetPrivate = true))
        assertEquals(Decision.Proceed, MigrationPrivacy.decide(currentPrivate = false, targetFavorite = true, targetPrivate = false))
    }

    @Test
    fun afterAFailureTheFlagStaysUnlessTheBookNeverJoined() {
        assertTrue(MigrationPrivacy.removeFlagAfterFailure(flaggedForThis = true, targetNowFavorite = false))
        assertFalse(MigrationPrivacy.removeFlagAfterFailure(flaggedForThis = true, targetNowFavorite = true))
        assertFalse(MigrationPrivacy.removeFlagAfterFailure(flaggedForThis = true, targetNowFavorite = null)) // unknown: keep hidden
        assertFalse(MigrationPrivacy.removeFlagAfterFailure(flaggedForThis = false, targetNowFavorite = false))
    }
}
