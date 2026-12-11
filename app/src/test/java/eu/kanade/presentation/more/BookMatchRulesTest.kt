package eu.kanade.presentation.more

import eu.kanade.presentation.more.BookMatchRules.Candidate
import eu.kanade.presentation.more.BookMatchRules.Local
import eu.kanade.presentation.more.BookMatchRules.Verdict
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BookMatchRulesTest {
    private val sololevManhwa = Candidate(105398, listOf("Na Honjaman Level Up", "Solo Leveling"), "MANGA", "KR", 2018, listOf("Chugong", "DUBU", "Jang Sung-Rak"))
    private val sololevNovel = Candidate(101178, listOf("Na Honjaman Level Up", "Solo Leveling"), "NOVEL", "KR", 2016, listOf("Chugong"))

    @Test
    fun novelIsNeverItsAdaptation() {
        val novel = Local("Solo Leveling", authors = listOf("Chugong"), isNovel = true)
        assertEquals(Verdict.REJECTED, BookMatchRules.assess(novel, sololevManhwa, null).verdict)
        val comic = Local("Solo Leveling", authors = listOf("Chugong"), kind = "MANHWA")
        assertEquals(Verdict.REJECTED, BookMatchRules.assess(comic, sololevNovel, null).verdict)
        assertEquals(sololevNovel.id, BookMatchRules.best(novel, listOf(sololevManhwa, sololevNovel))?.first?.id)
    }

    @Test
    fun titleAloneIsNeverVerified() {
        val noAuthor = Local("Solo Leveling", kind = "MANHWA")
        val a = BookMatchRules.assess(noAuthor, sololevManhwa, listOf(sololevManhwa))
        assertNotEquals(Verdict.VERIFIED, a.verdict)
        // without a search (competing entries unchecked) even title + author is only a suggestion
        val withAuthor = Local("Solo Leveling", authors = listOf("Chugong"), kind = "MANHWA")
        assertEquals(Verdict.LIKELY, BookMatchRules.assess(withAuthor, sololevManhwa, null).verdict)
        assertEquals(Verdict.LIKELY, BookMatchRules.assess(withAuthor, sololevManhwa, listOf(sololevManhwa)).verdict)
    }

    @Test
    fun differentAuthorIsRejected() {
        val local = Local("Solo Leveling", authors = listOf("Someone Else"), kind = "MANHWA")
        assertEquals(Verdict.REJECTED, BookMatchRules.assess(local, sololevManhwa, null).verdict)
    }

    @Test
    fun authorNameOrderDoesNotMatter() {
        val c = Candidate(1, listOf("Vagabond"), "MANGA", "JP", 1998, listOf("Takehiko Inoue"))
        assertEquals(true, BookMatchRules.authorsAgree(Local("Vagabond", authors = listOf("Inoue Takehiko")), c))
        assertNull(BookMatchRules.authorsAgree(Local("Vagabond"), c))
    }

    @Test
    fun competingEntriesKeepItUncertain() {
        val local = Local("The Beginning After the End", authors = listOf("TurtleMe"), kind = "MANHWA")
        val a = Candidate(1, listOf("The Beginning After the End"), "MANGA", "KR", 2018, listOf("TurtleMe", "Fuyuki23"))
        val b = Candidate(2, listOf("The Beginning After the End"), "MANGA", "KR", 2018, listOf("TurtleMe"))
        assertEquals(Verdict.UNSURE, BookMatchRules.assess(local, a, listOf(a, b)).verdict)
    }

    @Test
    fun originMustFitSmartSortKind() {
        val manhua = Local("Tales of Demons and Gods", kind = "MANHUA")
        assertFalse(BookMatchRules.formatFits(manhua, Candidate(1, listOf("x"), "MANGA", "KR")))
        assertTrue(BookMatchRules.formatFits(manhua, Candidate(1, listOf("x"), "MANGA", "CN")))
    }

    @Test
    fun yearFarApartIsNotVerified() {
        val local = Local("Berserk", authors = listOf("Kentaro Miura"), year = 2016)
        val c = Candidate(1, listOf("Berserk"), "MANGA", "JP", 1989, listOf("Kentaro Miura"))
        assertEquals(Verdict.UNSURE, BookMatchRules.assess(local, c, listOf(c)).verdict)
    }

    @Test
    fun bracketsAndAccentsAreIgnored() {
        assertEquals(1.0, BookMatchRules.similarity("Pokémon Adventures (Official)", "pokemon adventures"))
        assertTrue(BookMatchRules.similarity("One Piece", "Two Piece") < 0.8)
    }

    @Test
    fun anilistLinks() {
        assertEquals(30013, MugiBookIdentity.parseAniListLink("https://anilist.co/manga/30013/One-Piece/"))
        assertEquals(42, MugiBookIdentity.parseAniListLink(" 42 "))
        assertNull(MugiBookIdentity.parseAniListLink("hello"))
    }

    @Test
    fun fingerprintChangesWithDetails() {
        val a = BookMatchRules.fingerprint(Local("X"), null)
        assertNotEquals(a, BookMatchRules.fingerprint(Local("X", authors = listOf("Y")), null))
        assertNotEquals(a, BookMatchRules.fingerprint(Local("X"), 5L))
        assertEquals(a, BookMatchRules.fingerprint(Local("X"), null))
    }

    @Test
    fun oneCatalogPlusYourTrackerListIsVerified() {
        val local = Local("Solo Leveling", authors = listOf("Chugong"), kind = "MANHWA")
        val catalog = sololevManhwa.copy(ids = mapOf("al" to "105398"), providers = listOf("AniList"))
        val listed = Candidate(105398, listOf("Solo Leveling"), null, kind = "MANHWA", ids = mapOf("al" to "105398"), providers = listOf("your AniList list"))
        val work = BookMatchRules.cluster(listOf(catalog, listed)).single()
        assertEquals(Verdict.VERIFIED, BookMatchRules.assess(local, work, listOf(work)).verdict)
        // without the list entry the single catalog stays a suggestion
        assertEquals(Verdict.LIKELY, BookMatchRules.assess(local, catalog, listOf(catalog)).verdict)
        // the list never stands in for the author: no author on the book, no automatic answer
        val noAuthor = Local("Solo Leveling", kind = "MANHWA")
        assertNotEquals(Verdict.VERIFIED, BookMatchRules.assess(noAuthor, work, listOf(work)).verdict)
        // a list entry alone (no direct catalog record) is never enough
        assertNotEquals(Verdict.VERIFIED, BookMatchRules.assess(local, listed, listOf(listed)).verdict)
        // a competing entry keeps it in review
        val rival = Candidate(999, listOf("Solo Leveling"), "MANGA", "KR", 2018, listOf("Chugong"))
        assertNotEquals(Verdict.VERIFIED, BookMatchRules.assess(local, work, listOf(work, rival)).verdict)
    }
}
