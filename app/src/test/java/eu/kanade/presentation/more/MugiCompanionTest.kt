package eu.kanade.presentation.more

import eu.kanade.presentation.more.MugiCompanion.Data
import eu.kanade.presentation.more.MugiCompanion.Kind
import eu.kanade.presentation.more.MugiCompanion.Status
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiCompanionTest {

    private val chapter = listOf(
        "Kael Ardyn walked into Ember City at dawn. The guards of the Crimson Sect watched him.",
        "\"Stay close,\" said Seris. Kael nodded and followed Seris through the market.",
        "Elder Mo waited at the gate. Kael Ardyn bowed to Elder Mo, and Seris stayed silent.",
        "Later, Kael Ardyn and Seris left Ember City. The Crimson Sect would not forget them.",
        "Seris laughed. Kael Ardyn smiled at Seris while Elder Mo frowned.",
    )

    private fun read(paragraphs: List<String>): Data {
        var d = Data(enabled = true)
        paragraphs.forEachIndexed { i, p -> d = MugiCompanion.addParagraph(d, 1L, 1f, i, p) }
        return MugiCompanion.suggestAliases(d)
    }

    @Test
    fun recurringNamesPlacesAndGroupsAreFound() {
        val d = read(chapter)
        assertEquals(Status.EXTRACTED, d.names["Kael Ardyn"]!!.status)
        assertEquals(Kind.PERSON, d.names["Elder Mo"]!!.kind)
        assertEquals(Kind.PLACE, d.names["Ember City"]!!.kind)
        assertEquals(Kind.GROUP, d.names["Crimson Sect"]!!.kind)
        assertTrue(d.names["Seris"]!!.count >= 3)
        // sentence starters and common words are not names
        assertFalse(d.names.containsKey("Later"))
        assertFalse(d.names.containsKey("The"))
    }

    @Test
    fun aliasesAreOnlySuggestions() {
        val d = read(chapter)
        val kael = d.names["Kael"]
        if (kael != null) {
            assertEquals(listOf("Kael Ardyn"), kael.suggestedAliases)
            assertTrue(kael.aliases.isEmpty()) // never merged without you
        }
    }

    @Test
    fun mentionedWithIsACountNotARelationship() {
        val d = read(chapter)
        val with = MugiCompanion.mentionedWith(d, "Seris").map { it.first }
        assertTrue("Kael Ardyn" in with)
        assertFalse("Ember City" in with) // places don't pair with people
    }

    @Test
    fun onlyReadParagraphsCount() {
        val ps = chapter
        // at 30% the second paragraph is still partly on screen: only the first counts
        assertEquals(1, MugiCompanion.upTo(ps, 0.3f))
        assertEquals(ps.size, MugiCompanion.upTo(ps, 1f))
    }

    @Test
    fun searchFindsReadParagraphsWithoutStoringText() {
        val d = read(chapter)
        assertEquals(listOf(1L to 2), MugiCompanion.search(d, "gate bowed"))
        assertTrue(d.index.keys.none { it.contains(' ') })
    }

    @Test
    fun htmlChaptersSplitIntoParagraphs() {
        assertEquals(listOf("One.", "Two."), MugiCompanion.paragraphs("<p>One.</p><p>Two.</p>"))
    }

    @Test
    fun possessivesAndHonorificsAreOneName() {
        assertEquals("Kael", MugiCompanion.cleanName("Kael's"))
        assertEquals("Kael", MugiCompanion.cleanName("Kael’s Sword"))
        assertEquals("James", MugiCompanion.cleanName("James'"))
        assertEquals("Kael", MugiCompanion.cleanName("Kael-sama"))
        assertEquals("Mo Fan", MugiCompanion.cleanName("Mo Fan"))
        assertEquals("O'Brien", MugiCompanion.cleanName("O'Brien"))
        val names = MugiCompanion.mentions("Kael's blade rose. Later, Rin met Kael-sama by the gate and Kael smiled.").map { it.name }
        assertEquals(listOf("Kael", "Rin"), names.distinct().sorted())
    }
}
