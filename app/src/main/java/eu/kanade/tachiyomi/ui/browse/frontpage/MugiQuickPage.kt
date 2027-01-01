package eu.kanade.tachiyomi.ui.browse.frontpage

import eu.kanade.tachiyomi.jsplugin.source.JsSource
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.interceptor.InteractiveRateLimitBypass
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.source.getMangaUrlOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap

/**
 * A novel's story and tags straight from its web page (owner, Jan 1: the page of a novel plugin is slow). Asking the plugin
 * means its whole chapter list comes along, up to 700 KB, one book after the other: measured 0.6 to 2.4 s each. Almost all
 * novel sites write these few things in their page the same way, so a card reads only that, several books at once. What a
 * page doesn't say is still asked from the plugin.
 */
internal object MugiQuickPage {
    class Said(val story: String?, val author: String?, val genres: List<String>, val status: Int)

    private const val AT_ONCE = 4
    private const val WAIT_MS = 8_000L
    private const val BIG = 1_500_000L
    private val turns = ConcurrentHashMap<Long, Semaphore>()

    /** A site whose pages say nothing this way is not asked like this again. */
    private val silent = ConcurrentHashMap<Long, Int>()

    suspend fun of(source: CatalogueSource, book: SManga): Said? {
        if (source !is JsSource || (silent[source.id] ?: 0) >= 3) return null
        val url = source.getMangaUrlOrNull(book)?.takeIf { it.startsWith("http") } ?: return null
        val said = turns.getOrPut(source.id) { Semaphore(AT_ONCE) }.withPermit {
            try {
                withContext(Dispatchers.IO) {
                    withTimeoutOrNull(WAIT_MS) {
                        val ask = GET(url)
                        InteractiveRateLimitBypass.bypassing(ask.url.host) { Injekt.get<NetworkHelper>().client.newCall(ask).awaitSuccess() }.use { r ->
                            if ("html" !in r.header("Content-Type").orEmpty()) null else read(Jsoup.parse(r.peekBody(BIG).string(), url))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        if (said?.story == null) silent.merge(source.id, 1, Int::plus) else silent.remove(source.id)
        return said
    }

    // "Read X online free at ..." is an advertisement, not a story
    private val Ad = Regex("""(?i)^\s*read\b.{0,160}\b(online|free|novel|chapter)|\bread\b.{0,80}\bonline\b.{0,40}\bfree|\bnovel (is|was) (written|updated)\b|\blatest chapters?\b""")
    private val Cut = Regex("""(\.\.\.|…)\s*$""")

    /** Pure (tested). */
    fun read(page: Document): Said {
        fun meta(vararg names: String): String? = names.firstNotNullOfOrNull { n ->
            page.selectFirst("meta[property=$n], meta[name=$n]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }
        }
        val whole = page.select("[itemprop=description], .desc-text, #tab-description .desc-text, .m-desc .txt, .summary .content, .summary__content, .novel-summary, .description .hidden, .fiction-info .description, .book-info-desc, #info .intro")
            .filter { it.tagName() != "meta" }.map(::words).filter { it.length >= 60 && !Ad.containsMatchIn(it.take(220)) }.maxByOrNull { it.length.coerceAtMost(4_000) }
        val short = meta("og:description", "description", "twitter:description")?.let { Jsoup.parse(it).text() }?.takeIf { it.length >= 60 && !Ad.containsMatchIn(it) }
        // some put the whole story in the page's own description, others only its beginning
        val story = whole ?: short?.replace(Cut, "…")
        val tags = meta("og:novel:genre", "og:novel:category", "book:genre", "books:genre")?.split(',', '|', ';', '/')
            ?: page.select("[itemprop=genre]").eachText().flatMap { it.split(',') }.ifEmpty { inList(page) }
        val status = meta("og:novel:status", "og:novel:book_status")?.lowercase().orEmpty()
        return Said(
            story, meta("og:novel:author", "books:author", "book:author") ?: page.selectFirst("[itemprop=author]")?.let { it.attr("content").ifBlank { it.text() } }?.trim()?.takeIf { it.length in 1..60 },
            tags.map { it.trim() }.filter { it.length in 2..30 }.distinctBy { it.lowercase() }.let { if (it.size > 15) emptyList() else it },
            when {
                "ongoing" in status || "updating" in status -> SManga.ONGOING
                "complete" in status || "finish" in status -> SManga.COMPLETED
                "hiatus" in status -> SManga.ON_HIATUS
                else -> SManga.UNKNOWN
            },
        )
    }

    /** "Genre: Action, Fantasy" in the list of facts beside the cover. */
    private fun inList(page: Document): List<String> = page.select(".info-meta li, .info > div, .book-info li, .novel-info li, .post-content_item, .header-stats span")
        .firstOrNull { Regex("""(?i)^\s*(genre|category|categories)""").containsMatchIn(it.text()) }?.select("a")?.eachText().orEmpty()

    /** Paragraphs stay apart; buttons like "See more" aren't part of the story. */
    private fun words(e: Element): String {
        val copy = e.clone()
        copy.select("script, style, button, h1, h2, h3, h4, .more, .showmore").remove()
        val parts = copy.select("p").map { it.text().trim() }.filter { it.isNotEmpty() }
        return (if (parts.isEmpty()) copy.text() else parts.joinToString("\n\n")).trim()
    }
}
