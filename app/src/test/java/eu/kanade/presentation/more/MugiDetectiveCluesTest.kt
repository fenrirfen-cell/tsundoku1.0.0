package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Story Detective: genres alone are not an identification; ask for clues that can identify a work. */
class MugiDetectiveCluesTest {

    @Test
    fun genresAloneAskForIdentifyingClues() {
        val q = MugiExpedition.moreClues(MugiExpedition.Clues(genres = setOf("Action")), title = null, found = 0)
        assertTrue(q.any { it.contains("title") })
        assertTrue(q.any { it.contains("character") })
        assertTrue(q.any { it.contains("happens") })
    }

    @Test
    fun specificCluesWithResultsAskNothing_andGivenCluesAreNotAskedAgain() {
        assertEquals(emptyList<String>(), MugiExpedition.moreClues(MugiExpedition.Clues(characterNames = listOf("Kael")), null, found = 3))
        val q = MugiExpedition.moreClues(MugiExpedition.Clues(characterNames = listOf("Kael"), yearApprox = 2019), "Ember", found = 0)
        assertTrue(q.none { it.contains("title") || it.contains("character") || it.contains("when") })
    }

    @Test
    fun sameTitleWrittenDifferently() {
        assertTrue(MugiExpedition.sameTitle("Haikyu!!", "Haikyuu!!"))
        assertTrue(MugiExpedition.sameTitle("Mushoku Tensei", "Mushoku Tensei: Jobless Reincarnation"))
        assertTrue(!MugiExpedition.sameTitle("Berserk", "Beserker Saga"))
    }
}
