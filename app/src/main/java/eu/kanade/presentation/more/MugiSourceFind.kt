package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.presentation.library.components.MugiSourcePause
import eu.kanade.presentation.more.BookMatchRules.Candidate
import eu.kanade.presentation.more.BookMatchRules.Local
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.isNovelSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.security.MessageDigest
import mihon.domain.manga.model.toDomainManga

/**
 * Source-aware Find: can one of YOUR installed, working sources open this work? Searches the work's known titles
 * (English, original-language, romanized, translated, aliases) in a few suitable sources, and checks each result
 * against the work (same rules as book identification: title, version marks, author when the source gives one).
 *
 * - Never claims "Found" without a checked result; a title-only hit is "Possible match".
 * - A source that fails right now makes the answer "Temporarily unavailable", never "Not found".
 * - Background checks: at most [BACKGROUND_SOURCES] sources × 2 titles, one search at a time, stepping aside while
 *   you read or search; a tap on Find searches every suitable source ([check] with deep = true).
 * - Results are kept on the phone (files/mugi_find) and dropped when your sources, their versions, languages or
 *   enabled/disabled settings change. Only titles are sent, and only to your own sources.
 * - Never changes source health, automatic pausing or recovery (it only reads them).
 * - Incognito: no background checks (a tap still searches, like a normal search).
 */
object MugiSourceFind {

    enum class State(val label: String) {
        IN_LIBRARY("In your Library"),
        FOUND("Found in your sources"),
        POSSIBLE("Possible match"),
        NOT_CHECKED("Not checked"),
        NOT_FOUND("Not found after searching"),
        UNAVAILABLE("Sources temporarily unavailable"),
        COMING_SOON("Coming soon"),
    }

    /** The work to look for. [key] is its catalog identity ("al:1", "mal:2", "mu:…"); [names] every known title. */
    data class Work(
        val key: String,
        val title: String,
        val names: List<String> = emptyList(),
        val authors: List<String> = emptyList(),
        val ids: Map<String, String> = emptyMap(),
        val novel: Boolean = false,
        val kind: String? = null,
        val releaseStatus: String? = null,
    )

    @Serializable
    data class Hit(
        val sourceId: Long, val sourceName: String, val url: String, val title: String,
        val author: String? = null, val score: Double = 0.0, val verified: Boolean = false, val query: String = "",
        /** verified by a matching author (not by the title alone) */
        val byAuthor: Boolean = false,
    )

    @Serializable
    data class Result(
        val state: State,
        val hits: List<Hit> = emptyList(),
        /** sources that answered / that failed temporarily / were skipped as unavailable */
        val searched: Int = 0,
        val failed: Int = 0,
        val skipped: Int = 0,
        val deep: Boolean = false,
        val at: Long = 0,
        val fingerprint: String = "",
        /** the title that found it (the best query for a manual search) */
        val bestQuery: String? = null,
        val libraryMangaId: Long? = null,
    ) {
        val best: Hit? get() = hits.firstOrNull()
    }

    const val BACKGROUND_SOURCES = 3
    private const val SEARCH_TIMEOUT = 15_000L
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    // ------------------------------------------------------------------ pure rules (tested)

    /** The titles to search, most useful first, without near-duplicates; at most [max]. */
    fun variants(work: Work, max: Int = 6): List<String> {
        val all = (listOf(work.title) + work.names).map { it.trim() }.filter { it.length >= 2 }
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        for (t in all) {
            val c = BookMatchRules.compact(t)
            if (c.length < 2 || !seen.add(c)) continue
            // a short generic title ("Berserk" is fine, "One" isn't) is only searched when it's the only one
            out += t
            if (out.size >= max) break
        }
        return out
    }

