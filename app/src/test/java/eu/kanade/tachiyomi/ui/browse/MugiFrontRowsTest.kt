package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.ui.browse.frontpage.MugiFrontRows
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Made-up books in the shapes of real front pages. */
class MugiFrontRowsTest {
    private val site = "https://weebcentral.com/"
    private fun id(i: Int) = "01J76XY${i}WA55C7XTZHP1HN"
    private fun link(i: Int) = "/series/${id(i)}/Book-$i"
    private fun pic(i: Int) = "<img src='https://c.x/cover/fallback/${id(i)}.jpg' alt='Book $i cover'>"
    private fun card(i: Int, chapter: String) = "<article><a href='${link(i)}'>${pic(i)}</a><a href='/chapters/01M$i'><div>Book $i</div><span>$chapter</span><time>9h</time></a></article>"
    private fun name(i: Int) = "<a href='${link(i)}'><span>Book $i</span></a>"
    private fun cover(i: Int) = "<li><a href='${link(i)}'>${pic(i)}<div>Book $i</div></a></li>"
    private fun many(r: IntRange, one: (Int) -> String) = r.joinToString("", transform = one)
    private val known = (500..503).map { site.dropLast(1) + link(it) }
    private fun read(body: String) = MugiFrontRows.read("<html><body>$body</body></html>", site, known)

    @Test
    fun `weeb central gives its four rows, also covers for the ones with only names`() {
        val rows = read(
            "<nav><a href='/'>Home</a></nav><main><section><p>Add to Home Screen</p></section>" +
                "<section><h2><div><span>Hot Updates</span></div><a href='/hot-updates'><span>More</span></a></h2><div>${many(100..111) { card(it, "Chapter 257") }}</div></section>" +
                "<section><section><h2><span>Latest Updates</span><button>preferences</button></h2><div>${many(200..231) { card(it, "Episode 16.1") }}<button>View More...</button></div></section>" +
                "<section><h2><span>History</span></h2><div>You haven't read anything yet!</div></section><section><h2><span>Recently Added</span></h2><div>${many(300..309, ::name)}</div></section></section>" +
                "<section><h2><span>Recommendations</span></h2><ul>${many(400..414, ::cover)}</ul></section></main>",
        )
        assertEquals(listOf("Hot Updates", "Latest Updates", "Recently Added", "Recommendations"), rows.map { it.name })
        assertEquals(listOf(12, 30, 10, 15), rows.map { it.books.size })
        assertEquals("https://weebcentral.com/hot-updates", rows[0].more)
        assertEquals("Book 100", rows[0].books[0].title)
        assertEquals("Episode 16.1", rows[1].books[0].chapter)
        assertEquals("https://c.x/cover/fallback/${id(300)}.jpg", rows[2].books[0].cover)
    }

    @Test
    fun `news, genres, ads, repeats and the bottom of the page are no rows`() {
        val rows = read(
            "<h2>Latest News</h2><ul>${many(1..9) { "<li><a href='/news/$it'><img src='/n.jpg'>Post $it</a></li>" }}</ul>" +
                "<h2>Genres</h2><ul>${many(1..40) { "<li><a href='/genre/$it'>G$it</a></li>" }}</ul>" +
                "<h2>Buy</h2><div>${many(1..8) { "<div><a href='https://shop.com${link(it + 700)}'><img src='/a.jpg'>Ad</a></div>" }}</div>" +
                "<h2>Trending</h2><ul>${many(110..120, ::cover)}</ul><h2>Trending this week</h2><ul>${many(110..120, ::cover)}</ul>" +
                "<footer><h2>Popular</h2><ul>${many(130..140, ::cover)}</ul></footer>",
        )
        assertEquals(listOf("Trending"), rows.map { it.name })
    }

    @Test
    fun `books in groups of two under one name are one row`() {
        val rows = read("<h4>LATEST MANGA RELEASES</h4><div>" + (100..110 step 2).joinToString("") { "<div class='row'>${card(it, "Chapter 1")}${card(it + 1, "Chapter 2")}</div>" } + "</div>")
        assertEquals(listOf("Latest manga releases" to 12), rows.map { it.name to it.books.size })
        assertEquals("Latest updates", MugiRowPlan.plain(rows[0].name))
    }

    @Test
    fun `nothing to read gives nothing`() {
        assertTrue(read("<div id='app'></div>").isEmpty())
        assertTrue(read("<h2>Hot</h2><ul>${many(100..102, ::cover)}</ul>").isEmpty())
        assertTrue(MugiFrontRows.read("<h2>Hot</h2>", site, emptyList()).isEmpty())
        assertTrue(MugiFrontRows.read("", "", listOf("a", "b", "c")).isEmpty())
    }

    @Test
    fun `a page has one row of big cards, then the list, and at least four rows`() {
        val rows = read("<h2>Latest Updates</h2><div>${many(200..210) { card(it, "Chapter 3") }}</div><h2>Popular Today</h2><ul>${many(100..110, ::cover)}</ul>")
        val page = MugiRowPlan.page(rows, listOf(Kind.POPULAR, Kind.LATEST, Kind.GENRES, Kind.FINISHED))
        assertEquals(listOf("Popular today" to Look.BIG, "Latest updates" to Look.LIST, "Genres" to Look.GENRES, "Finished" to Look.COVERS), page.map { it.name to it.look })
        // nothing read: all from the source's own lists
        assertEquals(listOf("Popular", "Genres"), MugiRowPlan.page(emptyList(), listOf(Kind.POPULAR, Kind.GENRES)).map { it.name })
    }

    @Test
    fun `home takes turns, puts shared books first and never repeats one`() {
        val used = HashSet<String>()
        val a = listOf("Fog Harbor", "Iron Orchard", "The Ninth Bell")
        val b = listOf("Winter Vow", "Ninth Bell", "Neon Shrine")
        assertEquals(listOf("Ninth Bell", "Fog Harbor", "Winter Vow", "Iron Orchard", "Neon Shrine"), MugiRowPlan.mix(listOf(a, b), used, 10, true) { it })
        assertEquals(emptyList<String>(), MugiRowPlan.mix(listOf(a, b), used, 10) { it })
    }
}
