package eu.kanade.presentation.more.atlas2

import eu.kanade.presentation.more.AtlasPlusWork
import eu.kanade.presentation.more.MugiCompanion
import eu.kanade.presentation.more.MugiDiscovery
import eu.kanade.presentation.more.MugiSourceFind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Atlas2RulesTest {

    private fun work(id: Int, title: String, relation: String, anime: Boolean = false, format: String? = null, date: String? = null, units: String? = null) =
        AtlasPlusWork(id, null, title, null, anime, format, relation, "FINISHED", date, units)

    private fun card(id: Int, title: String = "T$id", anime: Boolean = false, status: String? = "FINISHED") =
        MugiDiscovery.Card(MugiDiscovery.Section.RECOMMENDED, id, title = title, kind = if (anime) "Anime" else "Manga", status = status, reason = "r", isAnime = anime)

    @Test
    fun widthClassesFollowMaterialBreakpoints() {
        assertEquals(Atlas2Rules.Width.COMPACT, Atlas2Rules.widthOf(360)) // phone / fold cover screen
        assertEquals(Atlas2Rules.Width.MEDIUM, Atlas2Rules.widthOf(673)) // fold inner screen
        assertEquals(Atlas2Rules.Width.EXPANDED, Atlas2Rules.widthOf(1000)) // tablet: two panes
        assertEquals(3, Atlas2Rules.tileColumns(Atlas2Rules.Width.MEDIUM))
    }

    @Test
    fun unitsAreOnlyRewordedNeverGuessed() {
        assertEquals("12 episodes", Atlas2Rules.unitsText("12 ep"))
        assertEquals("1 chapter", Atlas2Rules.unitsText("1 ch"))
        assertNull(Atlas2Rules.unitsText(null))
        assertEquals("12", Atlas2Rules.chapterNo(12f))
        assertEquals("12.5", Atlas2Rules.chapterNo(12.5f))
        assertNull(Atlas2Rules.chapterNo(-1f))
    }

    @Test
    fun chainStartsWithTheStatedSourceAndKeepsOnlyStatedSizes() {
        val works = listOf(
            work(1, "The Novel", "Source", format = "Novel", units = "180 ch"),
            work(2, "Anime S2", "Adaptation", anime = true, format = "Tv", date = "2023", units = "12 ep"),
            work(3, "Anime S1", "Adaptation", anime = true, format = "Tv", date = "2020"),
            work(4, "A sequel", "Sequel"),
        )
        val chain = Atlas2Rules.storyChain("My Comic", "Comic", works)
        assertEquals(listOf("Original Novel", "Comic", "Anime"), chain.map { it.label })
        assertEquals("180 chapters", chain[0].detail)
        assertEquals("Anime S1", chain[2].title) // earliest stated adaptation first
        assertNull(chain[2].detail) // no stated episode count → none shown
        assertEquals(1, chain[2].more)
    }

    @Test
    fun withoutASourceYourBookIsTheOriginal() {
        val chain = Atlas2Rules.storyChain("My Novel", "Novel", listOf(work(5, "Comic version", "Adaptation", format = "Manga")))
        assertEquals("Original Novel", chain[0].label)
        assertEquals("Your book · main series", chain[0].role)
        assertEquals("Comic", chain[1].label)
    }

    @Test
    fun mainStoryAndExtrasLeaveAnimeOut() {
        val (main, extras) = Atlas2Rules.mainAndExtras(
            listOf(work(1, "S", "Sequel"), work(2, "P", "Prequel"), work(3, "Side", "Side story"), work(4, "Film", "Sequel", anime = true)),
        )
        assertEquals(listOf("P", "S"), main.map { it.title })
        assertEquals(listOf("Side"), extras.map { it.title })
    }

    @Test
    fun cardActions() {
        assertEquals(Atlas2Rules.CardAction.FOLLOW, Atlas2Rules.actionFor(card(1, status = "NOT_YET_RELEASED"), true))
        assertEquals(Atlas2Rules.CardAction.WATCH, Atlas2Rules.actionFor(card(2, anime = true), true))
        assertEquals(Atlas2Rules.CardAction.NONE, Atlas2Rules.actionFor(card(3, anime = true), false))
        assertEquals(Atlas2Rules.CardAction.FIND, Atlas2Rules.actionFor(card(4), true))
    }

    @Test
    fun sourceAvailabilityKeepsOnlyOpenableBooks() {
        val cards = listOf(card(1), card(2), card(3), card(4, anime = true))
        val states = mapOf(1 to MugiSourceFind.State.FOUND, 2 to MugiSourceFind.State.POSSIBLE, 4 to MugiSourceFind.State.FOUND)
        val shown = Atlas2Rules.availableOnly(cards, true) { states[it.aniListId] }
        assertEquals(listOf(1), shown.map { it.aniListId })
        assertEquals(4, Atlas2Rules.availableOnly(cards, false) { null }.size)
    }

    @Test
    fun companionWordingSaysFirstRecordedNeverFirstAppearance() {
        val n = MugiCompanion.Name("Kael", firstChapter = 3f)
        assertEquals("First recorded: Chapter 3", Atlas2Rules.firstRecorded(n))
        assertEquals("First recorded in your reading", Atlas2Rules.firstRecorded(MugiCompanion.Name("Seris")))
        assertEquals("your edit", Atlas2Rules.statusLabel(MugiCompanion.Status.CONFIRMED))
    }

    @Test
    fun progressIsClampedAndHonest() {
        assertNull(Atlas2Rules.progress(3, 0))
        val p = Atlas2Rules.progress(124, 180)!!
        assertTrue(p.first.contains("124 of 180") && p.first.endsWith("68%"))
    }

    @Test
    fun shieldResetsWhenTheStoryChanges() {
        assertEquals(Atlas2Rules.Shield.SAFE, Atlas2Rules.shieldOnStoryChange(1, 2, Atlas2Rules.Shield.FULL))
        assertEquals(Atlas2Rules.Shield.FULL, Atlas2Rules.shieldOnStoryChange(1, 1, Atlas2Rules.Shield.FULL))
    }

    @Test
    fun followFieldsCarryOnlyStatedData() {
        val f = MugiAtlasFollows.fields(MugiAtlasFollows.Follow("al:5", "Film", status = "NOT_YET_RELEASED", dateText = "Mar 2027", isAnime = true, isMovie = true, malId = 7))
        assertEquals("al:5", f["ref"]); assertEquals("Mar 2027", f["dateText"]); assertEquals("true", f["isMovie"]); assertEquals("7", f["malId"])
        assertNull(f["cover"])
    }
}
