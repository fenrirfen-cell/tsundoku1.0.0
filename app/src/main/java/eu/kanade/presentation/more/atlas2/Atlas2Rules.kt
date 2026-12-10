package eu.kanade.presentation.more.atlas2

import eu.kanade.presentation.more.AtlasPlusWork
import eu.kanade.presentation.more.MugiCompanion
import eu.kanade.presentation.more.MugiDiscovery
import eu.kanade.presentation.more.MugiSourceFind

/**
 * Reading Atlas 2.0 — pure rules behind the four tabs (unit-tested; no Android, no network).
 * Nothing here invents a relationship, a range or a number: every label comes from a stated catalog field, and an
 * unknown value stays "Unknown".
 */
object Atlas2Rules {

    // ------------------------------------------------------------------ adaptive layout

    /** Window width classes (Material breakpoints): phone / fold inner screen / tablet (two panes). */
    enum class Width { COMPACT, MEDIUM, EXPANDED }

    fun widthOf(dp: Int): Width = when {
        dp < 600 -> Width.COMPACT
        dp < 840 -> Width.MEDIUM
        else -> Width.EXPANDED
    }

    /** Tool tiles per row: two on phones and cover screens, three on a fold's inner screen, two per pane on tablets. */
    fun tileColumns(w: Width): Int = when (w) {
        Width.COMPACT -> 2
        Width.MEDIUM -> 3
        Width.EXPANDED -> 2
    }

    // ------------------------------------------------------------------ tabs

    enum class Tab(val label: String) { DISCOVERY("Discovery"), STORY_PATHS("Story Paths"), EXPEDITION("Expedition"), COMPANION("Companion") }

    // ------------------------------------------------------------------ text helpers

    /** "12 ep" → "12 episodes", "180 ch" → "180 chapters"; null stays null (never a guessed count). */
    fun unitsText(units: String?): String? {
        val u = units?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val m = Regex("^(\\d+)\\s*(ep|ch|vol)\\b.*").find(u) ?: return u
        val n = m.groupValues[1].toInt()
        val word = when (m.groupValues[2]) { "ep" -> "episode"; "ch" -> "chapter"; else -> "volume" }
        return "$n $word" + if (n == 1) "" else "s"
    }

