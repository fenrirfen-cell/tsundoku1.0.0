package eu.kanade.presentation.more

/**
 * Companion 2.0 — pure text rules (unit-tested; no Android):
 * - [Dwell]: which paragraphs you actually read, from what was on screen and for how long (replaces the fixed 12 s).
 * - [relations]: relationship edges only from an evidence sentence ("X's brother Y", "X, the master of Y").
 * - [terms]: glossary term suggestions (the definition always comes from you).
 * - [recap]: extractive recap sentences, ranked by names and terms (labelled "extracted").
 */
object MugiCompanionText {

    // ------------------------------------------------------------------ reading position (viewport dwell)

    const val WORDS_PER_SECOND = 4.0
    const val MIN_PARAGRAPH_MS = 2_000L
    /** Time between two reports is capped (the phone left on a page doesn't read the next ten). */
    const val MAX_STEP_MS = 60_000L

    /** Estimated reading time of a paragraph: words / 4 per second, at least 2 s. */
    fun estimateMs(paragraph: String): Long {
        val words = paragraph.split(Regex("\\s+")).count { it.isNotBlank() }
        return maxOf(MIN_PARAGRAPH_MS, (words / WORDS_PER_SECOND * 1000).toLong())
    }

    /**
     * Viewport dwell for one chapter. Each report says which part of the chapter is on screen (fractions by characters)
     * and when. The time since the previous report is credited to the paragraphs that were on screen, in reading
     * order, each up to its estimated reading time — so slow scrolling at reading speed counts, while flings and jumps
     * (little time per paragraph) don't. TTS: spoken paragraphs count at once. The confirmed position only advances
     * through an unbroken run of read paragraphs from where this reading started.
     */
    class Dwell(paragraphs: List<String>) {
        private val n = paragraphs.size
        private val start = FloatArray(n)
        private val end = FloatArray(n)
        private val need = LongArray(n) { estimateMs(paragraphs[it]) }
        private val have = LongArray(n)
        private val read = BooleanArray(n)
        private var lastTop = -1f
        private var lastBottom = -1f
        private var lastAt = -1L
        private var from = -1
        var confirmed = 0f
            private set

        /** Where this reading started (a jump into the middle doesn't make the skipped part "read"). */
        val startFraction: Float get() = if (from in 0 until n) start[from] else 0f

        init {
            val total = paragraphs.sumOf { it.length }.coerceAtLeast(1).toFloat()
            var acc = 0
            paragraphs.forEachIndexed { i, p -> start[i] = acc / total; acc += p.length; end[i] = acc / total }
        }

        private fun visible(top: Float, bottom: Float): IntRange {
            var a = -1; var b = -1
            for (i in 0 until n) if (end[i] > top && start[i] < bottom) { if (a < 0) a = i; b = i }
            return if (a < 0) IntRange.EMPTY else a..b
        }

        /** A viewport report; returns the new confirmed fraction when it advanced, else null. */
        fun report(top: Float, bottom: Float, nowMs: Long, spoken: Boolean = false): Float? {
            if (n == 0) return null
            val t = top.coerceIn(0f, 1f)
            val b = bottom.coerceIn(t, 1f)
            if (from < 0) from = visible(t, b).firstOrNull() ?: 0
            if (spoken) {
                visible(t, b).forEach { read[it] = true }
            } else if (lastAt >= 0) {
                var budget = (nowMs - lastAt).coerceIn(0, MAX_STEP_MS)
                for (i in visible(lastTop, lastBottom)) {
                    if (budget <= 0) break
                    if (read[i]) continue
                    val add = minOf(budget, need[i] - have[i])
                    have[i] += add; budget -= add
                    if (have[i] >= need[i]) read[i] = true
                }
            }
            lastTop = t; lastBottom = b; lastAt = nowMs
            var i = from.coerceIn(0, n - 1)
            while (i < n && read[i]) i++
            val c = if (i == 0 || i <= from) confirmed else end[i - 1]
            if (c > confirmed + 1e-4f) { confirmed = c; return c }
            return null
        }
    }

    // ------------------------------------------------------------------ relationships (evidence only)

