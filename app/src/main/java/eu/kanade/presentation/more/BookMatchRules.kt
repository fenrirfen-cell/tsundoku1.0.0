package eu.kanade.presentation.more

import java.text.Normalizer

/**
 * Pure rules for deciding whether a Library book is a given catalog entry (no Android, no network; unit-tested).
 *
 * Entries can come from several catalogs (AniList, MangaUpdates, MangaBaka, MangaDex, MyAnimeList, Kitsu, Shikimori,
 * Bangumi, RanobeDB, the Knowledge Base). Entries that share an id across catalogs are merged into one work
 * ([cluster]); a work found independently in two catalogs is stronger evidence than one search.
 *
 * - VERIFIED: separate direct catalog observations support the exact title and format, an author agrees,
 *   no observation conflicts, and no competing entry fits as well.
 * - STRONG: legacy verdict retained for compatibility; V2 does not generate title-only automatic matches.
 * - LIKELY / UNSURE: a suggestion, or several possible entries (the person decides).
 * - A novel is never its manga/webtoon adaptation, and manga, manhwa and manhua are never interchangeable.
 * - Missing or placeholder authors ("Unknown", "Updating", "-") are unknown, never a conflict. Names written in
 *   different scripts (추공 / Chugong) can't be compared, so they are unknown too, not a conflict.
 */
object BookMatchRules {

    enum class Verdict { VERIFIED, STRONG, LIKELY, UNSURE, REJECTED }

    /**
     * What the phone knows about a book. [kind] is Smart Sort's answer (MANGA, MANHWA, MANHUA, NOVEL, COMICS) or
     * null; [kindSure] = you chose it yourself (a mismatch then rejects; otherwise it only keeps the match for review).
     */
    data class Local(
        val title: String,
        val altTitles: List<String> = emptyList(),
        val authors: List<String> = emptyList(),
        val isNovel: Boolean = false,
        val kind: String? = null,
        val year: Int? = null,
        val kindSure: Boolean = false,
        val synopsis: String? = null,
    )

    /**
     * A catalog entry (or several merged into one work). [id] = AniList id, 0 when the work has none.
     * [format] is AniList's (MANGA, NOVEL, ONE_SHOT), [country] its country of origin, [kind] the catalog's own type
     * (MANGA, MANHWA, MANHUA, NOVEL, ONESHOT). [ids] = the work's ids in each catalog ("al", "mal", "mu", "mb", "md",
     * "kt", "bgm", "rdb", "nu"). [providers] = the catalogs that returned it.
     */
    data class Candidate(
        val id: Int,
        val names: List<String>,
        val format: String?,
        val country: String? = null,
        val year: Int? = null,
        val staff: List<String> = emptyList(),
        val cover: String? = null,
        val kind: String? = null,
        val ids: Map<String, String> = emptyMap(),
        val providers: List<String> = listOf("AniList"),
        /** Catalogs merged into this work disagree on its format (manga / manhwa / manhua / novel): never automatic. */
        val conflict: Boolean = false,
        val popularity: Int? = null,
        val synopsis: String? = null,
        /** Individual catalog responses retained for verification; never infer corroboration from merged labels. */
        val observations: List<Candidate> = emptyList(),
    ) {
        /** One stable key per work: its AniList id when known, otherwise its first catalog id. */
        val key: String get() = if (id > 0) "al:$id" else ids.entries.sortedBy { it.key }.firstOrNull()?.let { "${it.key}:${it.value}" } ?: "n:${names.firstOrNull()}"
    }

    data class Assessment(val verdict: Verdict, val score: Double, val reasons: List<String>)

    // ------------------------------------------------------------------ text

