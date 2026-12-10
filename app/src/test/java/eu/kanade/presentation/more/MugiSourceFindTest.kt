package eu.kanade.presentation.more

import eu.kanade.presentation.more.MugiSourceFind.State
import eu.kanade.presentation.more.MugiSourceFind.Work
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Source-aware Find: never "Found" without a checked result; outages never become "not found". */
class MugiSourceFindTest {

    private val solo = Work(
        key = "al:105398", title = "Solo Leveling",
        names = listOf("Na Honjaman Level Up", "나 혼자만 레벨업", "Ore Dake Level Up na Ken", "solo leveling"),
        authors = listOf("Chugong", "DUBU (REDICE STUDIO)"), kind = "MANHWA",
    )

    @Test
    fun variantsKeepEveryScriptWithoutDuplicates() {
        val v = MugiSourceFind.variants(solo)
        assertEquals("Solo Leveling", v.first())
        assertTrue("나 혼자만 레벨업" in v)
        assertEquals(1, v.count { BookMatchRules.compact(it) == BookMatchRules.compact("Solo Leveling") })
    }

    @Test
    fun alternativeTitleWithMatchingAuthorIsFound() {
        val h = MugiSourceFind.judge(solo, 1, "Src", "/s/1", "Na Honjaman Level Up", "Chugong", "Na Honjaman Level Up")
        assertNotNull(h)
        assertTrue(h!!.verified)
    }

    @Test
    fun sequelOrDifferentAuthorIsNotTheWork() {
        assertNull(MugiSourceFind.judge(solo, 1, "Src", "/s/2", "Solo Leveling: Ragnarok", null, "Solo Leveling"))
        assertNull(MugiSourceFind.judge(solo, 1, "Src", "/s/3", "Solo Leveling", "Someone Else Entirely", "Solo Leveling"))
    }

    @Test
    fun shortTitleWithoutAuthorIsOnlyPossible() {
        val berserk = Work(key = "al:30002", title = "Berserk", authors = listOf("Kentarou Miura"))
        val h = MugiSourceFind.judge(berserk, 1, "Src", "/b", "Berserk", null, "Berserk")
        assertNotNull(h)
        assertFalse(h!!.verified) // "Berserk" alone isn't distinctive and the source gave no author
        assertEquals(State.POSSIBLE, MugiSourceFind.stateOf(listOf(h), searched = 1, failed = 0, releaseStatus = null))
    }

    @Test
    fun statesNeverOverclaim() {
        assertEquals(State.UNAVAILABLE, MugiSourceFind.stateOf(emptyList(), searched = 2, failed = 1, releaseStatus = null))
        assertEquals(State.NOT_FOUND, MugiSourceFind.stateOf(emptyList(), searched = 3, failed = 0, releaseStatus = null))
        assertEquals(State.COMING_SOON, MugiSourceFind.stateOf(emptyList(), searched = 3, failed = 0, releaseStatus = "NOT_YET_RELEASED"))
        assertEquals(State.NOT_CHECKED, MugiSourceFind.stateOf(emptyList(), searched = 0, failed = 0, releaseStatus = null))
        assertTrue(MugiSourceFind.maxAge(State.UNAVAILABLE) < MugiSourceFind.maxAge(State.NOT_FOUND))
    }
}