    /** A chapter number as people write it: 12.0 → "12", 12.5 → "12.5". */
    fun chapterNo(n: Float?): String? = n?.takeIf { it >= 0f }?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }

    /** "Manga · Action · Drama" for a card (format word, then at most two genres). */
    fun formatsLine(c: MugiDiscovery.Card): String = (listOf(c.kind) + c.genres.take(2)).filter { it.isNotBlank() }.joinToString(" · ")

    /** The kind of a related work, in plain words ("Novel", "Comic", "Anime", "Movie"). */
    fun kindWord(format: String?, anime: Boolean): String {
        val f = format?.lowercase().orEmpty()
        return when {
            anime && f == "movie" -> "Movie"
            anime -> "Anime"
            "novel" in f -> "Novel"
            "one shot" in f || "one_shot" in f -> "One-shot"
            else -> "Comic"
        }
    }

    /** The kind of your own book from Smart Sort's label ("Light Novels", "Manhwa", …). */
    fun bookKind(kindLabel: String, isNovel: Boolean): String = when {
        isNovel || kindLabel.contains("novel", ignoreCase = true) -> "Novel"
        kindLabel.isBlank() -> "Comic"
        else -> "Comic"
    }

    /** "Read 124 of 180 chapters on this phone" + fraction, or null when the book has no chapters here. */
    fun progress(read: Int, total: Int): Pair<String, Float>? {
        if (total <= 0) return null
        val r = read.coerceIn(0, total)
        val pct = (r * 100) / total
        return "Read $r of $total chapters on this phone · $pct%" to (r.toFloat() / total)
    }

    // ------------------------------------------------------------------ Story Relationship chain

    /** One step of the Story Relationship chain: a stated work, its role and its stated size. */
    data class ChainNode(
        val title: String,
        /** "Original Novel", "Comic", "Anime", "Movie" */
        val label: String,
        /** "Your book", "Original", "Adaptation" */
        val role: String,
        /** Stated size only ("12 episodes", "96 chapters"); null when the catalog doesn't state it. */
        val detail: String?,
        val work: AtlasPlusWork? = null,
        /** More adaptations of the same kind not shown in the chain (listed under Universe / Story Bridge). */
        val more: Int = 0,
    )

    /**
     * The chain original → your book → comic adaptation → anime, built only from relations the catalog states for
     * this book (Source / Adaptation). Your book is the original unless a Source is stated. Earliest adaptation of each
     * kind first (by stated date; undated last). No chapter ranges are invented: only stated totals.
     */
    fun storyChain(bookTitle: String, bookKind: String, works: List<AtlasPlusWork>): List<ChainNode> {
        val out = ArrayList<ChainNode>()
        val source = works.firstOrNull { it.relation == "Source" }
        if (source != null) {
            out += ChainNode(source.title, "Original " + kindWord(source.format, source.anime), "Original", unitsText(source.units), source)
            out += ChainNode(bookTitle, bookKind, "Your book", null)
        } else {
            out += ChainNode(bookTitle, if (bookKind == "Novel") "Original Novel" else bookKind, "Your book · main series", null)
        }
        val adaptations = works.filter { it.relation == "Adaptation" && it.ref != source?.ref }
            .sortedWith(compareBy({ it.dateText == null }, { it.dateText ?: "" }))
        val byKind = adaptations.groupBy { kindWord(it.format, it.anime) }
        listOf("Comic", "Novel", "Anime", "Movie").forEach { k ->
            val list = byKind[k] ?: return@forEach
            val first = list.first()
            out += ChainNode(first.title, k, "Adaptation", unitsText(first.units), first, more = list.size - 1)
        }
        return out
    }

    /** Main story (sequels / prequels / parent) and extras (side stories, spin-offs, alternative versions); books only. */
    fun mainAndExtras(works: List<AtlasPlusWork>): Pair<List<AtlasPlusWork>, List<AtlasPlusWork>> {
        val books = works.filter { !it.anime }
        val main = books.filter { it.relation == "Prequel" || it.relation == "Sequel" || it.relation == "Main story" }
            .sortedBy { when (it.relation) { "Prequel" -> 0; "Main story" -> 1; else -> 2 } }
        val extras = books.filter { it.relation == "Side story" || it.relation == "Spin-off" || it.relation == "Alternative version" }
        return main to extras
    }

    // ------------------------------------------------------------------ Discovery

    /**
     * Pure (tested): each work once across Discovery's sections (missing installments first, then adaptations,
     * recommendations, creators), so the same title isn't repeated down the page.
     */
    fun deduplicated(
        missing: List<MugiDiscovery.Card>, adaptations: List<MugiDiscovery.Card>,
        recommended: List<MugiDiscovery.Card>, creators: List<MugiDiscovery.Card>,
    ): List<List<MugiDiscovery.Card>> {
        val seen = HashSet<Int>()
        return listOf(missing, adaptations, recommended, creators).map { l -> l.filter { seen.add(it.aniListId) } }
    }

    /**
     * Pure (tested): recommendations taking turns between kinds (manga, manhwa, manhua, light novel …) in their
     * own order, so one kind doesn't fill the list just because the catalogs have more of it.
     */
    fun balanced(cards: List<MugiDiscovery.Card>): List<MugiDiscovery.Card> {
        val queues = cards.groupBy { it.kind }.values.map { ArrayDeque(it) }
        val out = ArrayList<MugiDiscovery.Card>(cards.size)
        while (queues.any { it.isNotEmpty() }) queues.forEach { q -> q.removeFirstOrNull()?.let { out += it } }
        return out
    }

    /** "From page to screen": only real adaptations with a title; one card per work. */
    fun carousel(cards: List<MugiDiscovery.Card>): List<MugiDiscovery.Card> =
        cards.filter { it.title.isNotBlank() && it.title != "Untitled" }.distinctBy { it.aniListId }

    /** What a card's main button does: Watch (released anime), Follow (announced), otherwise Find. */
    enum class CardAction { WATCH, FOLLOW, FIND, NONE }

    fun actionFor(c: MugiDiscovery.Card, watchAvailable: Boolean): CardAction = when {
        c.canFollow -> CardAction.FOLLOW
        c.isAnime && c.canWatch && watchAvailable -> CardAction.WATCH
        c.isAnime -> CardAction.NONE
        else -> CardAction.FIND
    }

    // ------------------------------------------------------------------ Expedition: source availability

    /** States that mean "you can open it now". */
    fun openable(s: MugiSourceFind.State?): Boolean = s == MugiSourceFind.State.IN_LIBRARY || s == MugiSourceFind.State.FOUND

    /** With the toggle on, only works already checked and openable in your sources; anime never pass. */
    fun availableOnly(cards: List<MugiDiscovery.Card>, on: Boolean, state: (MugiDiscovery.Card) -> MugiSourceFind.State?): List<MugiDiscovery.Card> =
        if (!on) cards else cards.filter { !it.isAnime && openable(state(it)) }

    // ------------------------------------------------------------------ Companion

    /** The status label every Companion entry shows. */
    fun statusLabel(s: MugiCompanion.Status): String = when (s) {
        MugiCompanion.Status.EXTRACTED -> "extracted"
        MugiCompanion.Status.UNCERTAIN -> "uncertain"
        MugiCompanion.Status.CONFIRMED -> "your edit"
        MugiCompanion.Status.DISMISSED -> "dismissed"
        MugiCompanion.Status.CATALOG -> "catalog"
    }

    /** "First recorded: Chapter 12" — where it first appeared in YOUR reading, never "first appearance". */
    fun firstRecorded(n: MugiCompanion.Name): String =
        chapterNo(n.firstChapter)?.let { "First recorded: Chapter $it" } ?: "First recorded in your reading"

    /** Directory sections: people; world = places and groups. Dismissed names never shown. */
    fun people(d: MugiCompanion.Data): List<MugiCompanion.Name> =
        (MugiCompanion.directory(d, MugiCompanion.Kind.PERSON) + MugiCompanion.directory(d, MugiCompanion.Kind.UNKNOWN)).filter { it.status != MugiCompanion.Status.DISMISSED }
    fun world(d: MugiCompanion.Data): List<MugiCompanion.Name> =
        (MugiCompanion.directory(d, MugiCompanion.Kind.PLACE) + MugiCompanion.directory(d, MugiCompanion.Kind.GROUP)).filter { it.status != MugiCompanion.Status.DISMISSED }

    /** The furthest chapter processed for this book (your reading position as Companion knows it). */
    fun lastChapter(d: MugiCompanion.Data): String? =
        d.recentChapters.lastOrNull()?.let { d.chapterNumbers[it] }?.let { chapterNo(it) }

    // ------------------------------------------------------------------ spoiler shield

    /** Spoiler modes: Spoiler-safe (default, reset when leaving a story), Reveal one (with warning), Full story (with warning). */
    enum class Shield(val label: String) { SAFE("Spoiler-safe"), REVEAL_ONE("Reveal one"), FULL("Full story") }

    /** Leaving a story always returns to Spoiler-safe. */
    fun shieldOnStoryChange(previousStory: Any?, newStory: Any?, mode: Shield): Shield = if (previousStory != newStory) Shield.SAFE else mode

    // ------------------------------------------------------------------ Companion 2.0

    /** "Kael — brother → Seris" style text for a stated relationship. */
    fun relationText(r: MugiCompanion.Relation): String = "${r.b} is ${r.a}'s ${r.label}".let { if (r.label.endsWith(" of")) "${r.a}, the ${r.label} ${r.b}" else it }

    /** Tags from free text: "#plot theory" → ["plot", "theory"] (lower-case, unique). */
    fun tagsOf(text: String): List<String> = text.split(Regex("[\\s,]+")).map { it.trim().trimStart('#').lowercase() }.filter { it.isNotEmpty() }.distinct()

    /** Notes matching a search (text or tag) and an optional tag, newest first. */
    fun filterNotes(notes: List<MugiCompanion.Note>, query: String, tag: String?): List<MugiCompanion.Note> {
        val q = query.trim().lowercase()
        return notes.filter { n -> (tag == null || tag in n.tags) && (q.isEmpty() || n.text.lowercase().contains(q) || n.tags.any { it.contains(q) }) }
            .sortedByDescending { it.id }
    }
}