    fun normalize(s: String): String {
        val n = Normalizer.normalize(s, Normalizer.Form.NFKD).replace(Regex("\\p{M}+"), "").lowercase()
        return n.replace('’', '\'').replace("&", " and ")
            // Strip only known catalog/format labels; preserve meaningful bracketed title text and editions.
            .replace(Regex("[\\[(（【]\\s*(?:official|novel|web novel|light novel|manhua|manhwa|manga|comic|the comic|webtoon|소설|웹소설)\\s*[\\])）】]"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex("\\s+"), " ")
    }

    /** The same text without spaces: "Na Honjaman" = "Na Honja Man", "Chu-Gong" = "Chugong". */
    fun compact(s: String): String = normalize(s).replace(" ", "")

    /** Han, kana or Hangul: compared character by character (these titles have no spaces between words). */
    fun isCjk(s: String): Boolean = s.any { c ->
        val b = Character.UnicodeBlock.of(c)
        b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS || b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            b == Character.UnicodeBlock.HIRAGANA || b == Character.UnicodeBlock.KATAKANA ||
            b == Character.UnicodeBlock.HANGUL_SYLLABLES || b == Character.UnicodeBlock.HANGUL_JAMO ||
            b == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
    }

    private fun bigrams(s: String): List<String> = if (s.length < 2) listOf(s) else (0 until s.length - 1).map { s.substring(it, it + 2) }

    /** Dice over character pairs (counted with repeats). */
    private fun charDice(x: String, y: String): Double {
        val a = bigrams(x).groupingBy { it }.eachCount()
        val b = bigrams(y).groupingBy { it }.eachCount()
        val shared = a.entries.sumOf { (k, n) -> minOf(n, b[k] ?: 0) }
        val total = a.values.sum() + b.values.sum()
        return if (total == 0) 0.0 else 2.0 * shared / total
    }

    /**
     * 0..1. Same words in order scores 1; the same text with different spacing or punctuation 0.98; Chinese,
     * Japanese and Korean by character pairs; otherwise word overlap, with a small bonus when one contains the other.
     */
    fun similarity(a: String, b: String): Double {
        val x = normalize(a)
        val y = normalize(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        val cx = x.replace(" ", "")
        val cy = y.replace(" ", "")
        if (cx == cy) return 0.98
        if (isCjk(cx) || isCjk(cy)) {
            val d = charDice(cx, cy)
            val contained = minOf(cx.length, cy.length) >= 3 && (cx.contains(cy) || cy.contains(cx))
            return minOf(0.97, if (contained) maxOf(d, 0.85) else d)
        }
        val tx = x.split(' ').toSet()
        val ty = y.split(' ').toSet()
        val dice = 2.0 * tx.intersect(ty).size / (tx.size + ty.size)
        val contained = (x.length >= 6 && y.contains(x)) || (y.length >= 6 && x.contains(y)) ||
            (cx.length >= 8 && cy.contains(cx)) || (cy.length >= 8 && cx.contains(cy))
        return minOf(0.97, maxOf(if (contained) maxOf(dice, 0.85) else dice, typoScore(cx, cy)))
    }

    /** Bounded edit distance, only for substantial titles; fuzzy evidence never verifies a work. */
    private fun typoScore(a: String, b: String): Double {
        if (minOf(a.length, b.length) < 6 || maxOf(a.length, b.length) > 160 || kotlin.math.abs(a.length - b.length) > 3) return 0.0
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1)
            next[0] = i + 1
            for (j in b.indices) next[j + 1] = minOf(next[j] + 1, previous[j + 1] + 1, previous[j] + if (a[i] == b[j]) 0 else 1)
            previous = next
        }
        val distance = previous.last()
        return if (distance <= 2) minOf(0.89, 1.0 - distance.toDouble() / maxOf(a.length, b.length)) else 0.0
    }

    private fun exactTitle(local: Local, c: Candidate): Boolean =
        (listOf(local.title) + local.altTitles).any { t ->
            compact(t).isNotEmpty() && c.names.any { compact(t) == compact(it) && versionMarks(t) == versionMarks(it) }
        }

    /** Aggregators and mirrors cannot independently corroborate their own upstream data. */
    private val directProviders = setOf("AniList", "MangaUpdates", "MyAnimeList", "MangaDex", "Kitsu", "Bangumi", "RanobeDB", "Novel Updates", "Royal Road", "Webnovel")

    fun independentCatalogs(c: Candidate): Int = c.providers.filter { it in directProviders }.distinct().size

    private fun observations(c: Candidate): List<Candidate> = c.observations.ifEmpty { listOf(c) }

