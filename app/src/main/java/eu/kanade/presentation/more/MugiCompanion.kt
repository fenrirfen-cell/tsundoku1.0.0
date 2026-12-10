package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Reading Companion for text novels (data only; the screens are Claude 1's). Works for any novel, including original
 * web novels with no catalog entry, from text the reader already has — nothing is downloaded for it.
 *
 * - Optional per book ([setEnabled]); off by default. Stored on the phone per profile
 *   (files/mugi_companion/<profile>/<book>.json); [clear] removes it; [sizeBytes] for storage settings.
 * - Never Secret Library books, never in incognito (the reader doesn't report progress there).
 * - Only what you've read: a passage counts once the reader has stayed past it for a while ([CONFIRM_MS]); the part
 *   of the chapter still on screen is held back. Unread chapters are never processed.
 * - Every name says how sure it is: EXTRACTED (recurring, clear evidence), UNCERTAIN (few mentions / ambiguous),
 *   CONFIRMED (you), DISMISSED (you), CATALOG (matches a catalog character list). Aliases are only suggestions until
 *   you confirm them; "often mentioned with" is a count, never a relationship. Positions are "first recorded in your
 *   reading", not the story's first appearance.
 * - No chapter text is stored: the search index keeps words and where they are (chapter, paragraph).
 */
object MugiCompanion {

    enum class Kind { PERSON, PLACE, GROUP, UNKNOWN }
    enum class Status { EXTRACTED, UNCERTAIN, CONFIRMED, DISMISSED, CATALOG }

    @Serializable
    data class Name(
        val name: String,
        val count: Int = 0,
        val kind: Kind = Kind.UNKNOWN,
        val status: Status = Status.UNCERTAIN,
        /** First recorded in your reading: chapter number and id. */
        val firstChapter: Float? = null,
        val firstChapterId: Long? = null,
        val lastChapter: Float? = null,
        /** Other names that may be the same person/place — suggestions only. */
        val suggestedAliases: List<String> = emptyList(),
        val aliases: List<String> = emptyList(),
        /** Your own note / glossary text for this name. */
        val note: String? = null,
        val evidence: Int = 0,
    )

    @Serializable
    data class Glossary(val term: String, val text: String, val chapter: Float? = null)

    @Serializable
    data class Data(
        val enabled: Boolean = false,
        /** chapter id -> fraction (0..1) of the chapter already processed */
        val processed: Map<Long, Float> = emptyMap(),
        val chapterNumbers: Map<Long, Float> = emptyMap(),
        val names: Map<String, Name> = emptyMap(),
        /** "a|b" -> paragraphs where both names appear */
        val together: Map<String, Int> = emptyMap(),
        /** word -> "chapterId:paragraph" positions (capped) */
        val index: Map<String, List<String>> = emptyMap(),
        val glossary: List<Glossary> = emptyList(),
        val notes: List<String> = emptyList(),
        /** chapter ids in reading order, most recent last (for "recently encountered") */
        val recentChapters: List<Long> = emptyList(),
        /** chapter id -> names seen in it (only the last few chapters kept) */
        val seenIn: Map<Long, List<String>> = emptyMap(),
    )

    const val CONFIRM_MS = 12_000L
    private const val MAX_POSITIONS = 120
    private const val RECENT = 3
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    // ------------------------------------------------------------------ pure extraction (tested)

    private val stop = setOf(
        "the", "a", "an", "i", "he", "she", "it", "they", "we", "you", "his", "her", "their", "our", "my", "your", "its",
        "this", "that", "these", "those", "there", "here", "then", "when", "where", "what", "why", "how", "who", "which",
        "but", "and", "or", "if", "so", "as", "at", "in", "on", "of", "to", "for", "with", "by", "from", "after", "before",
        "chapter", "volume", "book", "part", "prologue", "epilogue", "translator", "editor", "note", "tl", "ed",
        "yes", "no", "oh", "ah", "um", "hmm", "well", "okay", "ok", "hey", "huh", "wow", "please", "sorry", "thank", "thanks",
        "mr", "mrs", "ms", "miss", "sir", "lady", "lord", "god", "heaven", "heavens", "monday", "tuesday", "wednesday",
        "thursday", "friday", "saturday", "sunday", "january", "february", "march", "april", "may", "june", "july",
        "august", "september", "october", "november", "december", "not", "all", "one", "two", "even", "just", "still",
        "now", "only", "perhaps", "maybe", "although", "however", "because", "while", "since", "once", "although",
    )
    private val titles = setOf(
        "lord", "lady", "sir", "elder", "master", "senior", "junior", "brother", "sister", "young", "miss", "madam",
        "king", "queen", "prince", "princess", "duke", "duchess", "count", "countess", "emperor", "empress", "captain",
        "general", "professor", "doctor", "patriarch", "matriarch", "saint", "uncle", "aunt", "grandpa", "granny",
    )
    private val placeWords = setOf(
        "city", "kingdom", "empire", "mountain", "mountains", "valley", "forest", "village", "town", "continent", "realm",
        "palace", "academy", "province", "river", "lake", "sea", "island", "desert", "capital", "region", "dungeon", "tower",
    )
    private val groupWords = setOf(
        "sect", "clan", "guild", "order", "church", "family", "pavilion", "association", "alliance", "company",
        "army", "legion", "council", "school", "faction", "society", "temple", "house",
    )
    private val speech = Regex("""["”]\s*,?\s*(?:said|asked|replied|shouted|whispered|muttered|answered|called|cried)\s+([A-Z][\p{L}'’-]+(?:\s+[A-Z][\p{L}'’-]+)?)""")
    private val capSeq = Regex("""\b([A-Z][\p{L}'’-]+(?:\s+(?:of\s+the\s+|of\s+)?[A-Z][\p{L}'’-]+){0,3})""")

    data class Mention(val name: String, val kind: Kind, val evidence: Int)

    /** Paragraphs of a chapter (HTML or text). */
    fun paragraphs(raw: String): List<String> {
        val text = if (raw.contains('<')) {
            runCatching {
                val doc = org.jsoup.Jsoup.parse(raw)
                val ps = doc.select("p, h1, h2, h3, li, blockquote").map { it.text() }.filter { it.isNotBlank() }
                if (ps.isNotEmpty()) return ps
                doc.text()
            }.getOrDefault(raw.replace(Regex("<[^>]+>"), " "))
        } else raw
        return text.split(Regex("\\n\\s*\\n|\\n")).map { it.trim() }.filter { it.isNotBlank() }
    }

    /** The paragraphs inside the first [fraction] of the chapter (by characters). */
    fun upTo(paragraphs: List<String>, fraction: Float): Int {
        if (fraction >= 0.999f) return paragraphs.size
        val total = paragraphs.sumOf { it.length }.coerceAtLeast(1)
        var acc = 0
        paragraphs.forEachIndexed { i, p ->
            acc += p.length
            if (acc.toFloat() / total > fraction) return i // this paragraph is only partly read: held back
        }
        return paragraphs.size
    }

    /** Names in one paragraph, with kind and evidence (title, speaker, place/group word). */
    fun mentions(paragraph: String): List<Mention> {
        val out = ArrayList<Mention>()
        speech.findAll(paragraph).forEach { m -> out += Mention(m.groupValues[1].trim(), Kind.PERSON, 2) }
        // sentence starts don't count as evidence of a name (any capitalised word can start a sentence)
        val starts = HashSet<Int>()
        Regex("""(^|[.!?]["”’)]?\s+|["“]\s*)([A-Z])""").findAll(paragraph).forEach { starts += it.groups[2]!!.range.first }
        capSeq.findAll(paragraph).forEach { m ->
            val words = m.value.split(Regex("\\s+"))
            var name = m.value
            var lead = words.first().lowercase().trim('\'', '’')
            var kind = Kind.UNKNOWN
            var ev = 0
            if (lead in titles && words.size >= 2) { kind = Kind.PERSON; ev = 1 } // "Elder Mo", "Lord Kael"
            if (lead in stop && words.size >= 2) { name = words.drop(1).joinToString(" "); lead = words[1].lowercase() }
            if (lead in stop && words.size == 1) return@forEach
            val last = name.split(' ').last().lowercase()
            if (last in placeWords) { kind = Kind.PLACE; ev = maxOf(ev, 1) }
            if (last in groupWords) { kind = Kind.GROUP; ev = maxOf(ev, 1) }
            val atStart = m.range.first in starts
            if (atStart && ev == 0 && name.split(' ').size == 1) return@forEach
            if (name.length < 2 || name.lowercase() in stop) return@forEach
            out += Mention(name, kind, ev)
        }
        return out.distinctBy { it.name }
    }

    /** Lower-case words worth indexing for chapter search. */
    fun words(paragraph: String): Set<String> =
        Regex("""[\p{L}\p{N}'’]{3,}""").findAll(paragraph.lowercase()).map { it.value.trim('\'', '’') }.filter { it.length >= 3 && it !in stop }.toSet()

    /** Adds one read paragraph to the data (pure). */
    fun addParagraph(d: Data, chapterId: Long, chapterNo: Float?, index: Int, paragraph: String): Data {
        val found = mentions(paragraph)
        val names = HashMap(d.names)
        found.forEach { m ->
            val prev = names[m.name] ?: Name(m.name, firstChapter = chapterNo, firstChapterId = chapterId)
            val count = prev.count + 1
            val evidence = prev.evidence + m.evidence
            val kind = if (prev.kind == Kind.UNKNOWN) m.kind else prev.kind
            val status = when (prev.status) {
                Status.CONFIRMED, Status.DISMISSED, Status.CATALOG -> prev.status
                // recurring, with evidence: a title, a speaker tag, a place/group word, or a full (two-word) name
                else -> if (count >= 5 || (count >= 3 && (evidence >= 2 || m.name.contains(' ')))) Status.EXTRACTED else Status.UNCERTAIN
            }
            names[m.name] = prev.copy(count = count, evidence = evidence, kind = kind, status = status, lastChapter = chapterNo ?: prev.lastChapter)
        }
        val together = HashMap(d.together)
        val ns = found.filter { it.kind != Kind.PLACE && it.kind != Kind.GROUP }.map { it.name }.sorted()
        for (i in ns.indices) for (j in i + 1 until ns.size) {
            val k = "${ns[i]}|${ns[j]}"
            together[k] = (together[k] ?: 0) + 1
        }
        val idx = HashMap(d.index)
        val pos = "$chapterId:$index"
        words(paragraph).forEach { w ->
            val l = idx[w].orEmpty()
            if (l.size < MAX_POSITIONS && (l.isEmpty() || l.last() != pos)) idx[w] = l + pos
        }
        val seen = d.seenIn[chapterId].orEmpty()
        return d.copy(names = names, together = together, index = idx, seenIn = d.seenIn + (chapterId to (seen + found.map { it.name }).distinct()))
    }

    /** Single-word names that are part of a longer person name ("Kael" in "Kael Ardyn"): alias suggestions only. */
    fun suggestAliases(d: Data): Data {
        val people = d.names.values.filter { it.status != Status.DISMISSED && it.name.contains(' ') && it.kind != Kind.PLACE && it.kind != Kind.GROUP }
        val names = d.names.mapValues { (_, n) ->
            if (n.name.contains(' ')) return@mapValues n
            val holders = people.filter { p -> p.name.split(' ').any { it == n.name } }
            if (holders.size == 1) n.copy(suggestedAliases = (n.suggestedAliases + holders[0].name).distinct()) else n
        }
        return d.copy(names = names)
    }

    /** "Often mentioned with" (counts only, never a relationship). */
    fun mentionedWith(d: Data, name: String, max: Int = 5): List<Pair<String, Int>> =
        d.together.mapNotNull { (k, v) ->
            val (a, b) = k.split('|').let { it[0] to it.getOrElse(1) { "" } }
            when (name) { a -> b to v; b -> a to v; else -> null }
        }.filter { d.names[it.first]?.status != Status.DISMISSED }.sortedByDescending { it.second }.take(max)

    /** Chapter search over what you've read: (chapter id, paragraph number) where every word appears. */
    fun search(d: Data, query: String): List<Pair<Long, Int>> {
        val ws = words(query)
        if (ws.isEmpty()) return emptyList()
        val sets = ws.map { w -> d.index[w].orEmpty().toSet() }
        return sets.reduce { a, b -> a intersect b }.mapNotNull { p ->
            p.split(':').takeIf { it.size == 2 }?.let { it[0].toLongOrNull()?.let { c -> c to (it[1].toIntOrNull() ?: 0) } }
        }.sortedWith(compareBy({ d.chapterNumbers[it.first] ?: Float.MAX_VALUE }, { it.second }))
    }

    /** The directory to show: dismissed names left out, people first, most mentioned first. */
    fun directory(d: Data, kind: Kind? = null): List<Name> =
        d.names.values.filter { it.status != Status.DISMISSED && (it.status != Status.UNCERTAIN || it.count >= 2) && (kind == null || it.kind == kind) }
            .sortedWith(compareBy<Name>({ it.status == Status.UNCERTAIN }, { -it.count }))

    /** Names met in your last few chapters. */
    fun recent(d: Data): List<Name> = d.recentChapters.takeLast(RECENT).flatMap { d.seenIn[it].orEmpty() }.distinct()
        .mapNotNull { d.names[it] }.filter { it.status != Status.DISMISSED && it.status != Status.UNCERTAIN }

    // ------------------------------------------------------------------ storage

    private fun dir(context: Context) = File(context.filesDir, "mugi_companion/${MugiProfileStore.activeId(context)}").apply { mkdirs() }
    private fun file(context: Context, mangaId: Long) = File(dir(context), "$mangaId.json")

    fun load(context: Context, mangaId: Long): Data =
        runCatching { json.decodeFromString(Data.serializer(), file(context, mangaId).readText()) }.getOrDefault(Data())

    private fun save(context: Context, mangaId: Long, d: Data) {
        runCatching { file(context, mangaId).writeText(json.encodeToString(Data.serializer(), d)) }
    }

    suspend fun setEnabled(context: Context, mangaId: Long, on: Boolean) = lock.withLock {
        if (Vault.isPrivate(mangaId)) return@withLock
        save(context, mangaId, load(context, mangaId).copy(enabled = on))
    }

    /** Your corrections: confirm, dismiss, rename kind, merge (an alias you confirm), notes. */
    suspend fun edit(context: Context, mangaId: Long, change: (Data) -> Data) = lock.withLock {
        if (Vault.isPrivate(mangaId)) return@withLock
        save(context, mangaId, change(load(context, mangaId)))
    }

    fun clear(context: Context, mangaId: Long) { file(context, mangaId).delete() }
    fun sizeBytes(context: Context, mangaId: Long): Long = file(context, mangaId).takeIf { it.exists() }?.length() ?: 0L

    // ------------------------------------------------------------------ reading hook

    /** chapter id -> (percent, since) of the last report not yet confirmed */
    private val pending = HashMap<Long, Pair<Int, Long>>()

    /**
     * Called by the novel reader when it saves progress (never in incognito). Processes only the part of the chapter
     * you stayed past: the previous report becomes "read" once [CONFIRM_MS] has passed since it. Runs in the
     * background; never delays reading.
     */
    fun onReadProgress(context: Context, mangaId: Long, chapterId: Long, chapterNo: Float?, text: String?, percent: Int) {
        if (text.isNullOrBlank()) return
        val now = System.currentTimeMillis()
        val confirmed: Int
        synchronized(pending) {
            val prev = pending[chapterId]
            confirmed = if (prev != null && now - prev.second >= CONFIRM_MS) minOf(prev.first, percent) else -1
            if (prev == null || percent != prev.first) pending[chapterId] = percent to now
        }
        if (confirmed <= 0) return
        scope.launch {
            lock.withLock {
                if (Vault.isPrivate(mangaId)) return@withLock
                val d = load(context, mangaId)
                if (!d.enabled) return@withLock
                val done = d.processed[chapterId] ?: 0f
                val target = confirmed / 100f
                if (target <= done) return@withLock
                val ps = paragraphs(text)
                val from = upTo(ps, done)
                val to = upTo(ps, target)
                if (to <= from) return@withLock
                var next = d
                for (i in from until to) next = addParagraph(next, chapterId, chapterNo, i, ps[i])
                next = suggestAliases(next).copy(
                    processed = next.processed + (chapterId to target),
                    chapterNumbers = next.chapterNumbers + (chapterId to (chapterNo ?: -1f)),
                    recentChapters = (next.recentChapters - chapterId + chapterId).takeLast(10),
                )
                // keep "seen in" only for the recent chapters
                next = next.copy(seenIn = next.seenIn.filterKeys { it in next.recentChapters })
                save(context, mangaId, next)
            }
        }
    }
}