    /**
     * Checks one search result against the work. null = not this work; otherwise the hit, [Hit.verified] when it's
     * reliable enough to say "Found".
     */
    fun judge(work: Work, sourceId: Long, sourceName: String, url: String, title: String, author: String?, query: String): Hit? {
        val local = Local(title = title, authors = listOfNotNull(author), isNovel = work.novel)
        val cand = Candidate(id = 0, names = (listOf(work.title) + work.names).distinct(), format = null, staff = work.authors, kind = work.kind)
        val score = cand.names.maxOfOrNull { BookMatchRules.similarity(title, it) } ?: 0.0
        if (score < 0.9) return null // "Title: Something" containing the title is usually a sequel or spin-off
        if (BookMatchRules.versionDiffers(local, cand)) return null // a sequel, remake or side story isn't the work
        val authors = BookMatchRules.authorsAgree(local, cand)
        if (authors == false) return null // a different author: a different work with the same name
        val exact = cand.names.any { BookMatchRules.compact(it) == BookMatchRules.compact(title) }
        val distinctive = cand.names.any { BookMatchRules.compact(it) == BookMatchRules.compact(title) && BookMatchRules.distinctive(it) }
        val verified = (authors == true && score >= 0.9) || (exact && distinctive)
        return Hit(sourceId, sourceName, url, title, author, score, verified, query, byAuthor = authors == true)
    }

    /**
     * A title-only match is not accepted when competing entries exist: another close result with a different title,
     * or the same title by a different author. Author-checked hits stay verified.
     */
    fun resolveCompetition(hits: List<Hit>): List<Hit> {
        val titleOnly = hits.filter { it.verified && !it.byAuthor }
        if (titleOnly.isEmpty()) return hits
        fun competes(a: Hit, b: Hit): Boolean {
            if (a.sourceId == b.sourceId && a.url == b.url) return false
            val sameTitle = BookMatchRules.compact(a.title) == BookMatchRules.compact(b.title)
            val authorsDiffer = a.author != null && b.author != null &&
                BookMatchRules.compact(a.author) != BookMatchRules.compact(b.author)
            return (!sameTitle && b.score >= 0.9) || (sameTitle && authorsDiffer)
        }
        return hits.map { h -> if (h.verified && !h.byAuthor && hits.any { competes(h, it) }) h.copy(verified = false) else h }
    }

    /** The overall answer from what each source did. */
    fun stateOf(hits: List<Hit>, searched: Int, failed: Int, releaseStatus: String?): State = when {
        hits.any { it.verified } -> State.FOUND
        hits.isNotEmpty() -> State.POSSIBLE
        releaseStatus == "NOT_YET_RELEASED" -> State.COMING_SOON
        failed > 0 -> State.UNAVAILABLE // a temporary failure never becomes "not found"
        searched > 0 -> State.NOT_FOUND
        else -> State.NOT_CHECKED
    }

    /** How long an answer stays: found 7 days, not found 3 days, unavailable 2 hours. */
    fun maxAge(state: State): Long = when (state) {
        State.FOUND, State.POSSIBLE -> 7 * DAY
        State.NOT_FOUND, State.COMING_SOON -> 3 * DAY
        State.UNAVAILABLE -> 2 * HOUR
        else -> 0
    }

    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR

    // ------------------------------------------------------------------ sources

    /** Your installed sources that suit the work, in your order; and those skipped right now (paused / failing). */
    fun suitableSources(novel: Boolean): Pair<List<CatalogueSource>, Int> {
        val prefs = Injekt.get<SourcePreferences>()
        val langs = prefs.enabledLanguages.get()
        val disabled = prefs.disabledSources.get()
        val pinned = prefs.pinnedSources.get()
        val order = runCatching { eu.kanade.presentation.browse.FenrirPinPrefs.orderFlow().value.withIndex().associate { it.value to it.index } }.getOrDefault(emptyMap())
        val all = Injekt.get<SourceManager>().getAll().filterIsInstance<CatalogueSource>()
            .filter { it.lang in langs && "${it.id}" !in disabled && it.isNovelSource() == novel }
        val skip = MugiSourcePause.skippedIds()
        val (ok, out) = all.partition { s ->
            s.id !in skip && MugiSourceHealth.latest(s.id)?.status?.let { h ->
                h != MugiSourceHealth.Health.UNAVAILABLE && h != MugiSourceHealth.Health.ACCESS_BLOCKED &&
                    h != MugiSourceHealth.Health.AUTH_REQUIRED && h != MugiSourceHealth.Health.VERIFICATION_REQUIRED &&
                    h != MugiSourceHealth.Health.MANUALLY_DISABLED
            } ?: true
        }
        val sorted = ok.sortedWith(
            compareBy<CatalogueSource>(
                { order[it.id] ?: if ("${it.id}" in pinned) 50_000 else 100_000 - eu.kanade.presentation.browse.FenrirPinPrefs.usesOf(it.id).coerceAtMost(49_999) },
                { it.name.lowercase() },
            ),
        )
        return sorted to out.size
    }

