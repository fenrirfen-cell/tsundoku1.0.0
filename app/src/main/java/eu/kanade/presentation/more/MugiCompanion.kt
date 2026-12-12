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
 * - The search index keeps words and where they are (chapter, paragraph). Companion 2.0 also keeps up to 3 extracted
 *   recap sentences per read chapter (last 60 chapters) and short evidence quotes for stated relationships — on this
 *   phone only, per profile, removed with [clear].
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
        // ---- Companion 2.0
        /** name -> chapter numbers where you met it (read chapters only; capped) */
        val appearances: Map<String, List<Float>> = emptyMap(),
        /** relationships stated in a sentence you read (or confirmed by you) */
        val relations: List<Relation> = emptyList(),
        /** suggested glossary terms -> mentions (the definition is always yours) */
        val suggestedTerms: Map<String, Int> = emptyMap(),
        /** chapter id -> extracted recap sentences (read chapters only; the last 60 chapters kept) */
        val recaps: Map<Long, List<String>> = emptyMap(),
        /** your notes with tags (older plain [notes] are moved here on load) */
        val noteItems: List<Note> = emptyList(),
        val catalogCheckedAt: Long = 0,
    )

    @Serializable
    data class Relation(
        val a: String, val b: String, val label: String,
        val chapterId: Long? = null, val chapter: Float? = null, val paragraph: Int? = null,
        /** the sentence it was read in (short) */
        val quote: String? = null,
        val status: Status = Status.EXTRACTED,
    )

    @Serializable
    data class Note(val id: Long, val text: String, val tags: List<String> = emptyList(), val at: Long = 0, val chapter: Float? = null)

    const val CONFIRM_MS = 12_000L
    private const val MAX_POSITIONS = 120
    private const val MAX_APPEARANCES = 200
    private const val MAX_RELATIONS = 300
    private const val MAX_TERMS = 200
    private const val MAX_RECAP_CHAPTERS = 60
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
        "yeah", "yup", "nope", "alright", "right", "wait", "eh", "uh", "ugh", "mm", "phew", "whoa", "geez", "damn",
        "anyway", "also", "both", "every", "each", "some", "nothing", "something", "everyone", "someone", "anyone", "everything",
    )
    /** Honorific suffixes dropped from a name so "Kael-sama" and "Kael" are one person. */
    private val honorifics = Regex("""-(?:san|kun|chan|sama|sensei|senpai|sempai|dono|tan|chin|ssi|nim|hyung|noona|oppa|unnie|sunbae|gege|jiejie|meimei|didi|shixiong|shijie|shidi|shimei)$""", RegexOption.IGNORE_CASE)

    /**
     * Pure (tested): one spelling per name. A possessive ends the name ("Kael's Sword" → "Kael", "Mo’s" → "Mo") and
     * honorific suffixes are dropped ("Kael-sama" → "Kael").
     */
    fun cleanName(raw: String): String {
        val words = raw.trim().split(Regex("\\s+"))
        val out = ArrayList<String>()
        for (w in words) {
            val poss = Regex("""^(.+?)['’]s?$""").find(w)?.takeIf { w.endsWith("'s") || w.endsWith("’s") || w.endsWith("s'") || w.endsWith("s’") }
            if (poss != null) { out += poss.groupValues[1]; break }
            out += w
        }
        return out.joinToString(" ") { it.replace(honorifics, "") }.trim('\'', '’', '-')
    }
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
        speech.findAll(paragraph).forEach { m -> out += Mention(cleanName(m.groupValues[1]), Kind.PERSON, 2) }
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
            name = cleanName(name)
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
            // order-independent (chapters read earlier can be processed later, e.g. by the backfill): earliest / latest
            val earlier = chapterNo != null && chapterNo >= 0 && (prev.firstChapter == null || prev.firstChapter < 0 || chapterNo < prev.firstChapter)
            val later = chapterNo != null && chapterNo >= 0 && (prev.lastChapter == null || chapterNo > prev.lastChapter)
            names[m.name] = prev.copy(
                count = count, evidence = evidence, kind = kind, status = status,
                firstChapter = if (earlier) chapterNo else prev.firstChapter, firstChapterId = if (earlier) chapterId else prev.firstChapterId,
                lastChapter = if (later) chapterNo else prev.lastChapter ?: chapterNo,
            )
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
        // Companion 2.0: appearances per chapter, stated relationships, glossary suggestions
        val apps = HashMap(d.appearances)
        if (chapterNo != null && chapterNo >= 0) found.forEach { m ->
            val l = apps[m.name].orEmpty()
            if (chapterNo !in l && l.size < MAX_APPEARANCES) apps[m.name] = l + chapterNo
        }
        val known = names.filterValues { it.status != Status.DISMISSED }.keys
        val edges = MugiCompanionText.relations(paragraph, known).map {
            Relation(it.a, it.b, it.label, chapterId, chapterNo, index, it.quote)
        }.filter { e -> d.relations.none { it.a == e.a && it.b == e.b && it.label == e.label } }
        val terms = HashMap(d.suggestedTerms)
        MugiCompanionText.terms(paragraph).forEach { t -> if (d.glossary.none { it.term.equals(t, true) }) terms[t] = (terms[t] ?: 0) + 1 }
        return d.copy(
            names = names, together = together, index = idx, seenIn = d.seenIn + (chapterId to (seen + found.map { it.name }).distinct()),
            appearances = apps, relations = (d.relations + edges).takeLast(MAX_RELATIONS),
            suggestedTerms = if (terms.size > MAX_TERMS) terms.entries.sortedByDescending { it.value }.take(MAX_TERMS).associate { it.key to it.value } else terms,
        )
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
        runCatching { json.decodeFromString(Data.serializer(), file(context, mangaId).readText()) }.getOrDefault(Data()).let(::migrate)

    /** Pure: older plain notes become note items (nothing lost). */
    fun migrate(d: Data): Data = if (d.notes.isEmpty()) d else d.copy(
        noteItems = d.noteItems + d.notes.mapIndexed { i, t -> Note(id = i + 1L, text = t) }.filter { n -> d.noteItems.none { it.text == n.text } },
        notes = emptyList(),
    )

    private fun save(context: Context, mangaId: Long, d: Data) {
        runCatching { file(context, mangaId).writeText(json.encodeToString(Data.serializer(), d)) }
    }

    suspend fun setEnabled(context: Context, mangaId: Long, on: Boolean) = lock.withLock {
        if (Vault.isPrivate(mangaId)) return@withLock
        save(context, mangaId, load(context, mangaId).copy(enabled = on))
        forgetEnabled(mangaId)
    }

    /** Your corrections: confirm, dismiss, rename kind, merge (an alias you confirm), notes. */
    suspend fun edit(context: Context, mangaId: Long, change: (Data) -> Data) = lock.withLock {
        if (Vault.isPrivate(mangaId)) return@withLock
        save(context, mangaId, change(load(context, mangaId)))
    }

    fun clear(context: Context, mangaId: Long) { file(context, mangaId).delete(); MugiOcr.clear(context, mangaId) }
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
        // chapters shown by a viewer that reports its viewport are confirmed by dwell time instead (Companion 2.0)
        if (chapterId in viewportChapters) return
        val now = System.currentTimeMillis()
        val confirmed: Int
        synchronized(pending) {
            val prev = pending[chapterId]
            confirmed = if (prev != null && now - prev.second >= CONFIRM_MS) minOf(prev.first, percent) else -1
            if (prev == null || percent != prev.first) pending[chapterId] = percent to now
        }
        if (confirmed <= 0) return
        scope.launch { process(context, mangaId, chapterId, chapterNo, paragraphs(text), confirmed / 100f, 0f) }
    }

    /** Processes the read part of a chapter up to [target] (fraction), skipping anything before [startFraction] not processed yet. */
    private suspend fun process(context: Context, mangaId: Long, chapterId: Long, chapterNo: Float?, ps: List<String>, target: Float, startFraction: Float) = lock.withLock {
        if (Vault.isPrivate(mangaId)) return@withLock
        val d = load(context, mangaId)
        if (!d.enabled) return@withLock
        val done = d.processed[chapterId] ?: 0f
        if (target <= done) return@withLock
        // a jump into the middle of a chapter: the skipped part isn't treated as read
        val from = maxOf(upTo(ps, done), if (startFraction > done) upTo(ps, startFraction) else 0)
        val to = upTo(ps, target)
        if (to <= from) return@withLock
        var next = d
        for (i in from until to) next = addParagraph(next, chapterId, chapterNo, i, ps[i])
        // extracted recap of what you've read of this chapter (sentences, never rewritten)
        val recap = MugiCompanionText.recap(ps.subList(0, to), next.names.filterValues { it.status == Status.EXTRACTED || it.status == Status.CONFIRMED || it.status == Status.CATALOG }.keys, next.glossary.map { it.term }.toSet())
        val recaps = (next.recaps - chapterId) + (chapterId to recap)
        next = suggestAliases(next).copy(
            processed = next.processed + (chapterId to target),
            chapterNumbers = next.chapterNumbers + (chapterId to (chapterNo ?: -1f)),
            recentChapters = (next.recentChapters - chapterId + chapterId).takeLast(10),
            recaps = if (recaps.size > MAX_RECAP_CHAPTERS) recaps.entries.sortedBy { next.chapterNumbers[it.key] ?: -1f }.takeLast(MAX_RECAP_CHAPTERS).associate { it.key to it.value } else recaps,
        )
        // keep "seen in" only for the recent chapters
        next = next.copy(seenIn = next.seenIn.filterKeys { it in next.recentChapters })
        save(context, mangaId, next)
    }

    /**
     * Previously read chapters (see [MugiCompanionBackfill]): processes [text] up to [fraction] like reading would.
     * Same rules: enabled books only, never Secret Library, nothing past [fraction]. True when the chapter is now
     * processed at least that far.
     */
    internal suspend fun backfill(context: Context, mangaId: Long, chapterId: Long, chapterNo: Float?, text: String, fraction: Float): Boolean {
        val ps = paragraphs(text)
        if (ps.isEmpty()) return false
        process(context, mangaId, chapterId, chapterNo, ps, fraction.coerceIn(0f, 1f), 0f)
        return (load(context, mangaId).processed[chapterId] ?: 0f) >= fraction - 0.0001f
    }

    // ------------------------------------------------------------------ viewport hook (Companion 2.0)

    private class Report(val context: Context, val mangaId: Long, val chapterId: Long, val chapterNo: Float?, val text: String, val top: Float, val bottom: Float, val at: Long, val spoken: Boolean)
    private val viewportChapters: MutableSet<Long> = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())
    private val reports = kotlinx.coroutines.channels.Channel<Report>(64, kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
    @Volatile private var worker: kotlinx.coroutines.Job? = null
    private val trackers = LinkedHashMap<Long, Pair<Int, MugiCompanionText.Dwell>>()
    private val enabledCache = java.util.concurrent.ConcurrentHashMap<Long, Pair<Boolean, Long>>()

    /**
     * Called by the novel viewers while you read (never in incognito): which part of the chapter is on screen
     * ([top]..[bottom], fractions of the chapter's text) — or, with [spoken], which part TTS just read. Costs a queue
     * offer on the UI thread; everything else runs in the background, one report at a time.
     */
    fun onViewport(context: Context, mangaId: Long, chapterId: Long, chapterNo: Float?, text: String?, top: Float, bottom: Float, spoken: Boolean = false) {
        if (text.isNullOrBlank()) return
        viewportChapters.add(chapterId)
        if (worker?.isActive != true) synchronized(this) {
            if (worker?.isActive != true) worker = scope.launch { for (r in reports) runCatching { handle(r) } }
        }
        reports.trySend(Report(context.applicationContext, mangaId, chapterId, chapterNo, text, top, bottom, android.os.SystemClock.elapsedRealtime(), spoken))
    }

    private suspend fun handle(r: Report) {
        val now = System.currentTimeMillis()
        val cached = enabledCache[r.mangaId]
        val enabled = if (cached != null && now - cached.second < 30_000) cached.first
        else (!Vault.isPrivate(r.mangaId) && load(r.context, r.mangaId).enabled).also { enabledCache[r.mangaId] = it to now }
        if (!enabled) return
        val key = r.text.hashCode()
        val t = trackers[r.chapterId]?.takeIf { it.first == key }?.second ?: MugiCompanionText.Dwell(paragraphs(r.text)).also {
            trackers[r.chapterId] = key to it
            while (trackers.size > 4) trackers.remove(trackers.keys.first())
        }
        val c = t.report(r.top, r.bottom, r.at, r.spoken) ?: return
        process(r.context, r.mangaId, r.chapterId, r.chapterNo, paragraphs(r.text), c, t.startFraction)
    }

    /** Turning Companion on or off takes effect at once for the viewport hook. */
    internal fun forgetEnabled(mangaId: Long) { enabledCache.remove(mangaId) }

    // ------------------------------------------------------------------ catalog verification (Companion 2.0)

    /** Pure (tested): names you met that match a catalog character list become CATALOG (never adds new names). */
    fun verify(d: Data, catalogNames: List<List<String>>): Data {
        if (catalogNames.isEmpty()) return d
        fun key(s: String) = BookMatchRules.compact(s)
        val keys = catalogNames.flatten().map(::key).filter { it.length >= 3 }.toSet()
        val names = d.names.mapValues { (_, n) ->
            if ((n.status == Status.EXTRACTED || n.status == Status.UNCERTAIN) && (key(n.name) in keys || n.aliases.any { key(it) in keys })) n.copy(status = Status.CATALOG) else n
        }
        return d.copy(names = names)
    }

    /**
     * For a novel identified on AniList: its character list (names, native, alternatives) marks names you already met
     * as CATALOG. At most once a week per book; the list itself is never shown (it can name later characters).
     */
    suspend fun verifyWithCatalog(context: Context, mangaId: Long, aniListId: Int) {
        if (aniListId <= 0 || Vault.isPrivate(mangaId)) return
        val d = load(context, mangaId)
        if (!d.enabled || System.currentTimeMillis() - d.catalogCheckedAt < 7 * 86_400_000L) return
        val q = "query(\$id:Int){Media(id:\$id){characters(perPage:50,sort:[ROLE,RELEVANCE]){nodes{name{full native alternative}}}}}"
        val root = MugiDiscovery.post(q, kotlinx.serialization.json.buildJsonObject { put("id", kotlinx.serialization.json.JsonPrimitive(aniListId)) }) ?: return
        val nodes = ((((root["data"] as? kotlinx.serialization.json.JsonObject)?.get("Media") as? kotlinx.serialization.json.JsonObject)
            ?.get("characters") as? kotlinx.serialization.json.JsonObject)?.get("nodes") as? kotlinx.serialization.json.JsonArray).orEmpty()
        val lists = nodes.mapNotNull { n ->
            val name = (n as? kotlinx.serialization.json.JsonObject)?.get("name") as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            fun str(k: String) = (name[k] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
            listOfNotNull(str("full"), str("native")) + ((name["alternative"] as? kotlinx.serialization.json.JsonArray).orEmpty()
                .mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { p -> p.isString }?.content })
        }
        edit(context, mangaId) { verify(it, lists).copy(catalogCheckedAt = System.currentTimeMillis()) }
    }

    // ------------------------------------------------------------------ backup / restore (Companion 2.0)

    @Serializable
    data class Backup(val version: Int = 1, val books: Map<Long, Data> = emptyMap())

    /** This profile's Companion data (Secret Library books never included). */
    fun export(context: Context): String {
        val books = dir(context).listFiles().orEmpty().mapNotNull { f ->
            val id = f.nameWithoutExtension.toLongOrNull() ?: return@mapNotNull null
            if (Vault.isPrivate(id)) return@mapNotNull null
            id to load(context, id)
        }.toMap()
        return json.encodeToString(Backup.serializer(), Backup(books = books))
    }

    /** Pure (tested): merges a backup into existing data — your edits win, nothing is deleted. */
    fun merge(mine: Data, other: Data): Data = mine.copy(
        enabled = mine.enabled || other.enabled,
        processed = (other.processed.keys + mine.processed.keys).associateWith { maxOf(mine.processed[it] ?: 0f, other.processed[it] ?: 0f) },
        chapterNumbers = other.chapterNumbers + mine.chapterNumbers,
        names = other.names + mine.names.mapValues { (k, n) ->
            val o = other.names[k] ?: return@mapValues n
            if (n.status == Status.CONFIRMED || n.status == Status.DISMISSED) n
            else if (o.status == Status.CONFIRMED || o.status == Status.DISMISSED) o.copy(count = maxOf(n.count, o.count))
            else n.copy(count = maxOf(n.count, o.count), aliases = (n.aliases + o.aliases).distinct(), note = n.note ?: o.note)
        },
        glossary = mine.glossary + other.glossary.filter { g -> mine.glossary.none { it.term.equals(g.term, true) } },
        noteItems = mine.noteItems + other.noteItems.filter { o -> mine.noteItems.none { it.text == o.text } }
            .mapIndexed { i, nItem -> nItem.copy(id = (mine.noteItems.maxOfOrNull { it.id } ?: 0L) + i + 1) },
        relations = mine.relations + other.relations.filter { o -> mine.relations.none { it.a == o.a && it.b == o.b && it.label == o.label } },
        appearances = (other.appearances.keys + mine.appearances.keys).associateWith { ((mine.appearances[it].orEmpty()) + other.appearances[it].orEmpty()).distinct() },
        recaps = other.recaps + mine.recaps,
    )

    /** Imports a backup into this profile (merge; Secret Library books skipped). Returns how many books changed. */
    suspend fun import(context: Context, text: String): Int {
        val b = runCatching { json.decodeFromString(Backup.serializer(), text) }.getOrNull() ?: return -1
        var n = 0
        b.books.forEach { (id, other) ->
            if (Vault.isPrivate(id)) return@forEach
            edit(context, id) { merge(migrate(it), migrate(other)) }
            n++
        }
        return n
    }
}
