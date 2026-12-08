package eu.kanade.presentation.more

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/*
 * Reading Assistant decisions on local data only (pure, unit-tested): matching your own books by title,
 * telling kinds apart, ranking suggestions by your own genres, and reading Reading Atlas' cached relations.
 * The caller passes books that are already filtered: Secret Library books never get here.
 */

/** A Library book, kept small (only what the assistant needs). */
data class AssistantBook(
    val mangaId: Long,
    val title: String,
    val cover: String?,
    val genres: List<String>,
    val isNovel: Boolean,
    val readCount: Long,
    val unreadCount: Long,
    val totalChapters: Long,
    val lastRead: Long,
    val latestUpload: Long,
    val dateAdded: Long,
    /** AniList id when the book is linked through Tracking (Reading Atlas uses the same link). */
    val aniListId: Int? = null,
    /** Knowledge Base kind (manga / manhwa / manhua / novel / oneshot) when known. */
    val kbType: String? = null,
)

data class Suggestion(val book: AssistantBook, val reason: String)

object ReadingAssistantBrain {
    private const val DAY = 86_400_000L

    fun normalize(s: String): String = s.lowercase()
        .replace(Regex("[\\p{Punct}’‘“”・]"), " ")
        .replace(Regex("\\b(the|a|an)\\b"), " ")
        .replace(Regex("\\s+"), " ").trim()

