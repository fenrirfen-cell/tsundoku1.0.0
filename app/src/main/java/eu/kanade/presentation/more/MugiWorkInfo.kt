package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Story information for identified books that AniList doesn't list (Reading Atlas, Universe, Release Radar),
 * from the catalogs that do — by the work's exact ids, never by title:
 * - MyAnimeList: related manga / anime with their relation, status, volumes, chapters, dates, cover;
 * - MangaUpdates: related series with their relation, status text, publishers, the community note on what the anime
 *   covers (shown as a community note, never as a verified continuation point);
 * - MangaBaka: status, published dates, totals, cover;
 * - anime adaptations are matched to AniList by their MyAnimeList id (exact), so Watch opens the right show.
 *
 * Nothing is guessed: a field no catalog states stays empty. Fetched in the background after identification
 * ([refresh]), cached two weeks; screens only read the cache ([cached]), so opening the Atlas never waits.
 * Secret Library books are never fetched or returned. Chapter mappings, recaps and continuation points are not
 * affected (they still need exact links and cited sources).
 */
object MugiWorkInfo {

    @Serializable
    data class Related(
        val title: String,
        /** Sequel, Prequel, Side story, Spin-off, Alternative version, Main story, Source, Adaptation. */
        val relation: String,
        val anime: Boolean,
        /** AniList id when known exactly (anime: always, or it isn't offered to Watch). */
        val aniListId: Int? = null,
        val malId: Long? = null,
        val muId: String? = null,
        val cover: String? = null,
        val format: String? = null,
        val status: String? = null,
        val dateText: String? = null,
        val units: String? = null,
        /** Where it was stated (credit). */
        val provider: String,
    )

    @Serializable
    data class Info(
        val status: String? = null,
        val years: String? = null,
        val volumes: Int? = null,
        val chapters: Int? = null,
        val publishers: List<String> = emptyList(),
        val cover: String? = null,
        val related: List<Related> = emptyList(),
        /** MangaUpdates' community note on what the anime adaptation covers ("Chap 0 (S1) / Chap 46 (S2) – …"). */
        val animeNote: String? = null,
        val providers: List<String> = emptyList(),
        val at: Long = 0L,
    )

    /**
     * Artwork for a work's header, with what to fall back on. Only images a permitted catalog actually returned are
     * used (never generated, never guessed): a banner only comes from AniList (books without AniList have none),
     * otherwise the catalog cover, otherwise your own copy's cover; with none of these, [placeholder] is true and the
     * UI shows its plain placeholder. [blurBackground] says the background is a cover used as a blurred backdrop, not a
     * real banner.
     */
    data class Artwork(val banner: String?, val cover: String?, val blurBackground: Boolean, val placeholder: Boolean, val credit: String?)