    /** Each direct provider must independently support the exact title and format. At least one supplies the author;
     * a conflicting author, version, country or year from another direct record blocks verification. */
    private fun corroborated(local: Local, c: Candidate): Boolean {
        val direct = observations(c).filter { it.providers.singleOrNull() in directProviders }
        if (direct.any { authorsAgree(local, it) == false || formatCheck(local, it) != 0 ||
                (local.year != null && it.year != null && kotlin.math.abs(local.year - it.year) > 1) }) return false
        val matching = direct.filter { exactTitle(local, it) && !versionDiffers(local, it) &&
            (it.format != null || it.kind != null) && !it.conflict }
        return matching.mapNotNull { it.providers.singleOrNull() }.distinct().size >= 2 &&
            matching.any { authorsAgree(local, it) == true }
    }

    /** An entry from your own tracker list (read only): the work you track there, linked to catalogs by id. */
    fun fromYourList(c: Candidate): Boolean = c.providers.singleOrNull()?.let { it.startsWith("your ") && it.endsWith(" list") } == true

    /**
     * Your own tracker list as the second witness: the work in your list carries the same catalog id as the
     * direct catalog record (they were clustered by id, never by title), both have the exact title, the catalog
     * record supplies the matching author, and no direct record conflicts (author, format, version, year).
     */
    fun listCorroborated(local: Local, c: Candidate): Boolean {
        val obs = observations(c)
        val direct = obs.filter { it.providers.singleOrNull() in directProviders }
        if (direct.isEmpty() || direct.any { authorsAgree(local, it) == false || formatCheck(local, it) != 0 ||
                (local.year != null && it.year != null && kotlin.math.abs(local.year - it.year) > 1) }) return false
        val catalog = direct.any { exactTitle(local, it) && !versionDiffers(local, it) && (it.format != null || it.kind != null) &&
            !it.conflict && authorsAgree(local, it) == true }
        val list = obs.any { fromYourList(it) && exactTitle(local, it) && !it.conflict && it.ids.isNotEmpty() }
        return catalog && list
    }

    /** A conservative, suggestion-only web-fiction hint from a public catalog description. */
    fun webSerialDescription(description: String?): Boolean {
        val d = description?.lowercase().orEmpty()
        return Regex("(?<![a-z])(?:web[ -]?novels?|web[ -]?serials?|web[ -]seriali[sz]ed novels?|online serial novels?)(?![a-z])").containsMatchIn(d) &&
            !Regex("(?<![a-z])(?:adaptation|adapted|comic|manga|manhwa|manhua|film|television|game|character)(?![a-z])").containsMatchIn(d)
    }

    fun webSerialSuggestion(title: String, label: String, description: String?, id: String): Candidate? {
        if (!Regex("Q[1-9][0-9]{0,15}").matches(id) || compact(title).isEmpty() ||
            compact(title) != compact(label) || !webSerialDescription(description)) return null
        // Search descriptions are not entity claims or independent author evidence.
        return Candidate(0, listOf(label), "NOVEL", kind = "NOVEL", ids = mapOf("wd" to id), providers = listOf("Wikidata search"))
    }

    fun needsWebSerialFallback(local: Local, candidates: List<Candidate>): Boolean {
        if (!local.isNovel && local.kind != "NOVEL") return false
        val best = best(local, candidates) ?: return true
        return best.second.verdict != Verdict.VERIFIED && titleScore(local, best.first) < 0.95
    }

    private fun synopsisOverlap(a: String?, b: String?): Double {
        fun tokens(s: String?) = normalize(s.orEmpty().take(2000)).split(' ').filter { it.length >= 4 }.toSet()
        val x = tokens(a); val y = tokens(b)
        if (minOf(x.size, y.size) < 8) return 0.0
        return 2.0 * x.intersect(y).size / (x.size + y.size)
    }

    fun titleScore(local: Local, c: Candidate): Double =
        (listOf(local.title) + local.altTitles).filter { it.isNotBlank() }
            .maxOfOrNull { t -> c.names.filter { it.isNotBlank() }.maxOfOrNull { similarity(t, it) } ?: 0.0 } ?: 0.0

    enum class Script { LATIN, HANGUL, KANA, HAN, OTHER }

