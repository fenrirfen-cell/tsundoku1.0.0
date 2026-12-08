package eu.kanade.presentation.more

import java.text.Normalizer

/**
 * Pure rules for deciding whether a Library book is a given AniList entry (no Android, no network; unit-tested).
 *
 * A title match alone never verifies a book. A match is only VERIFIED when the title agrees closely, the authors
 * agree, the format fits (a novel is never its own manga/webtoon adaptation and the other way round), the year (when
 * both are known) is close, and no competing entry fits just as well. Anything less stays a suggestion (LIKELY, the
 * person can confirm it, alone or in bulk) or uncertain (UNSURE, the person picks), or is rejected.
 */
object BookMatchRules {

    enum class Verdict { VERIFIED, LIKELY, UNSURE, REJECTED }

    /** What the phone knows about a book. [kind] is Smart Sort's answer (MANGA, MANHWA, MANHUA, NOVEL, COMICS) or null. */
    data class Local(
        val title: String,
        val altTitles: List<String> = emptyList(),
        val authors: List<String> = emptyList(),
        val isNovel: Boolean = false,
        val kind: String? = null,
        val year: Int? = null,
    )

    /** An AniList entry. [format] is AniList's (MANGA, NOVEL, ONE_SHOT), [country] its country of origin. */
    data class Candidate(
        val id: Int,
        val names: List<String>,
        val format: String?,
        val country: String? = null,
        val year: Int? = null,
        val staff: List<String> = emptyList(),
        val cover: String? = null,
    )

    data class Assessment(val verdict: Verdict, val score: Double, val reasons: List<String>)

    // ------------------------------------------------------------------ text

    fun normalize(s: String): String {
        val n = Normalizer.normalize(s, Normalizer.Form.NFKD).replace(Regex("\\p{M}+"), "").lowercase()
        return n.replace('’', '\'').replace(Regex("[\\[(（【].*?[\\])）】]"), " ") // drop bracketed notes: (Novel), [Official]
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex("\\s+"), " ")
    }

    /** 0..1: same words in order scores 1; otherwise token overlap (Dice) with a small bonus for one containing the other. */
    fun similarity(a: String, b: String): Double {
        val x = normalize(a)
        val y = normalize(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        val tx = x.split(' ').toSet()
        val ty = y.split(' ').toSet()
        val dice = 2.0 * tx.intersect(ty).size / (tx.size + ty.size)
        val contained = (x.length >= 6 && y.contains(x)) || (y.length >= 6 && x.contains(y))
        return minOf(0.99, if (contained) maxOf(dice, 0.85) else dice)
    }

    fun titleScore(local: Local, c: Candidate): Double =
        (listOf(local.title) + local.altTitles).filter { it.isNotBlank() }
            .maxOfOrNull { t -> c.names.filter { it.isNotBlank() }.maxOfOrNull { similarity(t, it) } ?: 0.0 } ?: 0.0

    // ------------------------------------------------------------------ other evidence

    private fun nameTokens(s: String) = normalize(s).split(' ').filter { it.length >= 2 }.toSet()

    /** true = an author matches, false = both sides list people and none match, null = can't tell. */
    fun authorsAgree(local: Local, c: Candidate): Boolean? {
        val mine = local.authors.flatMap { it.split(',', '&', '/', ';') }.map { it.trim() }.filter { it.isNotBlank() }
        if (mine.isEmpty() || c.staff.isEmpty()) return null
        // "Last First" and "First Last" both match: compare as word sets; one shared full name is enough
        return mine.any { a -> val ta = nameTokens(a); ta.isNotEmpty() && c.staff.any { s -> val ts = nameTokens(s); ts.isNotEmpty() && (ta == ts || (ta.size >= 2 && ts.containsAll(ta)) || (ts.size >= 2 && ta.containsAll(ts))) } }
    }

    /** Never confuses a novel with its manga/webtoon adaptation; Smart Sort's kind must fit the country when both are known. */
    fun formatFits(local: Local, c: Candidate): Boolean {
        val f = c.format?.uppercase()
        val candNovel = f == "NOVEL"
        val localNovel = local.isNovel || local.kind == "NOVEL"
        if (f != null && candNovel != localNovel) return false
        val country = c.country?.uppercase()
        if (country.isNullOrEmpty() || localNovel) return true
        return when (local.kind) {
            "MANHWA" -> country == "KR"
            "MANHUA" -> country == "CN" || country == "TW" || country == "HK"
            "MANGA" -> country == "JP"
            else -> true
        }
    }

    // ------------------------------------------------------------------ decision

    /**
     * [rivals] = the other entries a title search returned (null when no search was made). With no search, nothing can
     * be VERIFIED automatically, because competing entries weren't checked.
     */
    fun assess(local: Local, c: Candidate, rivals: List<Candidate>?): Assessment {
        val reasons = ArrayList<String>()
        if (!formatFits(local, c)) return Assessment(Verdict.REJECTED, 0.0, listOf("format or origin doesn't fit"))
        val t = titleScore(local, c)
        val a = authorsAgree(local, c)
        if (a == false) return Assessment(Verdict.REJECTED, t, listOf("different author"))
        val yearOk = local.year == null || c.year == null || kotlin.math.abs(local.year - c.year) <= 1
        if (!yearOk) reasons += "year differs"
        val close = rivals?.filter { it.id != c.id && formatFits(local, it) && authorsAgree(local, it) != false && titleScore(local, it) >= t - 0.03 }.orEmpty()
        if (close.isNotEmpty()) reasons += "${close.size} similar entr" + if (close.size == 1) "y" else "ies"
        reasons += "title " + (t * 100).toInt() + "%"
        if (a == true) reasons += "author matches"
        val verdict = when {
            t >= 0.9 && a == true && yearOk && rivals != null && close.isEmpty() -> Verdict.VERIFIED
            t >= 0.8 && a == true && yearOk && close.isEmpty() -> Verdict.LIKELY
            t >= 0.95 && a == null && yearOk && rivals != null && close.isEmpty() -> Verdict.LIKELY
            t >= 0.6 -> Verdict.UNSURE
            else -> Verdict.REJECTED
        }
        return Assessment(verdict, t + (if (a == true) 0.5 else 0.0), reasons)
    }

    /** The best entry for a book from a list (search results), or null when none is at least UNSURE. */
    fun best(local: Local, candidates: List<Candidate>): Pair<Candidate, Assessment>? =
        candidates.map { it to assess(local, it, candidates) }
            .filter { it.second.verdict != Verdict.REJECTED }
            .sortedWith(compareBy<Pair<Candidate, Assessment>> { it.second.verdict.ordinal }.thenByDescending { it.second.score })
            .firstOrNull()

    /** The few entries worth offering when the person picks (best first). */
    fun choices(local: Local, candidates: List<Candidate>, max: Int = 4): List<Candidate> =
        candidates.map { it to assess(local, it, null) }
            .filter { it.second.verdict != Verdict.REJECTED }
            .sortedByDescending { it.second.score }.take(max).map { it.first }

    /** Changes when anything the phone knows about the book changes, so its match is reconsidered automatically. */
    fun fingerprint(local: Local, smartSortId: Long?): String =
        listOf(normalize(local.title), local.altTitles.joinToString("|") { normalize(it) }, local.authors.joinToString("|") { normalize(it) },
            local.isNovel.toString(), local.kind.orEmpty(), local.year?.toString().orEmpty(), smartSortId?.toString().orEmpty())
            .joinToString("\u0001").hashCode().toString(16)
}
