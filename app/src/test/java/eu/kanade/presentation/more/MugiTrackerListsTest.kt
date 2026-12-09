package eu.kanade.presentation.more

import eu.kanade.presentation.more.BookMatchRules.Local
import eu.kanade.presentation.more.BookMatchRules.Verdict
import eu.kanade.tachiyomi.data.track.model.ReadOnlyListEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Read-only tracker lists: exact ids as evidence, still checked by the usual rules; ids never cross catalogs. */
class MugiTrackerListsTest {

    private val list = listOf(
        ReadOnlyListEntry("MyAnimeList", mapOf("mal" to "2"), listOf("Berserk", "ベルセルク"), "manga"),
        ReadOnlyListEntry("AniList", mapOf("al" to "105398", "mal" to "121496"), listOf("Solo Leveling", "나 혼자만 레벨업"), "KR"),
        ReadOnlyListEntry("MangaUpdates", mapOf("mu" to "15"), listOf("Berserk: The Prototype"), "Manga"),
        ReadOnlyListEntry("Novel Updates", mapOf("nu" to "/series/lord-of-the-mysteries/"), listOf("Lord of the Mysteries"), "Novel"),
        ReadOnlyListEntry("Kitsu", mapOf("kt" to "9", "mal" to "99"), listOf("Berserk (Doujinshi)"), "doujin"),
    )

    @Test
    fun onlyEntriesWhoseNameMatchesBecomeCandidates() {
        val c = MugiTrackerLists.match(Local("Solo Leveling", kind = "MANHWA"), list)
        assertEquals(1, c.size)
        assertEquals(105398, c[0].id)
        assertEquals("121496", c[0].ids["mal"])
        assertEquals(listOf("your AniList list"), c[0].providers)
        assertEquals("MANHWA", c[0].kind)
    }

    @Test
    fun nonAniListEntriesNeverGetAnAniListId() {
        val c = MugiTrackerLists.match(Local("Lord of the Mysteries", kind = "NOVEL"), list)
        assertEquals(1, c.size)
        assertEquals(0, c[0].id) // a Novel Updates path is never turned into an AniList id
        assertEquals("NOVEL", c[0].format)
        assertEquals("/series/lord-of-the-mysteries/", c[0].ids["nu"])
    }

    @Test
    fun aListEntryIsStillCheckedByTheRules() {
        val local = Local("Berserk", kind = "MANGA")
        val c = MugiTrackerLists.match(local, list)
        assertTrue(c.any { it.ids["mal"] == "2" })
        // the fan-made doujinshi on a list is never accepted as the work
        val doujin = c.firstOrNull { it.kind == "DOUJINSHI" }
        if (doujin != null) assertEquals(Verdict.REJECTED, BookMatchRules.assess(local, doujin, c).verdict)
        // the prototype one-shot (a different work) doesn't win over the series
        val best = BookMatchRules.best(local, c)
        assertFalse(best?.first?.names?.first() == "Berserk: The Prototype" && best.second.verdict == Verdict.VERIFIED)
    }

    @Test
    fun artworkFallsBackWithoutInventing() {
        val none = MugiWorkInfo.artwork(null, null, null)
        assertTrue(none.placeholder)
        assertNull(none.cover)
        val own = MugiWorkInfo.artwork(null, null, "content://cover.jpg")
        assertTrue(own.blurBackground)
        assertNull(own.banner)
        val al = MugiWorkInfo.artwork("https://s4.anilist.co/b.jpg", null, null)
        assertEquals("AniList", al.credit)
        assertFalse(al.blurBackground)
    }

    @Test
    fun atlasWorksOnlyExposeRealAniListIds() {
        val al = AtlasPlusWork(5, null, "A", null, false, null, "Sequel", null, null, null)
        assertEquals(5, al.aniListId)
        assertEquals("al:5", al.ref)
        val mal = AtlasPlusWork(-77, null, "B", null, false, null, "Sequel", null, null, null, ref = "mal:42")
        assertNull(mal.aniListId)
    }
}
