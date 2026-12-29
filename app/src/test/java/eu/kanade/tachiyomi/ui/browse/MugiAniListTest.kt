package eu.kanade.tachiyomi.ui.browse

import eu.kanade.presentation.more.onboarding.MugiSetupShelves
import eu.kanade.tachiyomi.data.library.SmartCategories
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiHomeMix
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.category.model.Category

class MugiAniListTest {
    @Test
    fun neverAsksForAdultBooksAndNeverMixesNovelsIn() {
        for (kind in MugiAniList.Kinds + Kind.AL_SEARCH) for (novels in listOf(true, false)) {
            val q = MugiAniList.page(kind, novels, 2)
            assertTrue("isAdult:false" in q && "page:2" in q)
            assertTrue((if (novels) "format_in:[NOVEL]" else "format_not_in:[NOVEL]") in q)
        }
        assertTrue("countryOfOrigin:\"KR\"" in MugiAniList.page(Kind.AL_MANHWA, false, 1))
        assertTrue(Kind.AL_MANHWA !in MugiAniList.kinds(novels = true))
    }

    @Test
    fun readsAnAnswer() {
        val text = """{"data":{"r0":{"pageInfo":{"hasNextPage":true},"media":[
            {"id":7,"idMal":null,"format":"MANGA","countryOfOrigin":"JP","status":"FINISHED","chapters":232,"volumes":24,"averageScore":88,
             "description":"A <i>bell</i> rings.<br>(Source: X)","title":{"english":null,"romaji":"Kane","native":"鐘"},"synonyms":["The Ninth Bell"],"genres":["Drama"],
             "coverImage":{"extraLarge":"https://x/a.jpg","large":null},"staff":{"edges":[{"role":"Art","node":{"name":{"full":"A B"}}},{"role":"Story","node":{"name":{"full":"C D"}}}]}},
            {"id":8,"title":{"english":null,"romaji":null,"native":null}}]}}}"""
        val b = MugiAniList.read(text).getValue("r0").single()
        assertEquals("Kane", b.title)
        assertEquals(listOf("Kane", "鐘", "The Ninth Bell"), b.names)
        assertEquals("C D", b.authors.first())
        assertEquals("A bell rings.", b.story)
        assertEquals("232 ch · 24 vol", b.size)
        assertEquals("Finished", b.status)
        assertTrue(sameName(b, "the ninth bell!") && sameName(b, "鐘") && !sameName(b, "Kane 2") && !sameName(b, "?"))
        assertTrue(MugiAniList.read("<html>busy</html>").isEmpty())
    }

    @Test
    fun aniListRowsAreOffUntilYouTurnThemOn() {
        val hidden = MugiHomeRows.readHidden(setOf("NEW"), setOf("AL_TOP"))
        assertEquals(setOf(Kind.NEW) + (MugiAniList.Kinds - Kind.AL_TOP), hidden)
        // an order saved before they existed: at the end
        assertEquals(MugiHomeMix.Kinds.reversed() + MugiAniList.Kinds, MugiHomeRows.readOrder(MugiHomeMix.Kinds.reversed().joinToString(",") { it.name }))
    }

    @Test
    fun aSourceThatDidntAnswerIsNeverNotFound() {
        assertNull(foundLine(2, 2, 0))
        assertEquals("None of your sources has it", foundLine(0, 3, 0))
        assertEquals("Not found in 2 more", foundLine(1, 3, 0))
        assertEquals("Not found in 1 source · 2 sources didn't answer", foundLine(0, 3, 2))
        assertEquals("1 source didn't answer", foundLine(1, 2, 1))
    }

    @Test
    fun webNovelsGoToLightNovelsUnlessTheyHaveAShelf() {
        fun shelf(id: Long, name: String) = Category(id = id, name = name, order = id, flags = 0)
        val web = SmartCategories.Suggestion("Novels", "Web Novels")
        val light = shelf(1, "Light Novels")
        assertEquals(1L, SmartCategories.findCategory(listOf(shelf(3, "Manga"), light), web)?.id)
        assertEquals(2L, SmartCategories.findCategory(listOf(light, shelf(2, "Web Novels")), web)?.id)
        assertNull(SmartCategories.findCategory(listOf(shelf(3, "Manga")), web))
        assertNull(SmartCategories.findCategory(listOf(light), SmartCategories.Suggestion("Manga")))
    }

    @Test
    fun setupMakesOnlyWhatIsCheckedAndMissing() {
        val all = MugiSetupShelves.Sorted.toSet()
        assertEquals(MugiSetupShelves.Sorted, MugiSetupShelves.toMake(true, all, emptySet(), emptyList()))
        assertEquals(listOf("Webtoon", "Light Novels", "Finished"), MugiSetupShelves.toMake(true, all, setOf("Finished"), listOf("MANGA", "comics ")))
        assertEquals(listOf("Finished"), MugiSetupShelves.toMake(false, all, setOf("Finished"), emptyList()))
        assertEquals("Make 4 shelves", MugiSetupShelves.button(4))
        assertEquals("Done", MugiSetupShelves.button(0))
    }
}
