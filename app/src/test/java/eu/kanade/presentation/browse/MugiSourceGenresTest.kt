package eu.kanade.presentation.browse

import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MugiSourceGenresTest {
    private class Tri(name: String) : Filter.TriState(name)
    private class Box(name: String) : Filter.CheckBox(name)
    private class Group<T>(name: String, items: List<T>) : Filter.Group<T>(name, items)
    private class Drop(name: String, v: Array<String>) : Filter.Select<String>(name, v)

    private val names = listOf("Action", "Comedy", "Drama", "Horror")

    @Test
    fun tapsAndLabels() {
        val genres = Group("Genres", names.map { Tri(it) })
        val filters = FilterList(Group("Status", names.map { Box(it) }), genres)
        val g = MugiSourceGenres(filters)
        assertEquals(genres.name, g.from?.name)
        assertNull(g.label)
        val before = MugiSourceGenres.choices(filters)
        g.all[0].tap()
        assertEquals("Action", g.label)
        assertNotEquals(before, MugiSourceGenres.choices(filters))
        g.all[1].tap()
        g.all[2].leaveOut()
        assertEquals("Action +1", g.label)
        g.all.take(3).forEach { it.tap() }
        assertNull(g.label)
        assertEquals(before, MugiSourceGenres.choices(filters))
    }

    @Test
    fun dropdown() {
        val g = MugiSourceGenres(FilterList(Drop("Genre", arrayOf("Any", "Action", "Drama"))))
        assertEquals(listOf("Action", "Drama"), g.all.map { it.name })
        g.all[1].tap()
        assertEquals("Drama", g.label)
        g.all[1].tap()
        assertNull(g.label)
    }

    @Test
    fun otherGroupsAreNotGenres() = assertEquals(0, MugiSourceGenres(FilterList(Group("Status", names.map { Box(it) }))).all.size)
}
