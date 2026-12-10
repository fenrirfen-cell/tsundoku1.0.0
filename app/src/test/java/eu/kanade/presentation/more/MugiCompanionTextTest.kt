package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiCompanionTextTest {

    // ten paragraphs of 20 words: 5 s each at 4 words per second
    private val ps = List(10) { i -> (1..20).joinToString(" ") { "w$i$it" } }

    @Test
    fun dwellCountsParagraphsThatStayedOnScreenLongEnough() {
        val d = MugiCompanionText.Dwell(ps)
        assertNull(d.report(0f, 0.2f, 0)) // first report: nothing elapsed yet
        assertNull(d.report(0f, 0.2f, 4_000)) // 4 s: paragraph 1 not finished (5 s)
        val c = d.report(0f, 0.2f, 10_000) // 10 s on two paragraphs: both read
        assertNotNull(c)
        assertEquals(0.2f, c!!, 0.001f)
    }

    @Test
    fun aFlingDoesNotCount() {
        val d = MugiCompanionText.Dwell(ps)
        d.report(0f, 0.1f, 0)
        d.report(0.9f, 1f, 300) // jumped to the end in 0.3 s
        assertNull(d.report(0.9f, 1f, 400))
        assertEquals(0f, d.confirmed)
    }

    @Test
    fun aJumpIntoTheMiddleOnlyConfirmsFromWhereReadingStarted() {
        val d = MugiCompanionText.Dwell(ps)
        d.report(0.5f, 0.6f, 0)
        val c = d.report(0.5f, 0.6f, 6_000)
        assertEquals(0.6f, c!!, 0.001f)
        assertEquals(0.5f, d.startFraction, 0.001f) // the skipped half isn't treated as read
    }

    @Test
    fun spokenChunksCountAtOnce() {
        val d = MugiCompanionText.Dwell(ps)
        assertEquals(0.1f, d.report(0f, 0.1f, 0, spoken = true)!!, 0.001f)
    }

    @Test
    fun relationshipsNeedAnEvidenceSentenceAndKnownNames() {
        val known = setOf("Kael", "Seris", "Vael", "Ember Sect")
        val e = MugiCompanionText.relations("Everyone knew that Kael's younger sister, Seris, would come.", known)
        assertEquals(listOf(Triple("Kael", "Seris", "sister")), e.map { Triple(it.a, it.b, it.label) })
        assertTrue(e[0].quote.contains("Kael's younger sister"))
        val m = MugiCompanionText.relations("Vael, the master of the Ember Sect, stood up.", known)
        assertEquals("master of", m.single().label)
        assertTrue(MugiCompanionText.relations("Kael and Seris walked together.", known).isEmpty()) // co-occurrence is no relationship
        assertTrue(MugiCompanionText.relations("Kael's brother, Doran, left.", known).isEmpty()) // unknown name
    }

    @Test
    fun termsAndRecap() {
        assertEquals(listOf("Nine Suns Sword Art"), MugiCompanionText.terms("He drew on the Nine Suns Sword Art again."))
        val recap = MugiCompanionText.recap(
            listOf("The rain fell all night and nobody spoke about it at all.", "Kael finally reached the Ember Sect gate after three long days.", "Seris waited for Kael at the gate with the Nine Suns Sword Art scroll."),
            setOf("Kael", "Seris"), setOf("Nine Suns Sword Art"), max = 2,
        )
        assertEquals(2, recap.size)
        assertTrue(recap[1].startsWith("Seris")) // story order kept
    }

    @Test
    fun catalogVerificationOnlyUpgradesNamesYouMet() {
        val d = MugiCompanion.Data(names = mapOf("Kael" to MugiCompanion.Name("Kael", status = MugiCompanion.Status.EXTRACTED), "Bob" to MugiCompanion.Name("Bob", status = MugiCompanion.Status.CONFIRMED)))
        val v = MugiCompanion.verify(d, listOf(listOf("Kael", "カエル"), listOf("Bob"), listOf("Later Villain")))
        assertEquals(MugiCompanion.Status.CATALOG, v.names.getValue("Kael").status)
        assertEquals(MugiCompanion.Status.CONFIRMED, v.names.getValue("Bob").status) // your edit wins
        assertEquals(2, v.names.size) // nothing added from the catalog
    }

    @Test
    fun backupMergeKeepsYourEditsAndLosesNothing() {
        val mine = MugiCompanion.Data(
            names = mapOf("Kael" to MugiCompanion.Name("Kael", count = 3, status = MugiCompanion.Status.CONFIRMED)),
            noteItems = listOf(MugiCompanion.Note(1, "mine")),
        )
        val other = MugiCompanion.Data(
            names = mapOf("Kael" to MugiCompanion.Name("Kael", count = 9, status = MugiCompanion.Status.DISMISSED), "Seris" to MugiCompanion.Name("Seris")),
            noteItems = listOf(MugiCompanion.Note(1, "theirs"), MugiCompanion.Note(2, "mine")),
            processed = mapOf(5L to 0.7f),
        )
        val m = MugiCompanion.merge(mine, other)
        assertEquals(MugiCompanion.Status.CONFIRMED, m.names.getValue("Kael").status)
        assertTrue("Seris" in m.names)
        assertEquals(listOf("mine", "theirs"), m.noteItems.map { it.text })
        assertEquals(2, m.noteItems.map { it.id }.distinct().size)
        assertEquals(0.7f, m.processed.getValue(5L))
        val migrated = MugiCompanion.migrate(MugiCompanion.Data(notes = listOf("old note")))
        assertEquals(listOf("old note"), migrated.noteItems.map { it.text })
        assertTrue(migrated.notes.isEmpty())
    }
}