    /** Hangul → Korean, any kana → Japanese, Han only → Chinese, otherwise Latin (or other). */
    fun scriptOf(s: String): Script {
        var han = false
        var latin = false
        for (c in s) {
            when (Character.UnicodeBlock.of(c)) {
                Character.UnicodeBlock.HANGUL_SYLLABLES, Character.UnicodeBlock.HANGUL_JAMO, Character.UnicodeBlock.HANGUL_COMPATIBILITY_JAMO -> return Script.HANGUL
                Character.UnicodeBlock.HIRAGANA, Character.UnicodeBlock.KATAKANA -> return Script.KANA
                Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS, Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A,
                Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS -> han = true
                else -> if (c.isLetter() && c.code < 0x250) latin = true
            }
        }
        return if (han) Script.HAN else if (latin) Script.LATIN else Script.OTHER
    }

    /**
     * The entry's name to show for a book: the one closest to the book's own Library title; when none is close, one
     * in the same script (English stays English, Korean stays Korean, Chinese stays Chinese), never a romanisation or a
     * Japanese name just because a catalog lists it first.
     */
    fun displayName(local: Local, names: List<String>): String {
        val real = names.filter { it.isNotBlank() }.distinct()
        if (real.isEmpty()) return ""
        val title = local.title
        val sims = real.map { it to similarity(title, it) }
        val top = sims.maxOf { it.second }
        if (top >= 0.5) {
            // among (almost) equally close names, the one in the book's own script
            val near = sims.filter { it.second >= top - 0.03 }.map { it.first }
            return near.firstOrNull { scriptOf(it) == scriptOf(title) } ?: near.first()
        }
        val own = scriptOf(title)
        return real.firstOrNull { scriptOf(it) == own }
            ?: local.altTitles.firstNotNullOfOrNull { alt -> real.firstOrNull { similarity(alt, it) >= 0.8 } }
            ?: real.first()
    }

    // ------------------------------------------------------------------ versions (sequels, parts, remakes)

    private val variantWords = setOf(
        "season", "part", "gaiden", "prequel", "sequel", "remake", "remastered", "reboot", "zero", "origins", "spinoff",
        "extra", "extras", "special", "anthology", "colored", "colour", "coloured", "color", "pilot", "oneshot", "returns",
        "continuation", "next", "generation", "2nd", "3rd", "4th", "second", "third", "final", "afterstory", "sidestory",
        "ii", "iii", "iv", "vi", "vii", "viii", "ix",
    )

    /** What makes a title a particular part or version: numbers, years, "Season", "Part", "Remake", "Side Story"… */
    fun versionMarks(title: String): Set<String> {
        val raw = Normalizer.normalize(title, Normalizer.Form.NFKD).lowercase()
        val years = Regex("\\b(19|20)\\d{2}\\b").findAll(raw).map { it.value }.toSet()
        val words = raw.replace("side story", "sidestory").replace("after story", "afterstory").replace("one-shot", "oneshot")
            .replace("one shot", "oneshot").replace("spin-off", "spinoff").replace("spin off", "spinoff")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().split(' ').filter { it.isNotBlank() }
        return words.filter { it in variantWords || it.all(Char::isDigit) }.toSet() + years
    }

    /**
     * The closest names differ only in a version mark: "Solo Leveling" vs "Solo Leveling 2", "Berserk" vs "Berserk
     * (2016)", "… Side Story". Such an entry is never accepted automatically.
     */
    fun versionDiffers(local: Local, c: Candidate): Boolean {
        val pair = (listOf(local.title) + local.altTitles).filter { it.isNotBlank() }.flatMap { t -> c.names.filter { it.isNotBlank() }.map { t to it } }
            .maxByOrNull { (t, n) -> similarity(t, n) } ?: return false
        // compared on the full names (brackets included: "Hunter x Hunter (2011)" is the remake)
        return versionMarks(pair.first) != versionMarks(pair.second)
    }

    /** Long or specific enough that an exact match means something ("Berserk" alone isn't; "Vinland Saga" is). */
    fun distinctive(title: String): Boolean {
        val n = normalize(title)
        if (isCjk(n)) return n.replace(" ", "").length >= 4
        return n.replace(" ", "").length >= 10 || n.split(' ').size >= 3
    }

    // ------------------------------------------------------------------ authors

    private val placeholders = setOf(
        "unknown", "updating", "update", "na", "n a", "tba", "tbd", "various", "various artists", "anonymous", "none",
        "null", "admin", "author", "artist", "author unknown", "unknown author", "not available", "no author", "ongoing",
        "미상", "작가 미상", "未知", "不明", "佚名", "作者不明",
    )

