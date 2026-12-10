package eu.kanade.tachiyomi.mugi

import eu.kanade.tachiyomi.mugi.MugiProfileData.Owner
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Two profiles whose databases both have a book number 5 (ids are only unique inside one profile).
 * Fictional books: owner's "The Lantern Keeper", Mira's "Harbor of Glass".
 */
class MugiProfileDataTest {
    private class Fake(
        val books: Map<String, Map<Long, Pair<String, Long>>>, // profile -> id -> (title, source)
        val chapters: Map<String, Set<Pair<Long, Long>>>, // profile -> (mangaId, chapterId)
    ) : MugiProfileData.Lookup {
        override fun profiles() = books.keys.toList()
        override fun hasBook(profile: String, mangaId: Long) = books[profile]?.containsKey(mangaId) == true
        override fun chapterIn(profile: String, mangaId: Long, chapterId: Long) = chapters[profile]?.contains(mangaId to chapterId) == true
        override fun titleOf(profile: String, mangaId: Long) = books[profile]?.get(mangaId)?.first
        override fun sourceOf(profile: String, mangaId: Long) = books[profile]?.get(mangaId)?.second
    }

    private val owner = MugiProfileStore.OWNER_ID
    private val l = Fake(
        books = mapOf(
            owner to mapOf(5L to ("The Lantern Keeper" to 100L)),
            "mira" to mapOf(5L to ("Harbor of Glass" to 200L)),
        ),
        chapters = mapOf(
            owner to setOf(5L to 50L, 5L to 51L, 5L to 77L),
            "mira" to setOf(5L to 70L, 5L to 71L, 5L to 77L),
        ),
    )

    @Test
    fun bookmarkLinesGoToTheProfileWhoseBookHasThatChapter() {
        val lines = setOf("50|3|1|owner note", "71|9|2|Mira's note", "77|1|3|could be either", "999|0|4|nobody")
        val split = MugiProfileData.splitLines(l, 5L, lines)
        assertEquals(setOf("50|3|1|owner note"), split[Owner.To(owner)])
        assertEquals(setOf("71|9|2|Mira's note"), split[Owner.To("mira")])
        assertEquals(setOf("77|1|3|could be either", "999|0|4|nobody"), split[Owner.Quarantine])
    }

    @Test
    fun anEntryNamingOnlyABookIdThatBothHaveIsQuarantined() {
        assertEquals(Owner.Quarantine, MugiProfileData.ownerOfBookEntry(l, 5L))
    }

    @Test
    fun anEntryForABookOnlyOneProfileHasGoesThere() {
        val l2 = Fake(mapOf(owner to mapOf(5L to ("A" to 1L)), "mira" to mapOf(6L to ("B" to 1L))), emptyMap())
        assertEquals(Owner.To("mira"), MugiProfileData.ownerOfBookEntry(l2, 6L))
        assertEquals(Owner.Quarantine, MugiProfileData.ownerOfBookEntry(l2, 7L)) // nobody: kept, unread
    }

    @Test
    fun backupLinksFollowTheMatchingTitle() {
        assertEquals(Owner.To("mira"), MugiProfileData.ownerOfAlt(l, 5L, "Harbor of Glass (Official)"))
        assertEquals(Owner.To(owner), MugiProfileData.ownerOfAlt(l, 5L, "the lantern keeper"))
        assertEquals(Owner.Quarantine, MugiProfileData.ownerOfAlt(l, 5L, "Something Else Entirely"))
    }

    @Test
    fun chosenSourceFollowsTheBookOnThatSource() {
        assertEquals(Owner.To("mira"), MugiProfileData.ownerOfReadFrom(l, 5L, 200L, null))
        assertEquals(Owner.Quarantine, MugiProfileData.ownerOfReadFrom(l, 5L, 300L, null))
    }

    @Test
    fun ownerKeepsTheOriginalFileNamesOthersGetTheirOwn() {
        assertEquals("fenrir_page_bookmarks", MugiProfileStore.scopedPrefsName(owner, "fenrir_page_bookmarks"))
        assertEquals("fenrir_page_bookmarks_p_mira", MugiProfileStore.scopedPrefsName("mira", "fenrir_page_bookmarks"))
        assertEquals("mugi_alt_sources-p-mira.db", MugiProfileData.altDbName("mira"))
    }
}
