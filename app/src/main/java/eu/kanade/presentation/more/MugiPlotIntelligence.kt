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
import okhttp3.Headers

/** Explicit detective search only. Never reads book content, history, tracker credentials or private library entries. */
internal object MugiPlotIntelligence {
    private data class Hit(val title: String, val text: String, val rank: Int)
    private data class Verified(val candidate: BookMatchRules.Candidate, val text: String, val rank: Int, val titlePrior: Double = 0.0, val fullSynopsis: Boolean = false)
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
    private suspend fun wiki(query: String, language: String = "en", diagnostics: MutableMap<String, Int>? = null): List<Hit> {
        require(language in setOf("en", "ko", "zh", "ja", "es"))
        val host = "$language.wikipedia.org"
        val q = URLEncoder.encode(query.take(400), "UTF-8")
        val headers = Headers.Builder().add("User-Agent", "MugiVerse/1.0 (https://github.com/fenrirfen-cell/Mugiverse; story identification)").build()
        val root = MugiCatalogs.paced(host, 1_000) {
            Injekt.get<NetworkHelper>().client.newCall(GET("https://$host/w/api.php?action=query&list=search&format=json&srnamespace=0&srlimit=12&srprop=snippet%7Credirecttitle%7Credirectsnippet&srsearch=$q", headers)).awaitSuccess().use {
                Json.parseToJsonElement(it.body.string()) as? JsonObject
            }
        }
        val rows = root.obj("query").array("search")
        diagnostics?.let {
            it["wikiResponses"] = (it["wikiResponses"] ?: 0) + if (root != null) 1 else 0
            it["wikiHits"] = (it["wikiHits"] ?: 0) + rows.size
        }
        return rows.flatMapIndexed { i, e ->
            val o = e as? JsonObject ?: return@flatMapIndexed emptyList()
            val title = o.string("title") ?: return@flatMapIndexed emptyList()
            val snippet = clean(o.string("snippet").orEmpty())
            val names = listOf(title, o.string("redirecttitle")).filterNotNull().map { PlotIntelligenceRanker.wikiTitle(it) }.distinct()
            names.filter { it.isNotBlank() }.map { Hit(it, snippet, i + 1) }
        }
    }

    private fun exact(p: String, c: BookMatchRules.Candidate) =
        c.names.any { BookMatchRules.compact(it) == BookMatchRules.compact(p) }

    private fun card(c: BookMatchRules.Candidate) = MugiDiscovery.Card(
        section = MugiDiscovery.Section.DETECTIVE, aniListId = c.id, title = c.names.firstOrNull().orEmpty(),
        kind = kind(c), cover = c.cover, dateText = c.year?.toString(), reason = "Possible match",
        catalogRef = c.key,
    )

    suspend fun find(context: Context, input: MugiExpedition.Clues, title: String?, diagnostics: MutableMap<String, Int>? = null): List<MugiExpedition.Candidate2> =
        MugiPlotIndex.whileSearching { findNow(context, input, title, diagnostics) }