    fun artwork(aniListBanner: String?, info: Info?, ownCover: String?): Artwork {
        val banner = aniListBanner?.takeIf { it.startsWith("https://") }
        val catalogCover = info?.cover?.takeIf { it.startsWith("https://") }
        val cover = catalogCover ?: ownCover?.takeIf { it.isNotBlank() }
        return Artwork(
            banner = banner,
            cover = cover,
            blurBackground = banner == null && cover != null,
            placeholder = banner == null && cover == null,
            credit = when {
                banner != null -> "AniList"
                catalogCover != null -> info?.providers?.firstOrNull()
                else -> null
            },
        )
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private fun prefs(context: Context) = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_work_info"), Context.MODE_PRIVATE)
    private const val FRESH_MS = 14L * 86_400_000L

    /** What's saved for a book (no network). Secret Library books: nothing, and anything saved is removed. */
    fun cached(context: Context, mangaId: Long): Info? {
        if (Vault.isPrivate(mangaId)) { prefs(context).edit().remove("w$mangaId").apply(); return null }
        return prefs(context).getString("w$mangaId", null)?.let { runCatching { json.decodeFromString(Info.serializer(), it) }.getOrNull() }
    }

    /** Books that need it: identified, not on AniList (AniList books use the Atlas' own AniList data), nothing fresh saved. */
    fun needs(context: Context, m: MugiBookIdentity.Match): Boolean =
        m.identified && m.aniListId == null && m.ids.keys.any { it == "mal" || it == "mu" || it == "mb" } &&
            (cached(context, m.mangaId)?.at ?: 0L) < System.currentTimeMillis() - FRESH_MS

    /** Background: fetches and saves the information for [m] (called by the identification job, one book at a time). */
    suspend fun refresh(context: Context, m: MugiBookIdentity.Match, allowed: () -> Boolean = { true }) {
        if (!allowed() || Vault.isPrivate(m.mangaId)) return
        val target = prefs(context)
        val info = fetch(m.ids) ?: return
        if (!allowed() || Vault.isPrivate(m.mangaId) || !MugiCatalogs.allowed()) return
        target.edit().putString("w${m.mangaId}", json.encodeToString(Info.serializer(), info)).apply()
    }

    // ------------------------------------------------------------------ fetching (exact ids only)

    private fun JsonElement?.obj() = this as? JsonObject
    private fun JsonElement?.arr() = (this as? JsonArray).orEmpty()
    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject?.s(k: String) = this?.get(k).str()

    internal suspend fun fetch(ids: Map<String, String>): Info? {
        val mal = ids["mal"]?.toLongOrNull()?.let { MugiCatalogs.myAnimeListWork(it) }
        val mu = ids["mu"]?.let { BookMatchRules.muNumeric(it)?.toString() ?: it }?.let { MugiCatalogs.mangaUpdatesSeries(it) }
        val mb = ids["mb"]?.toLongOrNull()?.let { MugiCatalogs.mangaBakaWork(it) }
        if (mal == null && mu == null && mb == null) return null
        val animeMal = mal?.get("related_anime").arr().mapNotNull { it.obj()?.get("node").obj().s("id")?.toLongOrNull() }
        val anime = runCatching { MugiCatalogs.aniListAnimeByMal(animeMal) }.getOrDefault(emptyList())
        return merge(mal, mu, mb, anime)
    }

    /** Pure: the catalogs' answers → one [Info] (unit-tested). */
    internal fun merge(mal: JsonObject?, mu: JsonObject?, mb: JsonObject?, anime: List<JsonObject>): Info {
        val providers = listOfNotNull(mal?.let { "MyAnimeList" }, mu?.let { "MangaUpdates" }, mb?.let { "MangaBaka" })
        val related = ArrayList<Related>()
        // MyAnimeList: related manga
        mal?.get("related_manga").arr().forEach { r ->
            val ro = r.obj() ?: return@forEach
            val rel = relationLabel(ro.s("relation_type")) ?: return@forEach
            val n = ro["node"].obj() ?: return@forEach
            related += Related(
                title = n.s("title") ?: return@forEach, relation = rel, anime = false, malId = n.s("id")?.toLongOrNull(),
                cover = n["main_picture"].obj().s("medium"), provider = "MyAnimeList",
            )
        }
        // anime adaptations: only those AniList lists under the same MyAnimeList id (exact)
        val animeRel = mal?.get("related_anime").arr().mapNotNull { r ->
            val ro = r.obj() ?: return@mapNotNull null
            ro["node"].obj().s("id")?.toLongOrNull()?.let { it to (relationLabel(ro.s("relation_type")) ?: "Adaptation") }
        }.toMap()
        anime.forEach { a ->
            val malId = a.s("idMal")?.toLongOrNull() ?: return@forEach
            val t = a["title"].obj()
            val d = a["startDate"].obj()
            related += Related(
                title = t.s("english") ?: t.s("romaji") ?: t.s("native") ?: return@forEach,
                relation = animeRel[malId]?.let { if (it == "Source") "Adaptation" else it } ?: "Adaptation",
                anime = true, aniListId = a.s("id")?.toIntOrNull(), malId = malId, cover = a["coverImage"].obj().s("medium"),
                format = a.s("format")?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }, status = a.s("status"),
                dateText = dateText(d.s("year")?.toIntOrNull(), d.s("month")?.toIntOrNull(), d.s("day")?.toIntOrNull()),
                units = a.s("episodes")?.let { "$it ep" }, provider = "MyAnimeList + AniList",
            )
        }
        // anime MyAnimeList relates to this work but AniList doesn't list: kept with its exact MyAnimeList id only
        // (Cinema opens it through its MyAnimeList / Kitsu ids); format, status and dates unknown, left empty
        val onAniList = anime.mapNotNull { it.s("idMal")?.toLongOrNull() }.toSet()
        mal?.get("related_anime").arr().forEach { r ->
            val ro = r.obj() ?: return@forEach
            val n = ro["node"].obj() ?: return@forEach
            val malId = n.s("id")?.toLongOrNull() ?: return@forEach
            if (malId in onAniList) return@forEach
            val rel = relationLabel(ro.s("relation_type"))?.let { if (it == "Source") "Adaptation" else it } ?: "Adaptation"
            related += Related(
                title = n.s("title") ?: return@forEach, relation = rel, anime = true, malId = malId,
                cover = n["main_picture"].obj().s("medium"), provider = "MyAnimeList",
            )
        }
        // MangaUpdates: related series not already listed (by name)
        mu?.get("related_series").arr().forEach { r ->
            val ro = r.obj() ?: return@forEach
            val rel = relationLabel(ro.s("relation_type")) ?: return@forEach
            val name = ro.s("related_series_name") ?: return@forEach
            // the same book already listed by MyAnimeList (books only; "(Novel)" and other bracketed notes count)
            if (related.any { !it.anime && sameName(it.title, name) }) return@forEach
            related += Related(title = name, relation = rel, anime = false, muId = ro.s("related_series_id"), provider = "MangaUpdates")
        }
        val mbPub = mb?.get("published").obj()
        val years = listOfNotNull(
            mal.s("start_date")?.take(4) ?: mbPub.s("start_date")?.take(4) ?: mu.s("year")?.take(4),
            mal.s("end_date")?.take(4) ?: mbPub.s("end_date")?.take(4),
        ).distinct().joinToString("–").ifBlank { null }
        return Info(
            status = mal.s("status")?.let { malStatus(it) } ?: mb.s("status")?.replaceFirstChar { it.uppercase() }
                ?: mu?.get("completed")?.str()?.let { if (it == "true") "Completed" else null },
            years = years,
            volumes = mal.s("num_volumes")?.toIntOrNull()?.takeIf { it > 0 } ?: mb.s("final_volume")?.toIntOrNull(),
            chapters = mal.s("num_chapters")?.toIntOrNull()?.takeIf { it > 0 } ?: mb.s("total_chapters")?.toIntOrNull()
                ?: mu.s("latest_chapter")?.toIntOrNull(),
            publishers = mu?.get("publishers").arr().mapNotNull { p -> p.obj()?.takeIf { it.s("type") == "Original" }.s("publisher_name") }.distinct().take(4),
            cover = mal?.get("main_picture").obj().s("medium") ?: mb?.get("cover").obj()?.get("x250").obj().s("x1")
                ?: mu?.get("image").obj()?.get("url").obj().s("original"),
            related = related.distinctBy { (if (it.anime) "a" else "m") + it.title.lowercase() },
            animeNote = mu?.get("anime").obj()?.let { a -> listOfNotNull(a.s("start"), a.s("end")).joinToString(" → ").ifBlank { null } },
            providers = providers,
            at = System.currentTimeMillis(),
        )
    }