    /** A real person's name (not "Unknown", "Updating", "-", a scan group or a site). */
    fun isRealAuthor(name: String): Boolean {
        val n = normalize(name)
        if (n.length < 2 || n in placeholders) return false
        // a scanlation group or translation team, not the author
        return !Regex("\\b(scans?|scanlations?|translations?|team)\\b").containsMatchIn(n)
    }

    private fun splitAuthors(list: List<String>): List<String> =
        list.flatMap { it.split(',', '&', '/', ';', '、', '，', '×') }.flatMap { it.split(Regex("\\s+and\\s+", RegexOption.IGNORE_CASE)) }
            .map { it.trim() }.filter { it.isNotBlank() && isRealAuthor(it) }

    private fun nameTokens(s: String) = normalize(s).split(' ').filter { it.length >= 2 }.toSet()

    private fun sameName(a: String, b: String): Boolean {
        val ca = compact(a)
        val cb = compact(b)
        if (ca.isEmpty() || cb.isEmpty()) return false
        if (ca == cb) return true // "Chu-Gong" = "Chugong", "Jang Sung-Rak" = "Jang Sungrak"
        if (isCjk(ca) || isCjk(cb)) return false
        val ta = nameTokens(a)
        val ts = nameTokens(b)
        if (ta.isEmpty() || ts.isEmpty()) return false
        // "Last First" and "First Last" both match: compare as word sets; one shared full name is enough
        if (ta == ts || (ta.size >= 2 && ts.containsAll(ta)) || (ts.size >= 2 && ta.containsAll(ts))) return true
        // "Sung-Rak Jang" vs "Jang Sungrak": same letters in another order
        return ta.size >= 2 && ts.size >= 2 && ta.joinToString("").toCharArray().sorted() == ts.joinToString("").toCharArray().sorted()
    }

    /**
     * true = an author matches, false = both sides name real people in a comparable script and none match,
     * null = can't tell (missing, placeholders, or the names are only written in different scripts).
     */
    fun authorsAgree(local: Local, c: Candidate): Boolean? {
        val mine = splitAuthors(local.authors)
        val theirs = splitAuthors(c.staff)
        if (mine.isEmpty() || theirs.isEmpty()) return null
        if (mine.any { a -> theirs.any { sameName(a, it) } }) return true
        // only a conflict when the names could have been compared (same script on both sides)
        val comparable = mine.any { a -> theirs.any { scriptOf(it) == scriptOf(a) } }
        return if (comparable) false else null
    }

    // ------------------------------------------------------------------ format

    /** The catalog's type as MANGA / MANHWA / MANHUA / NOVEL / ONESHOT, or null. */
    fun kindOf(raw: String?): String? {
        val t = raw?.lowercase()?.replace('_', ' ')?.replace('-', ' ')?.trim().orEmpty()
        return when {
            t.isEmpty() -> null
            "manhwa" in t || t == "kr" -> "MANHWA"
            "manhua" in t || t in setOf("cn", "tw", "hk") -> "MANHUA"
            "novel" in t -> "NOVEL"
            "one shot" in t || t == "oneshot" -> "ONESHOT"
            // a fan-made doujinshi is never the work it's based on
            "doujin" in t -> "DOUJINSHI"
            t == "manga" || t == "jp" -> "MANGA"
            else -> null
        }
    }

    private fun isNovelEntry(c: Candidate) = c.format?.uppercase() == "NOVEL" || c.kind == "NOVEL"

    /** The comic's origin: the catalog's own type first, then the country. */
    private fun comicOrigin(c: Candidate): String? = when (c.kind) {
        "MANHWA", "MANHUA" -> c.kind
        "MANGA", "ONESHOT" -> "MANGA"
        else -> when (c.country?.uppercase()) {
            "KR" -> "MANHWA"
            "CN", "TW", "HK" -> "MANHUA"
            "JP" -> "MANGA"
            else -> null
        }
    }