    private suspend fun findNow(context: Context, input: MugiExpedition.Clues, title: String?, diagnostics: MutableMap<String, Int>?): List<MugiExpedition.Candidate2> = withContext(Dispatchers.IO) {
        if (!allowed()) return@withContext emptyList()
        val profile = MugiProfileStore.activeId(context)
        val started = android.os.SystemClock.elapsedRealtime()
        fun budget(ms: Long) = android.os.SystemClock.elapsedRealtime() - started < ms
        fun stillAllowed() = allowed() && MugiProfileStore.activeId(context) == profile
        val d = input.description?.trim()?.take(400).orEmpty()
        // Keep partial verified results, rather than cancel the entire investigation at its ceiling.
        val plotDeadline = started + 24_000
        suspend fun <T> plotTime(maxMs: Long, block: suspend () -> T): T? {
            val left = minOf(maxMs, plotDeadline - android.os.SystemClock.elapsedRealtime())
            if (left <= 0 || !stillAllowed()) return null
            return withTimeoutOrNull(left) { block() }
        }
        val inferred = when (PlotIntelligenceRanker.leadingFormat(d)) {
            "Novel" -> MugiExpedition.Format.LIGHT_NOVEL
            "Manhua" -> MugiExpedition.Format.MANHUA
            "Manhwa" -> MugiExpedition.Format.MANHWA
            "Manga" -> MugiExpedition.Format.MANGA
            else -> null
        }
        val clues = if (input.format == null && inferred != null) input.copy(format = inferred) else input
        val t = title?.trim()?.take(200).orEmpty()
        val verified = LinkedHashMap<String, Verified>()
        val trackerLinks = MugiKnowledge.mangaByTracker(context)
        fun canonical(c: BookMatchRules.Candidate): BookMatchRules.Candidate {
            if (c.id > 0) return c
            val ids = listOfNotNull(c.ids["mu"]?.toLongOrNull()?.let { trackerLinks.second[it] },
                c.ids["mal"]?.toLongOrNull()?.let { trackerLinks.first[it] }).distinct()
            return if (ids.size == 1) c.copy(id = ids.single(), ids = c.ids + ("al" to ids.single().toString())) else c
        }
        fun add(raw: BookMatchRules.Candidate, text: String, rank: Int, titlePrior: Double = 0.0, fullSynopsis: Boolean = false) {
            val c = canonical(raw)
            if (c.conflict || c.kind == "DOUJINSHI" || c.names.isEmpty() || c.ids.isEmpty() || c.key.startsWith("n:")) return
            val wanted = requested(clues)
            val actual = kind(c).let { if (it == "Light novel") "Novel" else it }
            if (wanted.isNotEmpty() && actual != "Unknown" && actual != wanted) return
            val old = verified[c.key]
            val merged = if (old == null) c else c.copy(names = (old.candidate.names + c.names).distinct(), providers = (old.candidate.providers + c.providers).distinct(), ids = old.candidate.ids + c.ids, cover = c.cover ?: old.candidate.cover)
            verified[c.key] = Verified(merged, listOfNotNull(old?.text, text).distinct().joinToString(" ").take(4000), minOf(old?.rank ?: rank, rank), maxOf(old?.titlePrior ?: 0.0, titlePrior), old?.fullSynopsis == true || fullSynopsis)
        }
        suspend fun structuredPlot() {
            if (d.isBlank() || !stillAllowed()) return
            val concepts = PlotIntelligenceRanker.concepts(d)
            val normalized = " " + PlotIntelligenceRanker.normalize(d) + " "
            val specific = mapOf("esports" to "E-Sports", "serial killer" to "Crime", "world war" to "Military")
            val exactTags = concepts.mapNotNull { specific[it] }
            val themes = (clues.themes + if (exactTags.isNotEmpty()) exactTags else MugiExpedition.TAGS.filterKeys { phrase ->
                phrase in concepts || normalized.contains(" " + PlotIntelligenceRanker.normalize(phrase) + " ")
            }.values).distinct().take(3)
            if (themes.isNotEmpty()) {
                val root = plotTime(5_000) {
                    MugiDiscovery.post(
                        "query(\$tags:[String],\$format:[MediaFormat],\$country:CountryCode){Page(perPage:24){media(type:MANGA,isAdult:false,tag_in:\$tags,format_in:\$format,countryOfOrigin:\$country,sort:POPULARITY_DESC){id idMal format countryOfOrigin title{english romaji native} synonyms startDate{year} coverImage{medium} description(asHtml:false) tags{name isMediaSpoiler}}}}",
                        buildJsonObject {
                            putJsonArray("tags") { themes.forEach { add(it) } }
                            clues.format?.let { f ->
                                putJsonArray("format") { add(f.aniList) }
                                f.country?.let { put("country", it) }
                            }
                        },
                    )
                }
                val rows = root.obj("data").obj("Page").array("media")
                diagnostics?.put("structuredCandidates", rows.size)
                rows.forEach { e ->
                    val o = e as? JsonObject ?: return@forEach
                    val id = o.string("id")?.toIntOrNull()?.takeIf { it > 0 } ?: return@forEach
                    val names = listOfNotNull(o.obj("title").string("english"), o.obj("title").string("romaji"), o.obj("title").string("native")) +
                        o.array("synonyms").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    val c = BookMatchRules.Candidate(id = id, names = names, format = o.string("format"),
                        country = o.string("countryOfOrigin"), year = o.obj("startDate").string("year")?.toIntOrNull(),
                        cover = o.obj("coverImage").string("medium"), kind = if (o.string("format") == "NOVEL") "NOVEL" else BookMatchRules.kindOf(o.string("countryOfOrigin")),
                        ids = mapOf("al" to id.toString()), providers = listOf("AniList"))
                    val synopsis = clean(o.string("description").orEmpty())
                    val tags = o.array("tags").mapNotNull { e ->
                        val tag = e as? JsonObject ?: return@mapNotNull null
                        tag.string("name")?.takeIf { tag.string("isMediaSpoiler") == "false" }
                    }.take(12).joinToString(" ")
                    add(c, "$synopsis $tags".trim(), 9, fullSynopsis = synopsis.isNotBlank())
                }
            }
        }
        fun strongStructuredMatch(): Boolean {
            val docs = verified.values.filter { it.fullSynopsis }.map { v ->
                PlotIntelligenceRanker.Doc(v.candidate.key, v.candidate.names, v.text, "", v.candidate.year ?: 0, v.rank)
            }
            val ranked = PlotIntelligenceRanker.rank(d, "", 0, docs)
            val best = ranked.firstOrNull() ?: return false
            val second = ranked.getOrNull(1)?.score ?: 0.0
            return PlotIntelligenceRanker.decisive(best.score, second, best.matchedWords)
        }
        val novel = clues.format == MugiExpedition.Format.LIGHT_NOVEL
        val novelNames = LinkedHashMap<String, Hit>()
        // The plugin only receives a discovered/remembered TITLE, not the plot or private reading data.
        if (novel && t.isNotEmpty()) novelNames[t] = Hit(t, "", 1)
        // Exact-title branch also covers KB entries without AniList. No plot query is sent to title-only catalogs.
        if (t.isNotEmpty()) {
            MugiKnowledge.fuzzyTitles(context, t, 8).filter { it.second >= 0.65 }.forEach { (c, _) -> add(c, "", 1) }
            fun addTitleResults(hits: List<BookMatchRules.Candidate>, primaryCount: Int) {
                hits.take(8).forEachIndexed { i, c ->
                    val query = BookMatchRules.compact(t)
                    val primary = c.names.take(primaryCount).any { BookMatchRules.compact(it) == query }
                    add(c, "", i + 1, PlotIntelligenceRanker.titlePrior(i + 1, primary, exact(t, c)) +
                        (if (exact(t, c)) PlotIntelligenceRanker.popularityPrior(c.popularity ?: 0) else 0.0))
                }
            }
            if (stillAllowed()) addTitleResults(MugiCatalogs.mangaUpdates(t, novel).hits, 1)
            if (stillAllowed() && clues.format == null) addTitleResults(MugiCatalogs.mangaUpdates(t, true).hits, 1)
            if (stillAllowed()) addTitleResults(MugiCatalogs.anilist(t, novel = if (novel) true else null).hits, 3)
        }
        // Device-local synopsis cache of popular works (opt-in, public data only): no network, milliseconds.
        if (d.isNotEmpty() && stillAllowed()) {
            MugiPlotIndex.ensure(context)
            val local = MugiPlotIndex.search(context, d, requested(clues), 30)
            diagnostics?.put("localIndexDocs", MugiPlotIndex.size(context))
            diagnostics?.put("localIndexHits", local.size)
            diagnostics?.put("localIndexLoadMs", MugiPlotIndex.lastLoadMs.toInt())
            local.forEach { (c, text, rank) -> add(c, text, rank, fullSynopsis = text.isNotBlank()) }
        }
        // Start with public structured metadata: one request can yield both candidates and synopses.
        if (d.isNotEmpty() && stillAllowed()) structuredPlot()
        val decisive = d.isNotEmpty() && t.isEmpty() && strongStructuredMatch()
        diagnostics?.put("structuredDecisive", if (decisive) 1 else 0)
        if (d.isNotEmpty() && stillAllowed() && !decisive) {
            // Bounded alternate query for search recall, including the clue’s original script.
            val queries = PlotIntelligenceRanker.retrievalQueries(d, requested(clues))
            val lists = mutableListOf<List<Hit>>()
            for (query in queries) {
                if (!stillAllowed() || !budget(12_000)) break
                lists += plotTime(4_000) { wiki(query.text, query.language, diagnostics) }.orEmpty()
            }
            // Interleave providers/queries instead of letting the first search consume every slot.
            val hits = (0 until 12).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
                .distinctBy { BookMatchRules.compact(it.title) }.take(12)
            diagnostics?.put("wikiUniqueCandidates", hits.size)
            if (novel) hits.take(3).forEach { novelNames.putIfAbsent(it.title, it) }
            // Resolve every offline alias before spending the time budget on remote calls.
            // Otherwise a slow early hit can prevent a later, already-indexed correct work from being considered.
            val unresolved = mutableListOf<Hit>()
            for (h in hits) {
                if (!stillAllowed()) break
                val local = MugiKnowledge.titleCandidates(context, listOf(h.title)).filter { exact(h.title, it) }
                    .filter { c -> requested(clues).isEmpty() || kind(c) == "Unknown" ||
                        kind(c).let { if (it == "Light novel") "Novel" else it } == requested(clues) }
                if (local.isEmpty()) unresolved += h else local.forEach { add(it, h.text, h.rank) }
            }
            diagnostics?.put("wikiLocalVerified", verified.size)
            // A second catalog route can recover concepts absent from Wikipedia; only precise labels.
            if (verified.isEmpty() && stillAllowed() && budget(14_000)) {
                val precise = PlotIntelligenceRanker.concepts(d).filter { it in setOf(
                    "serial killer", "esports", "cultivation", "necromancer", "contract marriage",
                    "time loop", "alchemy", "monster taming", "insect control", "world war",
                ) }.sorted().take(2)
                if (precise.isNotEmpty()) {
                    val tagHits = plotTime(7_000) {
                        MugiCatalogs.mangaBakaPlotTags(precise.take(1), requested(clues))
                    }.orEmpty()
                    diagnostics?.put("mangaBakaTagHits", tagHits.size)
                    tagHits.forEachIndexed { index, (c, synopsis) ->
                        if (synopsis.isNotBlank()) add(c, clean(synopsis), index + 3, fullSynopsis = true)
                    }
                }
            }
            val deadline = minOf(android.os.SystemClock.elapsedRealtime() + 14_000, started + if (novel) 18_000 else 20_000)
            val snippets = unresolved.map { PlotIntelligenceRanker.Doc(it.title, listOf(it.title), it.text, "", 0, it.rank) }
            val scores = PlotIntelligenceRanker.rank(d, "", 0, snippets).associate { it.doc.key to it.score }
            val ordered = unresolved.sortedWith(compareByDescending<Hit> { scores[it.title] ?: 0.0 }.thenBy { it.rank })
            // Verify several independent candidate names before a single distant catalog can exhaust the budget.
            val batch = if (ordered.isNotEmpty() && stillAllowed()) plotTime(4_500) {
                MugiCatalogs.anilistPlotTitles(ordered.take(4).map { it.title }, if (novel) true else null)
            }.orEmpty() else emptyMap()
            val batchExact = mutableSetOf<String>()
            for (h in ordered.take(4)) {
                batch[h.title].orEmpty().filter { exact(h.title, it.first) }.forEach { (c, synopsis) ->
                    add(c, (clean(synopsis).take(2500) + " " + h.text).trim(), h.rank, fullSynopsis = synopsis.isNotBlank())
                    batchExact += h.title
                }
            }
            diagnostics?.put("batchExactTitles", batchExact.size)
            for (h in ordered.filterNot { it.title in batchExact }) {
                if (!stillAllowed() || android.os.SystemClock.elapsedRealtime() >= deadline) break
                val al = if (batch.containsKey(h.title)) emptyList() else plotTime(4_000) {
                    MugiCatalogs.anilistPlotTitle(h.title, if (novel) true else null)
                }.orEmpty().filter { exact(h.title, it.first) }
                al.forEach { (c, synopsis) -> add(c, (clean(synopsis).take(2500) + " " + h.text).trim(), h.rank, fullSynopsis = synopsis.isNotBlank()) }
                if (al.isEmpty() && stillAllowed()) {
                    val mu = plotTime(3_000) { MugiCatalogs.mangaUpdates(h.title, novel).hits }.orEmpty().filter { exact(h.title, it) }
                    mu.forEach { add(it, h.text, h.rank) }
                    if (mu.isEmpty() && clues.format == null && stillAllowed()) plotTime(3_000) { MugiCatalogs.mangaUpdates(h.title, true).hits }.orEmpty().filter { exact(h.title, it) }.forEach { add(it, h.text, h.rank) }
                    if (mu.isEmpty() && stillAllowed() && android.os.SystemClock.elapsedRealtime() < deadline) {
                        plotTime(3_000) { MugiCatalogs.mangaBaka(h.title, novel).hits }.orEmpty()
                            .filter { exact(h.title, it) }.forEach { add(it, h.text, h.rank) }
                    }
                    if (novel && stillAllowed() && android.os.SystemClock.elapsedRealtime() < deadline) {
                        plotTime(2_500) { MugiCatalogs.ranobeDb(h.title).hits }.orEmpty()
                            .filter { exact(h.title, it) }.forEach { add(it, h.text, h.rank) }
                    }
                }
            }
        }
        diagnostics?.put("verifiedAfterWiki", verified.size)
        // Prefer existing installed novel sources for titles missing from public catalogs.
        // At most two plugin searches total, no extension install, scraping or new persistence.
        if (!decisive && novel && stillAllowed() && budget(22_000) &&
            !eu.kanade.presentation.library.components.MugiSourceHealth.busy()
        ) {
            val unresolved = novelNames.values.filter { h -> verified.values.none { exact(h.title, it.candidate) } }
            val plugins = MugiCatalogs.NovelPlugin.entries.filter { MugiCatalogs.installedPlugin(it) != null }
            var attempts = 0
            for (h in unresolved.take(2)) {
                for (plugin in plugins) {
                    if (attempts >= 2 || !stillAllowed() || !budget(24_000) ||
                        eu.kanade.presentation.library.components.MugiSourceHealth.busy()) break
                    attempts++
                    val found = plotTime(3_500) { MugiCatalogs.novelPluginPlot(plugin, h.title) }.orEmpty()
                        .filter { exact(h.title, it.candidate) }
                    found.forEach { add(it.candidate, h.text + " " + clean(it.description), h.rank) }
                    if (found.isNotEmpty()) break
                }
            }
        }
        if (!stillAllowed()) return@withContext emptyList()
        // Batch synopsis retrieval rather than one request per work. Only live licensed metadata;
        // don't put catalog descriptions or Wikipedia excerpts into a redistributed KB.
        if (d.isNotEmpty() && !decisive) {
            val ids = verified.values.filterNot { it.fullSynopsis }.map { it.candidate.id }.filter { it > 0 }.distinct().take(20)
            if (ids.isNotEmpty() && stillAllowed() && budget(24_000)) {
                val root = plotTime(5_000) {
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
        if (d.isNotEmpty() && !decisive) {
            // Non-AniList works deserve synopsis evidence too. Reuse existing ID-based catalog cache.
            for (entry in verified.entries.filter { it.value.candidate.id <= 0 && !it.value.fullSynopsis }.take(3)) {
                if (!stillAllowed() || !budget(24_000)) break
                val v = entry.value
                val synopsis = plotTime(3_000) {
                    val mu = v.candidate.ids["mu"]
                    val mb = v.candidate.ids["mb"]?.toLongOrNull()
                    when {
                        mu != null -> MugiCatalogs.mangaUpdatesSeries(mu).string("description")
                        mb != null -> MugiCatalogs.mangaBakaWork(mb).string("description")
                        else -> null
                    }
                }
                if (!synopsis.isNullOrBlank()) entry.setValue(v.copy(text = (v.text + " " + clean(synopsis)).take(4000)))
            }
        }
        if (!stillAllowed()) return@withContext emptyList()
        diagnostics?.put("verifiedBeforeRank", verified.size)
        diagnostics?.let { MugiCatalogs.outcomes().forEach { (k, v) -> it[k] = v } }
        val docs = verified.values.map { v -> PlotIntelligenceRanker.Doc(v.candidate.key, v.candidate.names, v.text, if (kind(v.candidate) == "Light novel") "Novel" else kind(v.candidate), v.candidate.year ?: 0, v.rank) }
        val matches = PlotIntelligenceRanker.rank(d, requested(clues), clues.yearApprox ?: 0, docs).associateBy { it.doc.key }
        verified.values.mapNotNull { v ->
            val c = v.candidate
            val m = matches[c.key]
            val titleScore = if (t.isEmpty()) 0.0 else c.names.maxOf { BookMatchRules.similarity(it, t) }
            if (m == null && titleScore < 0.65 && (v.rank > 2 || v.text.isBlank())) return@mapNotNull null
            val desired = requested(clues)
            val actual = kind(c).let { if (it == "Light novel") "Novel" else it }
            if (desired.isNotEmpty() && actual != "Unknown" && actual != desired) return@mapNotNull null
            val evidence = buildList {
                add("Catalog identity: " + c.providers.joinToString())
                if (titleScore >= 0.65) add(if (exact(t, c)) "Exact title alias" else "Similar title")
                if (m == null && titleScore < 0.65) add("Retrieved catalog title; plot evidence is weak")
                if (m != null) {
                    add("Retrieved catalog description/tags: ${m.matchedWords} clue words overlap")
                    if (m.matchedLexicalFeatures > m.matchedWords) add("Related word forms or synonyms")
                    if (m.matchedConcepts.isNotEmpty()) add("Related concepts: " + m.matchedConcepts.sorted().joinToString())
                }
            }
            // Not calibrated probabilities. No plot-only hit is promoted to High.
            val conf = if (titleScore >= 0.9 || (m != null && m.matchedWords >= 4 && m.score >= 0.5)) MugiExpedition.Confidence.MEDIUM else MugiExpedition.Confidence.LOW
            MugiExpedition.Candidate2(card(c), evidence, conf, ((titleScore * 2 + (m?.score ?: 0.0) + v.titlePrior) * 100).toInt(), PlotIntelligenceRanker.concepts(v.text))
        }.sortedWith(compareByDescending<MugiExpedition.Candidate2> { it.points }.thenBy { it.card.ref }).take(15)
    }
}