    data class Edge(val a: String, val b: String, val label: String, val quote: String)

    private val kin = "brother|sister|father|mother|son|daughter|master|disciple|wife|husband|fiancée|fiancee|fiance|friend|teacher|student|rival|uncle|aunt|cousin|grandfather|grandmother|servant|subordinate|apprentice|mentor|twin"
    private const val NAME = "([A-Z][\\p{L}'’-]+(?:\\s+[A-Z][\\p{L}'’-]+){0,2})"
    private val possessive = Regex("$NAME['’]s\\s+(?:younger\\s+|older\\s+|elder\\s+|little\\s+|big\\s+)?($kin),?\\s+$NAME")
    private val appositive = Regex("$NAME,\\s+the\\s+(master|leader|patriarch|head|king|queen|lord|captain|founder|son|daughter|disciple|heir|princess|prince)\\s+of\\s+(?:the\\s+)?$NAME")

    /**
     * Edges stated in one paragraph between names you already met: "X's brother Y" → (X, Y, "brother"),
     * "X, the master of Y" → (X, Y, "master of"). Both sides must be known names; the quote is kept short.
     */
    fun relations(paragraph: String, known: Set<String>): List<Edge> {
        val out = ArrayList<Edge>()
        possessive.findAll(paragraph).forEach { m ->
            val a = m.groupValues[1]; val rel = m.groupValues[2].lowercase(); val b = m.groupValues[3]
            if (a in known && b in known && a != b) out += Edge(a, b, rel, quote(paragraph, m.range))
        }
        appositive.findAll(paragraph).forEach { m ->
            val a = m.groupValues[1]; val rel = m.groupValues[2].lowercase() + " of"; val b = m.groupValues[3]
            if (a in known && b in known && a != b) out += Edge(a, b, rel, quote(paragraph, m.range))
        }
        return out.distinctBy { Triple(it.a, it.b, it.label) }
    }

    private fun quote(p: String, r: IntRange): String {
        val s = (r.first - 30).coerceAtLeast(0)
        val e = (r.last + 31).coerceAtMost(p.length)
        return (if (s > 0) "…" else "") + p.substring(s, e).trim() + (if (e < p.length) "…" else "")
    }

    // ------------------------------------------------------------------ glossary suggestions

    private val termWords = setOf(
        "technique", "art", "arts", "sutra", "pill", "realm", "stage", "formation", "array", "skill", "spell", "scripture",
        "method", "elixir", "core", "rank", "class", "tier", "sword", "blade", "fist", "palm", "manual", "bloodline", "artifact",
    )
    private val termSeq = Regex("\\b([A-Z][\\p{L}'’-]+(?:\\s+(?:of\\s+(?:the\\s+)?)?[A-Z][\\p{L}'’-]+){0,4})")

    /** Capitalised phrases ending in a "term word" ("Nine Suns Sword Art", "Foundation Establishment Realm"). */
    fun terms(paragraph: String): List<String> = termSeq.findAll(paragraph).map { it.value.trim() }
        .filter { t -> t.contains(' ') && t.split(' ').last().lowercase() in termWords }.distinct().toList()

    // ------------------------------------------------------------------ extractive recap

    /**
     * Up to [max] sentences of a chapter, in story order, chosen by how many known names and terms they carry
     * (ties: earlier first). Extracted, never rewritten.
     */
    fun recap(paragraphs: List<String>, names: Set<String>, terms: Set<String>, max: Int = 3): List<String> {
        val sentences = paragraphs.flatMap { p -> p.split(Regex("(?<=[.!?][\"”’]?)\\s+")).map { it.trim() } }
            .filter { it.length in 40..320 }
        if (sentences.isEmpty()) return emptyList()
        val scored = sentences.mapIndexed { i, s ->
            val hits = names.count { it.length >= 3 && s.contains(it) } * 2 + terms.count { s.contains(it) }
            Triple(i, s, hits)
        }.filter { it.third > 0 }
        return scored.sortedWith(compareBy({ -it.third }, { it.first })).take(max).sortedBy { it.first }.map { it.second }
    }
}