    /** A category is a separate claim from identity: require two direct observations of the same type. */
    fun corroboratedKind(c: Candidate): String? {
        if (c.conflict) return null
        val reports = observations(c).mapNotNull { o ->
            val provider = o.providers.singleOrNull()?.takeIf { it in directProviders } ?: return@mapNotNull null
            if (o.conflict || o.kind == "DOUJINSHI") return null
            val kind = if (isNovelEntry(o)) "NOVEL" else comicOrigin(o) ?: return@mapNotNull null
            provider to kind
        }
        val kinds = reports.map { it.second }.distinct()
        return kinds.singleOrNull()?.takeIf { reports.map { it.first }.distinct().size >= 2 }
    }

    /** Never confuses a novel with its manga/webtoon adaptation; Smart Sort's kind must fit the origin when both are known. */
    fun formatFits(local: Local, c: Candidate): Boolean = formatCheck(local, c) == 0

    /** 0 = fits, 1 = comic origin differs from a guessed kind (keep for review), 2 = never (novel vs comic, or your own kind differs). */
    fun formatCheck(local: Local, c: Candidate): Int {
        val localNovel = local.isNovel || local.kind == "NOVEL"
        if (c.kind == "DOUJINSHI") return 2
        val known = c.format != null || c.kind != null
        if (known && isNovelEntry(c) != localNovel) return 2
        if (localNovel) return 0
        val origin = comicOrigin(c) ?: return 0
        val want = when (local.kind) { "MANHWA", "MANHUA", "MANGA" -> local.kind; else -> return 0 }
        if (origin == want) return 0
        return if (local.kindSure) 2 else 1
    }

    // ------------------------------------------------------------------ merging catalogs

    private val providerOrder = listOf("AniList", "MangaBaka", "MangaUpdates", "MangaDex", "MyAnimeList", "Kitsu", "Shikimori", "RanobeDB", "Bangumi", "Knowledge Base")

    /**
     * Merges entries for the same work from several catalogs: entries sharing an id ("mal:13" in two catalogs) are
     * one work. MyAnimeList / MangaUpdates ids are linked to AniList through the Knowledge Base maps. Two different
     * AniList ids are never merged (a bad link in one catalog can't join two works).
     */
    fun cluster(cands: List<Candidate>, malToAl: Map<Long, Int> = emptyMap(), muToAl: Map<Long, Int> = emptyMap()): List<Candidate> {
        fun withAl(c: Candidate): Candidate {
            val mapped = listOfNotNull(c.id.takeIf { it > 0 }, c.ids["al"]?.toIntOrNull(),
                c.ids["mal"]?.toLongOrNull()?.let { malToAl[it] },
                c.ids["mu"]?.let { muNumeric(it) }?.let { muToAl[it] }).filter { it > 0 }.distinct()
            if (mapped.size > 1) return c.copy(conflict = true)
            val al = mapped.singleOrNull()
            return if (al != null && al > 0) c.copy(id = al, ids = c.ids + ("al" to al.toString())) else c
        }
        val groups = ArrayList<Candidate>()
        for (c0 in cands.map(::withAl)) {
            val hit = groups.indexOfFirst { g ->
                val sameKey = c0.ids.any { (k, v) -> k != "al" && g.ids[k]?.let { sameCatalogId(k, it, v) } == true } || (c0.id > 0 && c0.id == g.id)
                sameKey && !(c0.id > 0 && g.id > 0 && c0.id != g.id)
            }
            if (hit < 0) { groups += c0; continue }
            val g = groups[hit]
            fun originOf(x: Candidate) = if (isNovelEntry(x)) "NOVEL" else comicOrigin(x)
            val clash = (originOf(g) != null && originOf(c0) != null && originOf(g) != originOf(c0)) ||
                g.ids.any { (k, v) -> c0.ids[k]?.let { !sameCatalogId(k, it, v) } == true } ||
                (g.year != null && c0.year != null && kotlin.math.abs(g.year - c0.year) > 1)
            val first = listOf(g, c0).minByOrNull { x -> x.providers.minOfOrNull { p -> providerOrder.indexOf(p).let { if (it < 0) 99 else it } } ?: 99 }!!
            groups[hit] = Candidate(
                id = if (g.id > 0) g.id else c0.id,
                names = (g.names + c0.names).filter { it.isNotBlank() }.distinct(),
                format = first.format ?: g.format ?: c0.format,
                country = first.country ?: g.country ?: c0.country,
                year = listOfNotNull(g.year, c0.year).minOrNull(),
                staff = (g.staff + c0.staff).distinct(),
                cover = g.cover ?: c0.cover,
                kind = first.kind ?: g.kind ?: c0.kind,
                ids = c0.ids + g.ids,
                providers = (g.providers + c0.providers).distinct(),
                conflict = g.conflict || c0.conflict || clash,
                synopsis = first.synopsis ?: g.synopsis ?: c0.synopsis,
                observations = (observations(g) + observations(c0)).distinct(),
            )
        }
        return groups
    }