    /**
     * Your books whose title matches what you said, best first: exact, then starts-with, then all words
     * present, then most words present (at least half). Nothing is invented when nothing matches.
     */
    fun matchTitle(query: String, books: List<AssistantBook>): List<AssistantBook> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val qWords = q.split(" ").filter { it.isNotBlank() }
        return books.mapNotNull { b ->
            val t = normalize(b.title)
            val score = when {
                t == q -> 100
                t.startsWith(q) -> 80
                t.contains(q) -> 70
                qWords.all { w -> t.split(" ").any { it.startsWith(w) } } -> 60
                else -> {
                    val hit = qWords.count { w -> t.split(" ").any { it == w } }
                    if (qWords.size >= 2 && hit * 2 >= qWords.size) 30 + hit else 0
                }
            }
            if (score > 0) b to score else null
        }.sortedWith(compareByDescending<Pair<AssistantBook, Int>> { it.second }.thenByDescending { it.first.lastRead })
            .map { it.first }
    }

    /**
     * A book's kind: the Knowledge Base `types.json` first; then the Library's own information (novel sources;
     * genre tags such as "Manhwa", "Webtoon", "Long Strip", "Manhua"). Null when it can't be told.
     */
    fun kindOf(b: AssistantBook): ReadType? {
        when (b.kbType) {
            "manga" -> return ReadType.MANGA
            "manhwa" -> return ReadType.MANHWA
            "manhua" -> return ReadType.MANHUA
            "novel" -> return ReadType.NOVEL
            "oneshot", "one_shot", "one-shot" -> return ReadType.ONESHOT
        }
        if (b.isNovel) return ReadType.NOVEL
        val g = b.genres.map { it.lowercase().trim() }
        return when {
            g.any { it == "manhwa" || it == "korean" } -> ReadType.MANHWA
            g.any { it == "manhua" || it == "chinese" } -> ReadType.MANHUA
            g.any { it == "webtoon" || it == "webtoons" || it == "long strip" } -> ReadType.WEBTOON
            g.any { it == "light novel" || it == "web novel" || it == "novel" } -> ReadType.NOVEL
            g.any { it == "oneshot" || it == "one shot" || it == "one-shot" } -> ReadType.ONESHOT
            g.any { it == "manga" || it == "japanese" } -> ReadType.MANGA
            else -> null
        }
    }

    /** Whether a book is of the kind asked for ("webtoon" also accepts manhwa/manhua in long strip). */
    fun isKind(b: AssistantBook, type: ReadType): Boolean {
        val k = kindOf(b) ?: return false
        return k == type || (type == ReadType.WEBTOON && (k == ReadType.MANHWA || k == ReadType.MANHUA) &&
            b.genres.any { it.equals("long strip", true) || it.equals("webtoon", true) }) ||
            (type == ReadType.MANHWA && k == ReadType.WEBTOON)
    }

    /** Books with unread chapters that arrived after you last read them, newest first. */
    fun newChapters(books: List<AssistantBook>): List<AssistantBook> =
        books.filter { it.readCount > 0 && it.unreadCount > 0 && it.latestUpload > it.lastRead && it.lastRead > 0 }
            .sortedByDescending { it.latestUpload }

    /** Your latest reading that still has something to read (for "continue"). */
    fun lastReading(books: List<AssistantBook>): AssistantBook? =
        books.filter { it.lastRead > 0 && it.unreadCount > 0 }.maxByOrNull { it.lastRead }

    /** How much each genre appears in books you've actually read (weights by chapters read, capped). */
    fun genreTaste(books: List<AssistantBook>): Map<String, Double> {
        val read = books.filter { it.readCount > 0 }
        val w = HashMap<String, Double>()
        read.forEach { b ->
            val weight = 1.0 + minOf(b.readCount, 200L) / 50.0
            b.genres.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach { g -> w[g] = (w[g] ?: 0.0) + weight }
        }
        return w
    }

    /**
     * Suggestions from your own Library: books you saved but haven't started, then books you paused (not read in
     * 30 days, unread left), ranked by how well their genres match what you read most. Books read in the last two
     * weeks are left out (that's "continue"). Each suggestion says why.
     */
    fun recommend(books: List<AssistantBook>, now: Long, type: ReadType?, limit: Int = 6): List<Suggestion> {
        val taste = genreTaste(books)
        val top = taste.entries.sortedByDescending { it.value }.take(8).map { it.key }
        val pool = books.filter { type == null || isKind(it, type) }
            .filter { it.lastRead == 0L || now - it.lastRead >= 14 * DAY }
            .filter { (it.readCount == 0L && it.totalChapters > 0) || (it.unreadCount > 0 && it.lastRead > 0 && now - it.lastRead >= 30 * DAY) }
        fun score(b: AssistantBook) = b.genres.sumOf { taste[it.trim()] ?: 0.0 }
        return pool.sortedWith(compareByDescending<AssistantBook> { score(it) }.thenByDescending { it.dateAdded })
            .take(limit)
            .map { b ->
                val shared = b.genres.map { it.trim() }.filter { it in top }.take(2)
                val state = if (b.readCount == 0L) "Saved, not started" else "Paused · ${b.readCount} of ${b.totalChapters} read"
                Suggestion(b, if (shared.isEmpty()) state else "$state · ${shared.joinToString(" & ")}, like what you read most")
            }
    }

    /** One related work from Reading Atlas' cached AniList relations (no new request). */
    data class RelatedWork(
        val aniListId: Int,
        val malId: Int?,
        val title: String,
        val cover: String?,
        val anime: Boolean,
        val relation: String,
        val format: String?,
        val status: String?,
    )

    /** Reads the relations Reading Atlas cached for a book (`mugi_reading_atlas` → `v2m<AniList id>`). */
    fun relatedFromCache(media: JsonObject): List<RelatedWork> =
        ((media["relations"] as? JsonObject)?.get("edges") as? JsonArray).orEmpty().mapNotNull { e ->
            val eo = e as? JsonObject ?: return@mapNotNull null
            val rel = eo["relationType"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val n = eo["node"] as? JsonObject ?: return@mapNotNull null
            if (n["isAdult"]?.jsonPrimitive?.contentOrNull == "true") return@mapNotNull null
            val id = n["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val title = (n["title"] as? JsonObject)?.let { t ->
                listOf("english", "romaji").firstNotNullOfOrNull { k -> t[k]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull }
            } ?: return@mapNotNull null
            val label = when (rel) {
                "SEQUEL" -> "Sequel"; "PREQUEL" -> "Prequel"; "PARENT" -> "Main story"; "SIDE_STORY" -> "Side story"
                "SPIN_OFF" -> "Spin-off"; "ALTERNATIVE" -> "Alternative version"; "ADAPTATION" -> "Adaptation"; "SOURCE" -> "Source"
                else -> return@mapNotNull null
            }
            RelatedWork(
                aniListId = id,
                malId = n["idMal"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull,
                title = title,
                cover = ((n["coverImage"] as? JsonObject)?.get("medium"))?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull,
                anime = n["type"]?.jsonPrimitive?.contentOrNull == "ANIME",
                relation = label,
                format = n["format"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull,
                status = n["status"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull,
            )
        }.distinctBy { it.aniListId }

    /** Narrows related works to what was asked: sequels/prequels, everything, or anime adaptations. */
    fun filterRelated(works: List<RelatedWork>, kind: RelatedKind): List<RelatedWork> = when (kind) {
        RelatedKind.SEQUELS -> works.filter { !it.anime && (it.relation == "Sequel" || it.relation == "Prequel") }
            .sortedBy { if (it.relation == "Sequel") 0 else 1 }
        RelatedKind.ANIME -> works.filter { it.anime }
        RelatedKind.RELATED -> works
    }
}
