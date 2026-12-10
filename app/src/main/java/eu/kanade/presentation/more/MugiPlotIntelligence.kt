package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.vault.Vault
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.*
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.net.URLEncoder

/** Explicit detective search only. Never reads book content, history, tracker credentials or private library entries. */
internal object MugiPlotIntelligence {
    private data class Hit(val title: String, val text: String, val rank: Int)
    private data class Verified(val candidate: BookMatchRules.Candidate, val text: String, val rank: Int)
    private fun JsonObject?.string(key: String): String? = (this?.get(key) as? JsonPrimitive)?.contentOrNull
    private fun JsonObject?.obj(key: String): JsonObject? = this?.get(key) as? JsonObject
    private fun JsonObject?.array(key: String): List<JsonElement> = (this?.get(key) as? JsonArray).orEmpty()
    private fun clean(s: String) = s.replace(Regex("<[^>]+>"), " ").replace("&quot;", "\"").replace("&amp;", "&")
    private fun allowed() = !MugiTrackerLists.incognito() && !Vault.secretView.value && !Vault.readLocked()
    private fun kind(c: BookMatchRules.Candidate): String = when (c.kind) {
        "MANHWA" -> "Manhwa"
        "MANHUA" -> "Manhua"
        "NOVEL" -> if (c.providers.contains("RanobeDB")) "Light novel" else "Novel"
        "MANGA" -> "Manga"
        "ONESHOT" -> "One-shot"
        else -> "Unknown"
    }
    private fun requested(c: MugiExpedition.Clues) = when (c.format) {
        MugiExpedition.Format.MANGA -> "Manga"
        MugiExpedition.Format.MANHWA -> "Manhwa"
        MugiExpedition.Format.MANHUA -> "Manhua"
        MugiExpedition.Format.LIGHT_NOVEL -> "Novel"
        MugiExpedition.Format.ONE_SHOT -> "One-shot"
        null -> ""
    }

    // Wikipedia search is discovery, never proof of identity. Use full sentence (not a bag of keywords).
    private suspend fun wiki(query: String): List<Hit> {
        val q = URLEncoder.encode(query.take(400), "UTF-8")
        val root = MugiCatalogs.paced("en.wikipedia.org", 1_000) {
            Injekt.get<NetworkHelper>().client.newCall(GET("https://en.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=8&srsearch=$q")).awaitSuccess().use {
                Json.parseToJsonElement(it.body.string()) as? JsonObject
            }
        }
        return root.obj("query").array("search").mapIndexedNotNull { i, e ->
            val o = e as? JsonObject ?: return@mapIndexedNotNull null
            val title = o.string("title") ?: return@mapIndexedNotNull null
            Hit(title.replace(Regex("\\s*\\((manga|manhwa|manhua|novel|light novel|web novel|anime|TV series)\\)$", RegexOption.IGNORE_CASE), ""), clean(o.string("snippet").orEmpty()), i + 1)
        }
    }

    private fun exact(p: String, c: BookMatchRules.Candidate) =
        c.names.any { BookMatchRules.compact(it) == BookMatchRules.compact(p) }

    private fun card(c: BookMatchRules.Candidate) = MugiDiscovery.Card(
        section = MugiDiscovery.Section.DETECTIVE, aniListId = c.id, title = c.names.firstOrNull().orEmpty(),
        kind = kind(c), cover = c.cover, dateText = c.year?.toString(), reason = "Possible match",
        catalogRef = c.key,
    )