    /** Compare IDs without changing the forms stored for catalog links. */
    fun sameCatalogId(namespace: String, a: String, b: String): Boolean =
        a == b || (namespace == "mu" && muNumeric(a)?.let { it == muNumeric(b) } == true)

    /** MangaUpdates ids: the API's number, or the base-36 id in its links. */
    fun muNumeric(raw: String): Long? = raw.trim().let { r ->
        // a short all-digit id is MangaUpdates' old numbering (not the current one): not comparable
        r.toLongOrNull()?.takeIf { it >= 10_000_000L } ?: if (r.all(Char::isDigit)) null else runCatching { r.lowercase().toLong(36) }.getOrNull()
    }

    // ------------------------------------------------------------------ decision

    /**
     * [rivals] = the other entries the searches returned (null when no search was made). With no search, nothing can
     * be VERIFIED or STRONG automatically, because competing entries weren't checked.
     */
    fun assess(local: Local, c: Candidate, rivals: List<Candidate>?): Assessment {
        val reasons = ArrayList<String>()
        val fmt = formatCheck(local, c)
        if (fmt == 2) return Assessment(Verdict.REJECTED, 0.0, listOf("format or origin doesn't fit"))
        if (fmt == 1) reasons += "origin differs from Smart Sort"
        val t = titleScore(local, c)
        val a = authorsAgree(local, c)
        if (a == false) return Assessment(Verdict.REJECTED, t, listOf("different author"))
        val yearOk = local.year == null || c.year == null || kotlin.math.abs(local.year - c.year) <= 1
        if (!yearOk) reasons += "year differs"
        val close = rivals?.filter { it.key != c.key && formatCheck(local, it) != 2 && authorsAgree(local, it) != false && titleScore(local, it) >= t - 0.03 }.orEmpty()
        if (close.isNotEmpty()) reasons += "${close.size} similar entr" + if (close.size == 1) "y" else "ies"
        reasons += "title " + (t * 100).toInt() + "%"
        if (a == true) reasons += "author matches"
        val twoCatalogs = independentCatalogs(c) >= 2
        if (twoCatalogs) reasons += "found in " + c.providers.distinct().joinToString(" and ")
        // safeguards: another part / sequel / remake, catalogs disagreeing on the format
        val version = versionDiffers(local, c)
        if (version) reasons += "different part, sequel or version"
        if (c.conflict) reasons += "catalogs disagree on the format"
        val clear = yearOk && fmt == 0 && rivals != null && close.isEmpty() && !version && !c.conflict
        val listed = !twoCatalogs && clear && a == true && exactTitle(local, c) && listCorroborated(local, c)
        if (listed) reasons += "in your tracker list"
        val verdict = when {
            exactTitle(local, c) && a == true && twoCatalogs && clear && corroborated(local, c) -> Verdict.VERIFIED
            // one direct catalog + the same work (same id) in your own tracker list
            listed -> Verdict.VERIFIED
            // two catalogs: the same name (not merely one title containing the other) and nothing competing
            exactTitle(local, c) && clear -> Verdict.LIKELY
            t >= 0.8 && a == true && yearOk && close.isEmpty() && !version && !c.conflict -> Verdict.LIKELY
            t >= 0.6 -> Verdict.UNSURE
            else -> Verdict.REJECTED
        }
        return Assessment(verdict, t + (if (a == true) 0.5 else 0.0) + (if (twoCatalogs) 0.2 else 0.0) + 0.15 * synopsisOverlap(local.synopsis, c.synopsis) - (if (fmt == 1) 0.25 else 0.0), reasons)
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
            local.isNovel.toString(), local.kind.orEmpty(), local.kindSure.toString(), local.synopsis.orEmpty().take(2000), local.year?.toString().orEmpty(), smartSortId?.toString().orEmpty())
            .joinToString("\u0001").hashCode().toString(16)
}
