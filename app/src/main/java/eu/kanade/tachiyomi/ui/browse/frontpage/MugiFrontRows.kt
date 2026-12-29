package eu.kanade.tachiyomi.ui.browse.frontpage

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/**
 * The rows of a site's own front page (owner, Dec 28: "something that checks the website and makes the rows based on
 * what they have"). It learns what a book link looks like from books the source already gave us, walks down the page, and
 * takes the words above each group of books as the row's name. No network and no Android in here, so it can be tested.
 */
object MugiFrontRows {
    data class Book(
        val key: String,
        val url: String,
        val title: String,
        /** As it is on the page; many sites put a small one there. */
        val cover: String,
        val chapter: String?,
        val ago: String?,
        /** The full-size one, if the address says how to get it. It has to be tried first: see MugiFrontLoad. */
        val bigCover: String = big(cover),
    )

    /** [more] is the site's own page behind the row, if it has one. */
    data class Row(val name: String, val books: List<Book>, val more: String?)

    private const val MIN = 4
    private const val MOST = 30
    private const val ROWS = 8
    private const val HERO = "Featured"

    private fun re(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private val Chapter = re("""\b(?:chapter|episode|chap|ch|ep)\.?\s*#?\d+(?:[.\-]\d+)?|#\d+(?:\.\d+)?""")
    private val Volume = re("""\b(?:volume|vol)\.?\s*\d+(?:\.\d+)?""")
    private val UpdateLast = re("""\s+[-\u2013|]\s*updated?\s*$""")
    private val SmallName = Regex("""-\d{2,4}x\d{2,4}(?=\.\w{3,4}$)""")
    private val SizeOnly = re("""^(resize|fit|w|h|width|height|size)=[\dx,%C]+$""")
    private val Ago = re("""\b\d+\s*(?:m|h|d|w|min|mins|hours?|days?|weeks?)\b(?:\s*ago)?""")
    private val NotRows = re("""\breviews?\b|\bsaved\b|notificat|\bnews\b|genre|categor|tag|comment|discord|history|bookmark|partner|sponsor|advert|follow us|login|sign|order by|sort by|coins|purchase|premium|locked|donat|random""")
    private val Skip = re("""^(view|see|show|load|read)?\s*(all|more)\b.*$|^(daily|weekly|monthly|today|day|week|month|all[- ]?time|all|next|prev(ious)?|home|dark\??|switch mode|filter|search|page \d+|\d+)$""")
    private val Junk = re("""^(new|hot|up|end|18\+|full|completed|ongoing|popular|trending|latest|updated?|\d+ \w+ ago)$""")
    private val Says = re("""latest|recent|new|updat|popular|hot|top|trend|recommend|complet|rank|best|rising|most|pick|choice|series|novels?$|manga$|comics?$""")
    private val Menu = re("""^(latest|hot|new|popular|completed|most|top|genres?|search|login|register|contact|about|privacy|terms|dmca|random|history|home)\b.*""")
    private val TitleClass = re("""(^|[-_ ])(tt|title|name)($|[-_ ])""")
    private val TypeFirst = re("""^((18\+|hot|new|up|end|manga|manhwa|manhua|comic|novel)\s+)+(?=\S)""")
    private val PictureLast = re("""\s*\b(cover|poster|thumbnail)$""")
    private val More = re("""\b(all|more)\b|»|›""")
    private val MoreLast = re("""\s*\b((show|view|see) (all|more)|more)$""")
    private val Letter = Regex("""\p{L}""")
    private val Odd = Regex("""[^\p{L}\p{N}_\s&'’!?:,.()/+-]""")
    private val Space = Regex("""\s+""")
    private val Heads = setOf("h1", "h2", "h3", "h4", "h5", "h6")
    private val Edge = charArrayOf(' ', '-', ':', '|', '–')

    // ---- addresses ----

    private fun host(url: String) = url.substringAfter("://", "").substringBefore('/').substringBefore('?').lowercase().removePrefix("www.")

    internal fun absolute(href: String, base: String): String? {
        val h = href.trim()
        val scheme = base.substringBefore("://", "https")
        val root = scheme + "://" + base.substringAfter("://").substringBefore('/')
        return when {
            h.isEmpty() || h.startsWith("#") -> null
            h.startsWith("//") -> "$scheme:$h"
            h.startsWith("http://", true) || h.startsWith("https://", true) -> h
            Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(h) -> null
            h.startsWith("/") -> root + h
            else -> base.substringBefore('?').substringBefore('#').let { if (it.length > root.length) it.substringBeforeLast('/') else it } + "/" + h.removePrefix("./")
        }
    }

    private fun parts(url: String) = url.substringAfter("://").substringBefore('?').substringBefore('#').split('/').drop(1).filter { it.isNotEmpty() }
    private fun ending(part: String) = if ('.' in part) part.substringAfterLast('.') else ""

    /** "/series/ID/Name" a few times: starts with "series", three parts. */
    private class Shape(known: List<String>) {
        private val all = known.map(::parts).filter { it.isNotEmpty() }
        val lengths = all.map { it.size }.toSet()
        val shortest = lengths.minOrNull() ?: 0
        val longest = lengths.maxOrNull() ?: 0
        /** Books under a few different words ("/manga/x" and "/novel/y"): those words, and no others. */
        val firsts = all.map { it[0] }.toSet().takeIf { shortest > 1 && it.size in 2..3 && it.size * 2 <= all.size }
        val start = (0 until shortest).takeWhile { i -> all.map { it[i] }.toSet().size == 1 }.map { all[0][it] }
        val ending = all.map { ending(it.last()) }.toSet().singleOrNull().orEmpty()

        fun key(p: List<String>): String? {
            if (p.size <= start.size || p.subList(0, start.size) != start || p.size < shortest) return null
            if (start.isEmpty()) {
                if (firsts != null && p[0] !in firsts) return null
                if (p.size !in lengths) return null
                if (p.size == 1 && (ending(p[0]) != ending || Menu.matches(p[0]))) return null
            }
            return (if (p.size > longest) p.take(shortest) else p).joinToString("/")
        }
    }

    /** "cover-125x180.jpg" is the small copy of "cover.jpg"; "?resize=165,225" asks for a small one. */
    internal fun big(cover: String): String {
        val ask = cover.substringAfter('?', "")
        val left = ask.split('&').filterNot { SizeOnly.matches(it) }.joinToString("&")
        return cover.substringBefore('?').replace(SmallName, "") + if (left.isEmpty()) "" else "?$left"
    }

    /** Spaces and letters outside plain English, the way a browser sends them. */
    internal fun sendable(url: String): String {
        if (url.all { it in '!'..'~' && it != '"' && it != '<' && it != '>' }) return url
        val out = StringBuilder()
        for (b in url.toByteArray()) {
            val c = b.toInt() and 0xff
            if (c in 0x21..0x7e && c.toChar() !in "\"<>") out.append(c.toChar()) else out.append('%').append("%02X".format(c))
        }
        return out.toString()
    }

    // ---- words ----

    /** All the words in a box, also of boxes that sit side by side ("Name" + "Chapter 5" isn't "NameChapter 5"). */
    private fun words(e: Element): String {
        val out = StringBuilder()
        e.nodeStream(TextNode::class.java).forEach { if (!it.isBlank) out.append(it.text().trim()).append(' ') }
        return out.trim().replace(Space, " ")
    }

    private fun label(h: Element): String {
        val out = ArrayList<String>()
        h.nodeStream(TextNode::class.java).forEach { t ->
            val w = t.text().trim()
            if (w.isEmpty()) return@forEach
            var inLink = false
            var p = t.parent() as? Element
            while (p != null && p !== h) {
                if (p.normalName() == "button") return@forEach
                if (p.normalName() == "a") inLink = true
                p = p.parent()
            }
            // "Hot Series [Monthly]", "Popular [View all]"
            if ((inLink || out.isNotEmpty()) && Skip.containsMatchIn(w)) return@forEach
            out += w
        }
        return out.joinToString(" ").replace(Space, " ")
    }

    private fun tidy(text: String, site: String): String {
        var t = text.replace(Odd, " ").replace(Space, " ").trim(*Edge, '.').replace(MoreLast, "").trim(*Edge)
        // a sentence, not a name
        if (t.length > 34) t = if (re("latest|recent").containsMatchIn(t)) "Latest updates" else HERO
        if (t.length > 4 && t.any { it.isUpperCase() } && t.none { it.isLowerCase() }) t = t.lowercase().replaceFirstChar { it.uppercase() }
        val a = plain(site)
        val b = plain(t)
        return if (a.length > 3 && b.length > 3 && (a in b || b in a)) HERO else t
    }

    private fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** The biggest one the page offers. */
    private fun picture(e: Element, base: String): String? {
        for (img in e.select("img, source")) {
            for (a in listOf("data-srcset", "srcset")) {
                // "small.jpg 125w, large.jpg 500w"; only where every one says its size
                val sizes = img.attr(a).split(Regex(""",\s+|,(?=https?:|/)""")).map { it.trim().split(Space) }.filter { it.size == 2 }
                sizes.maxByOrNull { it[1].dropLast(1).toDoubleOrNull() ?: 0.0 }?.let { b -> absolute(b[0], base)?.let { return sendable(it) } }
            }
            for (a in listOf("data-src", "data-lazy-src", "data-original", "data-cfsrc", "data-lazy", "src", "srcset")) {
                val v = img.attr(a).trim()
                if (v.isEmpty() || v.startsWith("data:")) continue
                return sendable(absolute(if (a == "srcset") v.split(Space)[0].trimEnd(',') else v, base) ?: continue)
            }
        }
        return null
    }

    private class Found(val key: String, val url: String, var title: String?, var cover: String?, var chapter: String?, var ago: String?)

    private fun book(e: Element, key: String, base: String, site: String): Found {
        val text = words(e)
        val links = e.select("a[href]")
        val own = links.filter { key in it.attr("href") }
        // best first: the link's own title, a heading, a box called title, the link's words, the picture's words
        val names = own.asSequence().map { it.attr("title") } +
            e.select("h1, h2, h3, h4, h5, h6").asSequence().map(::words) +
            e.select("[class]").asSequence().filter { TitleClass.containsMatchIn(it.className()) }.map(::words) +
            own.asSequence().map(::words) +
            e.select("img").asSequence().map { it.attr("alt").ifBlank { it.attr("title") } }
        val good = names.map { clean(it, site) }.filter {
            it.length in 2..160 && !it.all(Char::isDigit) && !Skip.containsMatchIn(it) && !Junk.matches(it)
        }.toList()
        // a site that cuts long names off often has the whole one somewhere else in the box
        val title = good.firstOrNull()?.let { first ->
            val start = first.removeSuffix("...").removeSuffix("…").trim()
            if (start.length == first.length) first else good.firstOrNull { it.length > first.length && it.startsWith(start, true) } ?: first
        } ?.let { t -> good.firstOrNull { shorter(it, t) } ?: t } ?: good.firstOrNull()
        // not from the title: "186 Days to ..." isn't when it came out
        val rest = title?.let { text.replace(it, " ") } ?: text
        val url = own.firstNotNullOfOrNull { a -> absolute(a.attr("href"), base)?.let(::sendable) } ?: (base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore('/') + "/" + key)
        return Found(key, url, title, picture(e, base), (Chapter.find(rest) ?: Volume.find(rest))?.value, Ago.find(rest)?.value)
    }

    /** The name with more words glued on ("Darwin Jihen Darwin's Incident"); half a sentence is no name. */
    private fun shorter(name: String, t: String): Boolean {
        val at = t.indexOf(name)
        return name.length >= 10 && name.length < t.length * .7 && at >= 0 && t.substring(at + name.length).trimStart().firstOrNull()?.isLowerCase() != true
    }

    private fun clean(name: String, site: String): String {
        var n = ((Chapter.find(name) ?: Volume.find(name))?.let { name.substring(0, it.range.first) } ?: name).replace(PictureLast, "").replace(UpdateLast, "")
        // "Read it on SiteName"
        if (site.length > 3 && re("""\bon \W*""" + Regex.escape(site)).containsMatchIn(n)) n = n.replace(Regex("""\s+on \S+(\.\w+)?$"""), "")
        return n.replace(TypeFirst, "").trim(*Edge)
    }

    // ---- the page ----

    private class Word(val text: String, val head: Int, val link: Boolean)
    private class Part(val name: String?, var box: Element?, val more: String?) { val items = ArrayList<Pair<Element, String>>() }

    /** The rows of [html], the page at [base]. [known] = addresses of books this source gave us (its popular list). */
    fun read(html: String, base: String, known: List<String>): List<Row> {
        val books = known.mapNotNull { absolute(it, base) }.distinct()
        if (books.size < 3) return emptyList()
        val shape = Shape(books)
        val here = host(base)
        val site = here.substringBefore('.')
        val doc = Jsoup.parse(html, base)
        doc.select("script, style, footer, nav, noscript, template, select, option").remove()
        val top = doc.body() ?: return emptyList()

        // every box: which books are inside it?
        val inside = HashMap<Element, HashSet<String>>()
        for (a in top.select("a[href]")) {
            val url = absolute(a.attr("href"), base) ?: continue
            if (host(url) != here) continue
            val key = shape.key(parts(url)) ?: continue
            var e: Element? = a
            while (e != null) { inside.getOrPut(e) { HashSet() }.add(key); e = e.parent() }
        }

        // the biggest box with one book in it is that book; the words in between are names of rows
        val found = ArrayList<Part>()
        var now = Part(null, null, null)
        var words = ArrayList<Word>()
        var links = ArrayList<Element>()

        fun goes(): String? = links.asReversed().firstNotNullOfOrNull { a ->
            val t = words(a).ifBlank { a.attr("title").ifBlank { a.attr("aria-label") } }
            absolute(a.attr("href"), base)?.takeIf { More.containsMatchIn(t) && host(it) == here && parts(it).isNotEmpty() }
        }

        fun walk(e: Element, inLink: Boolean) {
            for (n in e.childNodes()) {
                if (n is TextNode) {
                    val t = n.text().trim()
                    if (t.length in 3..45 && Letter.containsMatchIn(t)) words.add(Word(t, 0, inLink))
                    continue
                }
                val c = n as? Element ?: continue
                val name = c.normalName()
                val mine = inside[c]
                if (name == "a" && mine == null && c.hasAttr("href")) links.add(c)
                if (mine?.size == 1) {
                    val head = words.lastOrNull { it.head > 0 }?.let { if (it.head == 1 && !Says.containsMatchIn(it.text)) HERO else it.text }
                    val called = head ?: words.lastOrNull { it.head == 0 && !it.link && !Skip.containsMatchIn(it.text) }?.text.takeIf { now.box !== e }
                    if (called != null || now.name == null && now.items.isEmpty()) now = Part(called, e, goes()).also { found.add(it) }
                    now.box = e
                    words = ArrayList()
                    links = ArrayList()
                    now.items.add(c to mine.first())
                    continue
                }
                if (name in Heads && mine == null) {
                    val t = label(c)
                    if (t.length in 3..80) words.add(Word(t, name[1].digitToInt(), false))
                    links.addAll(c.select("a[href]"))
                    continue
                }
                walk(c, inLink || name == "a")
            }
        }
        walk(top, false)

        val rows = found.map { p -> p to p.items.map { (e, key) -> book(e, key, base, site) } }
        fillCovers(rows.flatMap { it.second }, shape.start)
        return choose(rows, site)
    }

    /** Rows with only names: the cover from elsewhere on the page, or worked out when every cover has its book's id in it. */
    private fun fillCovers(all: List<Found>, start: List<String>) {
        // one picture on many different books is a "loading" picture
        val same = HashMap<String, HashSet<String>>()
        for (b in all) b.cover?.let { same.getOrPut(it) { HashSet() }.add(b.key) }
        for (b in all) if (b.cover?.let { same.getValue(it).size >= 3 } == true) b.cover = null
        val seen = HashMap<String, String>()
        val ways = HashMap<Pair<Int, String>, HashSet<String>>()
        for (b in all) {
            val cover = b.cover ?: continue
            seen.putIfAbsent(b.key, cover)
            b.key.split('/').forEachIndexed { i, part ->
                if (part.length >= 4 && part !in start && cover.indexOf(part).let { it >= 0 && it == cover.lastIndexOf(part) }) {
                    ways.getOrPut(i to cover.replace(part, "{}")) { HashSet() }.add(b.key)
                }
            }
        }
        val way = ways.maxByOrNull { it.value.size }?.takeIf { it.value.size >= 8 && it.value.size >= .9 * seen.size }?.key
        for (b in all) if (b.cover == null) {
            b.cover = seen[b.key] ?: way?.let { (i, how) -> b.key.split('/').getOrNull(i)?.let { how.replace("{}", it) } }
        }
    }

    private fun choose(parts: List<Pair<Part, List<Found>>>, site: String): List<Row> {
        val out = ArrayList<Row>()
        for ((part, list) in parts) {
            if (out.size == ROWS) break
            val name = part.name?.let { tidy(it, site) } ?: HERO
            if (name.isEmpty() || NotRows.containsMatchIn(name)) continue
            // cover and words can be in separate boxes: put them together
            val one = LinkedHashMap<String, Found>()
            for (b in list) {
                val had = one[b.key]
                if (had == null) one[b.key] = b else {
                    had.title = had.title ?: b.title; had.cover = had.cover ?: b.cover
                    had.chapter = had.chapter ?: b.chapter; had.ago = had.ago ?: b.ago
                }
            }
            if (one.size < MIN || one.values.count { it.cover != null } < .6 * one.size) continue
            val books = one.values.mapNotNull { b -> Book(b.key, b.url, b.title ?: return@mapNotNull null, b.cover ?: return@mapNotNull null, b.chapter, b.ago) }
            if (books.size < MIN) continue
            val keys = books.map { it.key }.toSet()
            if (out.any { r -> r.name.equals(name, true) || r.books.count { it.key in keys } >= .8 * keys.size }) continue
            out += Row(name, books.take(MOST), part.more)
        }
        return out
    }
}