    private fun sameName(a: String, b: String): Boolean {
        fun k(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKD).lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")
        return k(a) == k(b)
    }

    /** The catalogs' relation names → the Atlas' labels (relations that aren't story works are left out). */
    internal fun relationLabel(raw: String?): String? = when (raw?.lowercase()?.replace('_', ' ')?.replace('-', ' ')?.trim()) {
        "sequel" -> "Sequel"
        "prequel" -> "Prequel"
        "side story" -> "Side story"
        "spin off" -> "Spin-off"
        "alternative version", "alternative setting", "alternate story" -> "Alternative version"
        "parent story", "main story", "full story" -> "Main story"
        "adapted from", "source" -> "Source"
        "adaptation" -> "Adaptation"
        else -> null // character, summary, other, doujinshi …
    }

    private fun malStatus(s: String) = when (s) {
        "finished" -> "Completed"; "currently_publishing" -> "Publishing"; "not_yet_published" -> "Not yet published"
        "on_hiatus" -> "On hiatus"; "discontinued" -> "Discontinued"; else -> s.replaceFirstChar { it.uppercase() }
    }

    private fun dateText(y: Int?, m: Int?, d: Int?): String? {
        y ?: return null
        val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        return when {
            m != null && d != null -> "%04d-%02d-%02d".format(y, m, d)
            m != null -> "${months.getOrElse(m - 1) { "" }} $y".trim()
            else -> y.toString()
        }
    }
}