    suspend fun find(context: Context, clues: MugiExpedition.Clues, title: String?): List<MugiExpedition.Candidate2> = withContext(Dispatchers.IO) {
        if (!allowed()) return@withContext emptyList()
        val profile = MugiProfileStore.activeId(context)
        fun stillAllowed() = allowed() && MugiProfileStore.activeId(context) == profile
        val d = clues.description?.trim()?.take(400).orEmpty()
        val t = title?.trim()?.take(200).orEmpty()
        val verified = LinkedHashMap<String, Verified>()
        val trackerLinks = MugiKnowledge.mangaByTracker(context)
        fun canonical(c: BookMatchRules.Candidate): BookMatchRules.Candidate {
            if (c.id > 0) return c
            val ids = listOfNotNull(c.ids["mu"]?.toLongOrNull()?.let { trackerLinks.second[it] },
                c.ids["mal"]?.toLongOrNull()?.let { trackerLinks.first[it] }).distinct()
            return if (ids.size == 1) c.copy(id = ids.single(), ids = c.ids + ("al" to ids.single().toString())) else c
        }
        fun add(raw: BookMatchRules.Candidate, text: String, rank: Int) {
            val c = canonical(raw)
            if (c.conflict || c.names.isEmpty() || c.ids.isEmpty() || c.key.startsWith("n:")) return
            val old = verified[c.key]
            val merged = if (old == null) c else c.copy(names = (old.candidate.names + c.names).distinct(), providers = (old.candidate.providers + c.providers).distinct(), ids = old.candidate.ids + c.ids, cover = c.cover ?: old.candidate.cover)
            verified[c.key] = Verified(merged, listOfNotNull(old?.text, text).distinct().joinToString(" ").take(4000), minOf(old?.rank ?: rank, rank))
        }
        val novel = clues.format == MugiExpedition.Format.LIGHT_NOVEL
        // Exact-title branch also covers KB entries without AniList. No plot query is sent to title-only catalogs.
        if (t.isNotEmpty()) {
            MugiKnowledge.fuzzyTitles(context, t, 8).filter { it.second >= 0.65 }.forEach { (c, _) -> add(c, "", 1) }
            if (stillAllowed()) MugiCatalogs.mangaUpdates(t, novel).hits.take(8).forEach { add(it, "", 1) }
            if (stillAllowed() && clues.format == null) MugiCatalogs.mangaUpdates(t, true).hits.take(8).forEach { add(it, "", 1) }
            if (stillAllowed()) MugiCatalogs.anilist(t, novel = if (novel) true else null).hits.take(8).forEach { add(it, "", 1) }
        }
        if (d.isNotEmpty() && stillAllowed()) {
            // A bounded second retrieval using broad structured concepts, only if full sentence yielded few hits.
            val primary = wiki(d)
            val concepts = PlotIntelligenceRanker.concepts(d).sorted().take(3)
            val extra = if (primary.size < 4 && concepts.isNotEmpty() && stillAllowed()) wiki(concepts.joinToString(" ") + " " + requested(clues)) else emptyList()
            val hits = (primary + extra).distinctBy { BookMatchRules.compact(it.title) }.take(5)
            val deadline = android.os.SystemClock.elapsedRealtime() + 18_000
            for (h in hits) {
                if (!stillAllowed() || android.os.SystemClock.elapsedRealtime() >= deadline) break
                // Local exact multilingual aliases are preferred; live catalog verifies title, not plot.
                val local = MugiKnowledge.titleCandidates(context, listOf(h.title)).filter { exact(h.title, it) }
                if (local.isNotEmpty()) { local.forEach { add(it, h.text, h.rank) }; continue }
                if (!stillAllowed() || android.os.SystemClock.elapsedRealtime() >= deadline) break
                val al = withTimeoutOrNull(3_500) { MugiCatalogs.anilist(h.title, novel = if (novel) true else null).hits }.orEmpty().filter { exact(h.title, it) }
                al.forEach { add(it, h.text, h.rank) }
                if (al.isEmpty() && stillAllowed()) {
                    val mu = withTimeoutOrNull(3_500) { MugiCatalogs.mangaUpdates(h.title, novel).hits }.orEmpty().filter { exact(h.title, it) }
                    mu.forEach { add(it, h.text, h.rank) }
                    if (mu.isEmpty() && clues.format == null && stillAllowed()) withTimeoutOrNull(3_500) { MugiCatalogs.mangaUpdates(h.title, true).hits }.orEmpty().filter { exact(h.title, it) }.forEach { add(it, h.text, h.rank) }
                }
            }
        }
        if (d.isNotEmpty() && stillAllowed()) {
            val themes = MugiExpedition.TAGS.filterKeys { phrase -> PlotIntelligenceRanker.normalize(d).contains(PlotIntelligenceRanker.normalize(phrase)) }.values.distinct().take(3)
            if (themes.isNotEmpty()) {
                val root = withTimeoutOrNull(5_000) {
                    MugiDiscovery.post(
                        "query(\$tags:[String]){Page(perPage:12){media(type:MANGA,isAdult:false,tag_in:\$tags,sort:POPULARITY_DESC){id idMal format countryOfOrigin title{english romaji native} synonyms startDate{year} coverImage{medium} description(asHtml:false)}}}",
                        buildJsonObject { putJsonArray("tags") { themes.forEach { add(it) } } },
                    )
                }
                root.obj("data").obj("Page").array("media").forEach { e ->
                    val o = e as? JsonObject ?: return@forEach
                    val id = o.string("id")?.toIntOrNull()?.takeIf { it > 0 } ?: return@forEach
                    val names = listOfNotNull(o.obj("title").string("english"), o.obj("title").string("romaji"), o.obj("title").string("native")) +
                        o.array("synonyms").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    val c = BookMatchRules.Candidate(id = id, names = names, format = o.string("format"),
                        country = o.string("countryOfOrigin"), year = o.obj("startDate").string("year")?.toIntOrNull(),
                        cover = o.obj("coverImage").string("medium"), kind = if (o.string("format") == "NOVEL") "NOVEL" else BookMatchRules.kindOf(o.string("countryOfOrigin")),
                        ids = mapOf("al" to id.toString()), providers = listOf("AniList"))
                    add(c, clean(o.string("description").orEmpty()), 9)
                }
            }
        }
        if (!stillAllowed()) return@withContext emptyList()
        // Batch synopsis retrieval rather than one request per work. Only live licensed metadata;
        // don't put catalog descriptions or Wikipedia excerpts into a redistributed KB.
        if (d.isNotEmpty()) {
            val ids = verified.values.map { it.candidate.id }.filter { it > 0 }.distinct().take(20)
            if (ids.isNotEmpty() && stillAllowed()) {
                val root = withTimeoutOrNull(6_000) {
                    MugiDiscovery.post(
                        "query(\$ids:[Int]){Page(perPage:20){media(id_in:\$ids,type:MANGA,isAdult:false){id description(asHtml:false)}}}",
                        buildJsonObject { putJsonArray("ids") { ids.forEach { add(it) } } },
                    )
                }
                val descriptions = root.obj("data").obj("Page").array("media").mapNotNull { e ->
                    val o = e as? JsonObject ?: return@mapNotNull null
                    val id = o.string("id")?.toIntOrNull() ?: return@mapNotNull null
                    id to clean(o.string("description").orEmpty()).take(2500)
                }.toMap()
                verified.entries.forEach { entry ->
                    val v = entry.value
                    descriptions[v.candidate.id]?.takeIf { it.isNotBlank() }?.let { synopsis ->
                        entry.setValue(v.copy(text = (v.text + " " + synopsis).take(4000)))
                    }
                }
            }
        }
        if (!stillAllowed()) return@withContext emptyList()
        val docs = verified.values.map { v -> PlotIntelligenceRanker.Doc(v.candidate.key, v.candidate.names, v.text, if (kind(v.candidate) == "Light novel") "Novel" else kind(v.candidate), v.candidate.year ?: 0, v.rank) }
        val matches = PlotIntelligenceRanker.rank(d, requested(clues), clues.yearApprox ?: 0, docs).associateBy { it.doc.key }
        verified.values.mapNotNull { v ->
            val c = v.candidate
            val m = matches[c.key]
            val titleScore = if (t.isEmpty()) 0.0 else c.names.maxOf { BookMatchRules.similarity(it, t) }
            if (m == null && titleScore < 0.65) return@mapNotNull null
            val desired = requested(clues)
            val actual = kind(c).let { if (it == "Light novel") "Novel" else it }
            if (desired.isNotEmpty() && actual != "Unknown" && actual != desired) return@mapNotNull null
            val evidence = buildList {
                add("Catalog identity: " + c.providers.joinToString())
                if (titleScore >= 0.65) add(if (exact(t, c)) "Exact title alias" else "Similar title")
                if (m != null) {
                    add("Retrieved description: ${m.matchedWords} clue words overlap")
                    if (m.matchedConcepts.isNotEmpty()) add("Related concepts: " + m.matchedConcepts.sorted().joinToString())
                }
            }
            // Not calibrated probabilities. No plot-only hit is promoted to High.
            val conf = if (titleScore >= 0.9 || (m != null && m.matchedWords >= 4 && m.score >= 0.5)) MugiExpedition.Confidence.MEDIUM else MugiExpedition.Confidence.LOW
            MugiExpedition.Candidate2(card(c), evidence, conf, ((titleScore * 2 + (m?.score ?: 0.0)) * 100).toInt())
        }.sortedWith(compareByDescending<MugiExpedition.Candidate2> { it.points }.thenBy { it.card.ref }).take(15)
    }
}