    /** Changes when your sources, their versions, languages or enabled/disabled settings change. */
    fun fingerprint(): String = runCatching {
        val prefs = Injekt.get<SourcePreferences>()
        val ext = Injekt.get<ExtensionManager>().installedExtensionsFlow.value
            .joinToString("|") { "${it.pkgName}:${it.versionCode}" }
        val src = Injekt.get<SourceManager>().getAll().filterIsInstance<CatalogueSource>().map { it.id }.sorted().joinToString(",")
        val s = "$ext#$src#${prefs.enabledLanguages.get().sorted()}#${prefs.disabledSources.get().sorted()}"
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
    }.getOrDefault("")

    // ------------------------------------------------------------------ cache

    /** Per profile (an answer can name a book in your Library); the owner keeps the original folder. */
    private fun dir(context: Context): File {
        val p = runCatching { eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) }.getOrDefault(eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID)
        return File(context.filesDir, if (p == eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID) "mugi_find" else "mugi_find_p_$p").apply { mkdirs() }
    }
    private fun file(context: Context, key: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)
        return File(dir(context), "$h.json")
    }

    /** The saved answer, if it's still valid for your current sources (else null = not checked). */
    fun cached(context: Context, work: Work, fp: String = fingerprint()): Result? = runCatching {
        val r = json.decodeFromString(Result.serializer(), file(context, work.key).readText())
        r.takeIf { it.fingerprint == fp && System.currentTimeMillis() - it.at < maxAge(it.state) }
    }.getOrNull()

    private fun save(context: Context, work: Work, r: Result) {
        runCatching { file(context, work.key).writeText(json.encodeToString(Result.serializer(), r)) }
    }

    /**
     * Opens what Find found: your Library copy, the one checked source result (added to the app's database the same
     * way a normal search result is, not to your Library), or null when there's nothing reliable to open — then the
     * caller opens a normal search with [Result.bestQuery].
     */
    suspend fun openableMangaId(r: Result): Long? {
        r.libraryMangaId?.let { return it }
        if (r.state != State.FOUND) return null
        val hit = r.hits.firstOrNull { it.verified } ?: return null
        val source = Injekt.get<SourceManager>().get(hit.sourceId) as? CatalogueSource ?: return null
        val sm = eu.kanade.tachiyomi.source.model.SManga.create().apply { url = hit.url; title = hit.title }
        return runCatching {
            Injekt.get<tachiyomi.domain.manga.interactor.NetworkToLocalManga>()(
                sm.toDomainManga(source.id, source.isNovelSource()),
            ).id
        }.getOrNull()
    }

    /** Forgets every saved answer (e.g. from settings). */
    fun clear(context: Context) { dir(context).deleteRecursively() }

    // ------------------------------------------------------------------ the check

    private val background = Semaphore(1)

    /**
     * Looks for the work. deep = false: the background check (cached answer if valid; else up to
     * [BACKGROUND_SOURCES] sources × 2 titles; skipped in incognito and while you read or search).
     * deep = true: every suitable source, every title (your tap on Find).
     */
    suspend fun check(context: Context, work: Work, deep: Boolean, onProgress: ((Result) -> Unit)? = null): Result = withContext(Dispatchers.IO) {
        val fp = fingerprint()
        // already in your regular Library (exact catalog ids; Secret Library is never searched)
        runCatching { if (work.ids.isNotEmpty()) MugiBookIdentity.bookForIds(context, work.ids) else null }.getOrNull()?.let {
            return@withContext Result(State.IN_LIBRARY, at = System.currentTimeMillis(), fingerprint = fp, libraryMangaId = it)
        }
        val saved = cached(context, work, fp)
        if (saved != null && (!deep || saved.deep || saved.state == State.FOUND)) return@withContext saved
        if (!deep) {
            if (incognito() || MugiSourceHealth.busy()) return@withContext saved ?: Result(State.NOT_CHECKED, fingerprint = fp)
            return@withContext background.withPermit { run(context, work, deep = false, fp = fp) }
        }
        run(context, work, deep = true, fp = fp, onProgress = onProgress)
    }

    /**
     * Your tap on Find, progressively: emits the answer so far after each source (results appear as sources answer,
     * best first), then the final answer.
     */
    fun checkFlow(context: Context, work: Work): kotlinx.coroutines.flow.Flow<Result> = kotlinx.coroutines.flow.channelFlow {
        val final = check(context, work, deep = true) { trySend(it) }
        send(final)
    }

    private fun incognito() = runCatching { Injekt.get<BasePreferences>().incognitoMode.get() }.getOrDefault(false)

    private suspend fun run(context: Context, work: Work, deep: Boolean, fp: String, onProgress: ((Result) -> Unit)? = null): Result {
        val (all, skipped) = suitableSources(work.novel)
        val sources = if (deep) all else all.take(BACKGROUND_SOURCES)
        // your tap tries more of the work's titles (original-language, romanized, translated, aliases)
        val queries = if (deep) variants(work, max = 10) else variants(work).take(2)
        if (sources.isEmpty() || queries.isEmpty()) {
            val r = Result(stateOf(emptyList(), 0, if (skipped > 0) 1 else 0, work.releaseStatus), skipped = skipped, deep = deep, at = System.currentTimeMillis(), fingerprint = fp)
            return r.also { save(context, work, it) }
        }
        val hits = java.util.concurrent.ConcurrentLinkedQueue<Hit>()
        var searched = 0
        var failed = 0
        val gate = Semaphore(if (deep) 3 else 1)
        coroutineScope {
            sources.map { source ->
                async {
                    gate.withPermit {
                        if (!deep && MugiSourceHealth.busy()) return@withPermit null
                        var answered = false
                        var problem = false
                        for (q in queries) {
                            try {
                                // you're looking at the answer: not behind the pace meant for updates and downloads
                                val host = if (deep) tachiyomi.data.source.FirstPages.hostOf(source) else null
                                val page = withTimeout(SEARCH_TIMEOUT) {
                                    eu.kanade.tachiyomi.network.interceptor.InteractiveRateLimitBypass.bypassing(host) { source.getSearchManga(1, q, source.getFilterList()) }
                                }
                                answered = true
                                val found = page.mangas.take(20).mapNotNull { m ->
                                    judge(work, source.id, source.name, m.url, m.title, m.author, q)
                                }
                                hits += found
                                if (found.any { it.verified }) break
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                problem = true // temporary or not, this check doesn't decide; source health does
                                break
                            }
                            if (!deep) kotlinx.coroutines.delay(1_500)
                        }
                        answered to problem
                    }
                }
            }.also { jobs ->
                if (onProgress != null) launch {
                    // progressive answers while sources reply
                    while (jobs.any { it.isActive }) {
                        kotlinx.coroutines.delay(700)
                        val sofar = resolveCompetition(hits.distinctBy { it.sourceId to it.url })
                            .sortedWith(compareByDescending<Hit> { it.verified }.thenByDescending { it.score })
                        val st = if (sofar.isEmpty()) State.NOT_CHECKED else stateOf(sofar, 1, 0, work.releaseStatus)
                        onProgress(Result(st, sofar.take(10), deep = true, at = System.currentTimeMillis(), fingerprint = fp, bestQuery = sofar.firstOrNull()?.query))
                    }
                }
            }.awaitAll().forEach { r ->
                if (r == null) return@forEach
                if (r.first) searched++
                if (r.second && !r.first) failed++
            }
        }
        // the closest results first; one per source and url
        val list = resolveCompetition(hits.distinctBy { it.sourceId to it.url })
            .sortedWith(compareByDescending<Hit> { it.verified }.thenByDescending { it.score })
        val state = stateOf(list, searched, failed, work.releaseStatus)
        val result = Result(
            state, list.take(10), searched, failed, skipped, deep, System.currentTimeMillis(), fp,
            bestQuery = list.firstOrNull()?.query ?: queries.first(),
        )
        save(context, work, result)
        return result
    }
}
