package eu.kanade.presentation.library.components

import androidx.compose.runtime.mutableStateOf
import eu.kanade.tachiyomi.source.CatalogueSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Source Health — ONE store for the whole Library side: the Library's Sources popup, Browse → Discover,
 * Browse → Sources, extension management and the book page all read [info] (or the flows below).
 *
 * A check asks a source for the first page of its normal Popular list, with the usual timeout. Kept per source (on
 * this phone): the most recent check ATTEMPT (status, time, how long, a short error type) and, separately, the last
 * SUCCESSFUL check; real failures in a row and temporary problems in a row. No titles, links or account details.
 *
 * - Statuses ([Health]): Online · Slow · Checking · Timed out · No connection · Rate limited · Authentication required
 *   · Unavailable · Manually disabled · Never checked. Old results are never hidden: they keep their status, with
 *   [Info.stale] and their real time.
 * - Timeouts, no connection and rate limits are temporary: they never count as failures and never pause a source.
 *   A run where most sources can't be reached is treated as an internet outage and thrown away (last results stay).
 * - Automatic pausing of genuinely broken sources (and resuming when they work) stays in [MugiSourcePause]. It never
 *   touches sources you turned off yourself ([Health.MANUALLY_DISABLED] is read from your settings, never changed),
 *   your pins or your order.
 * - Background: [refreshStaleIfDue] (old results, when a sources screen opens) and [recoverPausedIfDue] (paused
 *   sources, when the Library opens — no need to open Sources). Both wait until nothing is being read or searched,
 *   use a validated connection only, one or two at a time, and stop as soon as you start reading or searching.
 */
object MugiSourceHealth {
    /** Colour for a status (shared so every screen agrees). */
    fun color(h: Health): Long = when (h) {
        Health.ONLINE -> 0xFF4CC27A
        Health.SLOW -> 0xFFFFBE32
        Health.CHECKING -> 0xFFFF5C63
        Health.TIMED_OUT, Health.NO_CONNECTION, Health.RATE_LIMITED -> 0xFFB39DDB
        Health.AUTH_REQUIRED, Health.VERIFICATION_REQUIRED, Health.ACCESS_BLOCKED -> 0xFFFF9F43
        Health.UNAVAILABLE -> 0xFFE5484D
        Health.MANUALLY_DISABLED, Health.NEVER_CHECKED -> 0xFF8A8F99
    }

    /** The most telling status among several sources (an extension with many languages): real problems first. */
    fun combined(ids: List<Long>): Health? {
        val hs = ids.map { info(it).health }.filter { it != Health.NEVER_CHECKED }
        if (hs.isEmpty()) return null
        val order = listOf(Health.CHECKING, Health.UNAVAILABLE, Health.AUTH_REQUIRED, Health.VERIFICATION_REQUIRED, Health.ACCESS_BLOCKED, Health.SLOW, Health.ONLINE,
            Health.RATE_LIMITED, Health.TIMED_OUT, Health.NO_CONNECTION, Health.MANUALLY_DISABLED)
        return order.firstOrNull { it in hs }
    }

    /** "Online · checked 3 h ago", "Timed out · stale · checked 2 d ago", … */
    fun describe(i: Info, now: Long = System.currentTimeMillis()): String = buildString {
        append(i.health.label)
        if (i.autoPaused && i.health != Health.MANUALLY_DISABLED) append(" · paused")
        if (i.needsLogin && !i.autoPaused && i.health != Health.MANUALLY_DISABLED) append(" · skipped in searches for now")
        if (i.stale && i.health != Health.CHECKING) append(" · stale")
        i.lastAttemptAt?.let { append(" · checked ").append(ago(now, it)) }
        if (i.lastSuccessAt != null && i.lastSuccessAt != i.lastAttemptAt) append(" · last worked ").append(ago(now, i.lastSuccessAt))
    }

    /** What you can do about it, in plain words (same wording as Cinema's FenrirSourceHealth.advice). Null = nothing to do. */
    fun advice(i: Info): String? = when {
        i.health == Health.MANUALLY_DISABLED -> null
        i.health == Health.VERIFICATION_REQUIRED ->
            "The site wants a quick check that you're human (Cloudflare or a captcha). Open it in WebView and complete " +
                "the check, then search again. It isn't broken: it's only skipped in searches for a few hours and " +
                "comes back on its own as soon as it answers."
        i.health == Health.ACCESS_BLOCKED ->
            "The site refused access (HTTP 403). It may want you to sign in or pass a check: try opening it in WebView. " +
                "If that doesn't help, the site may be blocking the app or your region. It isn't counted as broken: " +
                "it's only skipped in searches for a few hours and comes back on its own as soon as it answers."
        i.health == Health.AUTH_REQUIRED || i.needsLogin ->
            "This source needs you to sign in. Open it and use WebView to log in to the site, " +
                "then search again. It isn't broken: it's only skipped in searches for a few hours and comes " +
                "back on its own as soon as it answers."
        i.autoPaused ->
            "Skipped in searches after repeated errors. It's retried automatically and comes back as soon as it works; " +
                "updating the extension often fixes it."
        i.health == Health.RATE_LIMITED -> "The site asked to slow down. Nothing to do: it's tried again later."
        i.health == Health.TIMED_OUT || i.health == Health.NO_CONNECTION ->
            "The site didn't answer. It waits at the end of your tabs and goes back to its place as soon as it works; it's tried again by itself."
        else -> null
    }

    private fun ago(now: Long, at: Long): String {
        val m = ((now - at) / 60_000).coerceAtLeast(0)
        return when {
            m < 1 -> "just now"
            m < 60 -> "${m} min ago"
            m < 48 * 60 -> "${m / 60} h ago"
            else -> "${m / (24 * 60)} d ago"
        }
    }

    enum class Health(val label: String, val temporary: Boolean = false) {
        ONLINE("Online"), SLOW("Slow"), CHECKING("Checking"),
        TIMED_OUT("Timed out", true), NO_CONNECTION("No connection", true), RATE_LIMITED("Rate limited", true),
        AUTH_REQUIRED("Authentication required"), VERIFICATION_REQUIRED("Verification required"), ACCESS_BLOCKED("Access blocked"), UNAVAILABLE("Unavailable"),
        MANUALLY_DISABLED("Manually disabled"), NEVER_CHECKED("Never checked"),
    }

    /**
     * One source's saved results. [status]/[at]/[ms]/[error] = the most recent attempt; [lastOk]/[lastOkMs] = the last
     * successful check (0 = never); [fails] = real failures in a row; [temp] = temporary problems in a row.
     */
    data class Result(
        val status: Health, val ms: Long, val at: Long, val error: String? = null,
        val fails: Int = 0, val lastOk: Long = 0, val lastOkMs: Long = 0, val temp: Int = 0,
    ) {
        fun isStale(now: Long = System.currentTimeMillis()) = now - at >= STALE_MS
    }

    /** What every screen shows for a source. */
    data class Info(
        val id: Long,
        val health: Health,
        /** the result is older than a day (still shown, with its real time) */
        val stale: Boolean,
        val lastAttemptAt: Long?,
        val lastSuccessAt: Long?,
        val ms: Long?,
        val error: String?,
        val failuresInARow: Int,
        val temporaryInARow: Int,
        /** paused automatically after real failures (skipped in searches until it works again) */
        val autoPaused: Boolean,
        /** the status the last attempt found, even when the source is now Checking or manually disabled */
        val lastStatus: Health?,
        /** held back from searches because it needs a login / verification (not broken, not turned off) */
        val needsLogin: Boolean = false,
    )

    data class Progress(val running: Boolean, val done: Int, val total: Int, val background: Boolean)

    private const val PREFS = "mugi_source_health"
    private const val SLOW_MS = 3_000L
    const val STALE_MS = 24 * 60 * 60 * 1000L
    private const val BACKGROUND_EVERY_MS = 6 * 60 * 60 * 1000L
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val results = mutableStateOf(load())
    val checking = mutableStateOf(false)
    val progress = mutableStateOf(Progress(false, 0, 0, false))

    /** When the last complete manual check finished, or null. */
    val lastFullCheck = mutableStateOf(prefs()?.getLong("_last", 0L)?.takeIf { it > 0 })

    /** The last run was thrown away because the internet seemed to be down (kept across restarts). */
    val lastRunWasOutage = mutableStateOf(prefs()?.getBoolean("_outage", false) == true)

    /** Sources being checked right now. */
    val inFlight = mutableStateOf<Set<Long>>(emptySet())

    /** The same data as flows, for code that collects instead of reading Compose state. */
    val resultsFlow = kotlinx.coroutines.flow.MutableStateFlow(results.value)
    val progressFlow = kotlinx.coroutines.flow.MutableStateFlow(progress.value)
    val inFlightFlow = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private var job: kotlinx.coroutines.Job? = null

    // ---------------------------------------------------------------- "busy": reading and searching come first

    private val readers = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var lastSearchAt = 0L

    /** The reader calls these (open / close). */
    fun readerOpened() { readers.incrementAndGet() }
    fun readerClosed() { readers.updateAndGet { maxOf(0, it - 1) } }

    /** A search calls this when it starts. */
    fun searchStarted() { lastSearchAt = System.currentTimeMillis() }

    /**
     * The reader on screen (resumed). The open/close counter above follows the reader's view model, which outlives
     * the screen when the reader is left in the background; counting that made background work wait forever.
     */
    @Volatile private var readerInFront = false
    fun readerInFront(front: Boolean) { readerInFront = front }

    /** Reading (a reader on screen) or a search in the last minute: background work (source checks, book identification) waits. */
    /** Set by the host app: true while its video player is open (background work waits during playback). */
    @Volatile var playbackOpen: () -> Boolean = { false }

    private fun playing(): Boolean = runCatching { playbackOpen() }.getOrDefault(false)

    fun busy(): Boolean = readerInFront || playing() || System.currentTimeMillis() - lastSearchAt < 60_000L

    /** Why [busy] is true, for progress lines ("Waiting while you read…"). */
    fun busyReason(): String? = when {
        readerInFront -> "Waiting while you read"
        playing() -> "Waiting while a video plays"
        System.currentTimeMillis() - lastSearchAt < 60_000L -> "Waiting while a source search runs"
        else -> null
    }

    // ---------------------------------------------------------------- storage

    private fun load(): Map<Long, Result> = prefs()?.all.orEmpty().mapNotNull { (k, v) ->
        val id = k.toLongOrNull() ?: return@mapNotNull null
        val p = (v as? String)?.split('|') ?: return@mapNotNull null
        val error = p.getOrNull(3)?.ifBlank { null }
        // older saves used WORKING / OFFLINE / NOT_CHECKED
        val st = when (p[0]) {
            "WORKING" -> Health.ONLINE
            "OFFLINE" -> if (error == "Timed out") Health.TIMED_OUT else Health.NO_CONNECTION
            "NOT_CHECKED" -> return@mapNotNull null
            else -> runCatching { Health.valueOf(p[0]) }.getOrNull() ?: return@mapNotNull null
        }
        id to Result(
            st, p.getOrNull(1)?.toLongOrNull() ?: 0, p.getOrNull(2)?.toLongOrNull() ?: 0, error,
            p.getOrNull(4)?.toIntOrNull() ?: 0, p.getOrNull(5)?.toLongOrNull() ?: 0,
            p.getOrNull(6)?.toLongOrNull() ?: 0, p.getOrNull(7)?.toIntOrNull() ?: 0,
        )
    }.toMap()

    private fun persist(changed: Map<Long, Result>) {
        prefs()?.edit()?.apply {
            changed.forEach { (id, r) ->
                putString(id.toString(), "${r.status.name}|${r.ms}|${r.at}|${r.error.orEmpty()}|${r.fails}|${r.lastOk}|${r.lastOkMs}|${r.temp}")
            }
        }?.apply()
    }

    private fun publish(map: Map<Long, Result>) { results.value = map; resultsFlow.value = map }
    private fun setInFlight(ids: Set<Long>) { inFlight.value = ids; inFlightFlow.value = ids }
    private fun setProgress(p: Progress) { progress.value = p; progressFlow.value = p; checking.value = p.running }
    private fun setOutage(on: Boolean) { lastRunWasOutage.value = on; prefs()?.edit()?.putBoolean("_outage", on)?.apply() }

    // ---------------------------------------------------------------- reading

    /** The last result, old or not (never hidden). */
    fun of(id: Long): Result? = results.value[id]
    fun latest(id: Long): Result? = results.value[id]

    private fun manuallyDisabled(id: Long): Boolean = runCatching {
        id.toString() in Injekt.get<eu.kanade.domain.source.service.SourcePreferences>().disabledSources.get()
    }.getOrDefault(false)

    /** Everything a screen needs for one source, consistent everywhere. */
    fun info(id: Long, now: Long = System.currentTimeMillis()): Info {
        val r = results.value[id]
        return infoFrom(id, r, manuallyDisabled(id), id in inFlight.value, MugiSourcePause.isPaused(id, now), now, MugiSourcePause.needsLogin(id, now))
    }

    /** Pure (tested): which status a screen shows. Manual off wins, then Checking, then the last attempt. */
    internal fun infoFrom(id: Long, r: Result?, manual: Boolean, checkingNow: Boolean, paused: Boolean, now: Long, needsLogin: Boolean = false): Info {
        val shown = when {
            manual -> Health.MANUALLY_DISABLED
            checkingNow -> Health.CHECKING
            r == null -> Health.NEVER_CHECKED
            else -> r.status
        }
        return Info(
            id, shown, stale = r?.isStale(now) == true, lastAttemptAt = r?.at, lastSuccessAt = r?.lastOk?.takeIf { it > 0 },
            ms = r?.ms, error = r?.error, failuresInARow = r?.fails ?: 0, temporaryInARow = r?.temp ?: 0,
            autoPaused = paused, lastStatus = r?.status, needsLogin = needsLogin,
        )
    }

    // ---------------------------------------------------------------- rules (pure, unit-tested)

    /** One source's outcome. [error] null and not [timedOut] = it answered. */
    internal fun classify(ms: Long, error: Throwable?, timedOut: Boolean): Pair<Health, String?> {
        if (timedOut) return Health.TIMED_OUT to "Timed out"
        if (error == null) return (if (ms > SLOW_MS) Health.SLOW else Health.ONLINE) to null
        val msg = (error.message ?: "").lowercase()
        val code = (error as? eu.kanade.tachiyomi.network.HttpException)?.code
            ?: Regex("""http error (\d{3})""").find(msg)?.groupValues?.get(1)?.toIntOrNull()
        return when {
            error is java.net.SocketTimeoutException || error is java.io.InterruptedIOException -> Health.TIMED_OUT to "Timed out"
            error is java.net.UnknownHostException || error is java.net.ConnectException || error is java.net.NoRouteToHostException ->
                Health.NO_CONNECTION to "No connection or site not found"
            code == 429 || "too many requests" in msg -> Health.RATE_LIMITED to "Too many requests"
            // a bare 403 only says "refused": shown as Access blocked, not as a login we can't confirm
            (code == 403 || "forbidden" in msg) && !MugiSourcePause.loginWords(msg) -> Health.ACCESS_BLOCKED to "HTTP 403"
            MugiSourcePause.verificationWords(msg) -> Health.VERIFICATION_REQUIRED to "Needs verification in WebView"
            code == 401 || code == 403 || code == 407 || MugiSourcePause.authRule(msg) -> Health.AUTH_REQUIRED to "Needs login"
            // a short, safe type only (never the message, which can hold links or names)
            else -> Health.UNAVAILABLE to (code?.let { "HTTP $it" } ?: error::class.simpleName ?: "Error")
        }
    }

    /** A run where most sources couldn't be reached looks like your internet: 3+ sources, 80 %+ temporary. */
    internal fun looksLikeOutage(statuses: List<Health>): Boolean =
        statuses.size >= 3 && statuses.count { it.temporary } * 10 >= statuses.size * 8

    /** Merges a new attempt into the saved result: the last success is kept separately, temporary never counts. */
    internal fun merge(prev: Result?, status: Health, ms: Long, at: Long, error: String?, tries: Int = 1): Result = when {
        status == Health.ONLINE || status == Health.SLOW -> Result(status, ms, at, null, 0, at, ms, 0)
        status.temporary -> Result(status, ms, at, error, prev?.fails ?: 0, prev?.lastOk ?: 0, prev?.lastOkMs ?: 0, (prev?.temp ?: 0) + tries)
        // needs a login: not a genuine failure, so the failure count is left as it was
        status == Health.AUTH_REQUIRED || status == Health.VERIFICATION_REQUIRED || status == Health.ACCESS_BLOCKED -> Result(status, ms, at, error, prev?.fails ?: 0, prev?.lastOk ?: 0, prev?.lastOkMs ?: 0, prev?.temp ?: 0)
        else -> Result(status, ms, at, error, (prev?.fails ?: 0) + tries, prev?.lastOk ?: 0, prev?.lastOkMs ?: 0, 0)
    }

    private fun online(): Boolean = runCatching {
        val cm = Injekt.get<android.app.Application>().getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(true)

    // ---------------------------------------------------------------- checks

    /** Manual "Check sources". Leaving the screen doesn't stop it. */
    fun checkAll(ids: List<Long>) {
        // what you ask for goes before a quiet check
        val quiet = job?.takeIf { it.isActive && progress.value.background }
        if ((checking.value && quiet == null) || ids.isEmpty()) return
        job = scope.launch {
            quiet?.let { it.cancel(); it.join() }
            run(ids.distinct(), background = false)
        }
    }

    /** Kept for existing callers: starts the check and waits for it. */
    suspend fun check(ids: List<Long>) {
        checkAll(ids)
        job?.join()
    }

    fun cancel() { job?.cancel() }

    /** Old results (> 1 day) of these sources, in the background. Call when a sources screen opens. At most every 6 h. */
    fun refreshStaleIfDue(ids: List<Long>) {
        if (checking.value) return
        val p = prefs() ?: return
        val now = System.currentTimeMillis()
        if (now - p.getLong("_bg", 0L) < BACKGROUND_EVERY_MS) return
        val stale = ids.distinct().filter { !manuallyDisabled(it) && results.value[it]?.isStale(now) != false }
        if (stale.isEmpty()) return
        p.edit().putLong("_bg", now).apply()
        job = scope.launch { quietStart(); run(stale, background = true) }
    }

    /**
     * Automatically paused sources get a recovery check without you opening Sources (call when the Library opens; at
     * most every 6 h). A source that works is resumed by [MugiSourcePause]. Sources you turned off are never touched.
     */
    fun recoverPausedIfDue() {
        if (checking.value) return
        val p = prefs() ?: return
        val now = System.currentTimeMillis()
        if (now - p.getLong("_recover", 0L) < BACKGROUND_EVERY_MS) return
        val paused = MugiSourcePause.skippedIds(now).filter { !manuallyDisabled(it) }
        if (paused.isEmpty()) return
        p.edit().putLong("_recover", now).apply()
        job = scope.launch { quietStart(); run(paused, background = true) }
    }

    /** Background work waits for a quiet moment: nothing being read or searched, and a working connection. */
    private suspend fun quietStart() {
        kotlinx.coroutines.delay(30_000)
        var waited = 0
        while ((busy() || !online()) && waited < 20) { kotlinx.coroutines.delay(60_000); waited++ }
        if (busy() || !online()) throw kotlinx.coroutines.CancellationException("not a quiet moment")
    }

    /**
     * Asks [ids], the ones you use first: the open source, your pinned ones, then your own order; the ones that already
     * didn't work come last (owner, Dec 29). Every answer shows the moment it's in. A bad answer waits until another
     * source answered, so an internet outage never marks them all.
     */
    private suspend fun run(ids: List<Long>, background: Boolean) {
        if (checking.value) return
        if (!online()) {
            setOutage(true)
            return
        }
        setProgress(Progress(true, 0, ids.size, background))
        setInFlight(ids.toSet())
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val statuses = java.util.concurrent.ConcurrentLinkedQueue<Health>()
        val held = java.util.concurrent.ConcurrentHashMap<Long, Answer>()
        val works = java.util.concurrent.atomic.AtomicBoolean(false)
        try {
            val manager = Injekt.get<SourceManager>()
            val line = java.util.concurrent.ConcurrentLinkedQueue(inOrder(ids))
            coroutineScope {
                List(if (background) 2 else 8) {
                    async(Dispatchers.IO) {
                        while (true) {
                            val id = line.poll() ?: break
                            // background work steps aside when you start reading or searching
                            if (background && busy()) break
                            val source = manager.get(id) as? CatalogueSource
                            if (source != null) {
                                val took = if (background) tachiyomi.data.source.FirstPages.popularTook(id) else null
                                val answer = if (took != null) Answer(classify(took, null, false).first, took, null, null) else ask(source)
                                statuses += answer.health
                                if (answer.health.down && !works.get()) {
                                    held[id] = answer
                                } else {
                                    if (!answer.health.down) works.set(true)
                                    said(mapOf(id to answer))
                                    if (works.get()) held.keys.toList().forEach { k -> held.remove(k)?.let { said(mapOf(k to it)) } }
                                }
                                if (background && took == null) kotlinx.coroutines.delay(1_000)
                            }
                            withContext(Dispatchers.Main) {
                                setInFlight(inFlight.value - id)
                                setProgress(Progress(true, done.incrementAndGet(), ids.size, background))
                            }
                        }
                    }
                }.awaitAll()
            }
            if (!works.get() && looksLikeOutage(statuses.toList())) {
                // your internet, not the sources: keep the previous results, change nothing
                setOutage(true)
                return
            }
            setOutage(false)
            if (held.isNotEmpty()) said(held.toMap())
            if (!background && ids.size > 1) {
                val now = System.currentTimeMillis()
                lastFullCheck.value = now
                prefs()?.edit()?.putLong("_last", now)?.apply()
            }
        } finally {
            setInFlight(emptySet())
            setProgress(Progress(false, done.get(), ids.size, background))
        }
    }

    /** One source's answer; [tries]: how often in a row it was bad (a bad one is asked twice). */
    private class Answer(val health: Health, val ms: Long, val error: String?, val cause: Throwable?, val tries: Int = 1)

    /** No answer or a real error. Not: a login, a human check, "slow down". */
    private val Health.down get() = this == Health.TIMED_OUT || this == Health.NO_CONNECTION || this == Health.UNAVAILABLE

    /** Its Popular list. A site that isn't even there gets less time, and a bad answer a second chance. */
    private suspend fun ask(source: CatalogueSource): Answer = coroutineScope {
        val there = async { siteAnswers(source) }
        var last: Answer? = null
        for (n in 1..2) {
            val gone = n == 2 && there.await() == Site.GONE
            val start = System.currentTimeMillis()
            var error: Throwable? = null
            var timedOut = false
            var nothing = false
            try {
                if (tachiyomi.data.source.FirstPages.popularTook(source.id) != null) tachiyomi.data.source.FirstPages.forget(source.id)
                // shared with a page that's asking right now: a second question waits in the site's line, and
                // that wait made a good source look slow
                val page = withTimeout(if (n == 1) 15_000L else if (gone) 5_000L else 10_000L) { tachiyomi.data.source.FirstPages.popular(source) }
                if (page.mangas.isEmpty()) nothing = true
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                timedOut = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = e
            }
            val ms = System.currentTimeMillis() - start
            // novel plugins give an empty list where others say what went wrong: ask the site itself
            val (health, word) = if (nothing) empty(there.await(), (results.value[source.id]?.lastOk ?: 0L) > 0L) else classify(ms, error, timedOut)
            last = Answer(health, ms, word, error, n)
            if (!health.down) break
            if (n == 1) kotlinx.coroutines.delay(1_500)
        }
        there.cancel()
        last!!
    }

    /**
     * Is the site there at all? A plain, short question: without the app's Cloudflare helper (that opens a hidden browser,
     * slow), and any answer counts, also "are you human". Used to wait less for a dead site, and to understand an empty list.
     */
    private suspend fun siteAnswers(source: CatalogueSource): Site = withContext(Dispatchers.IO) {
        val host = runCatching { tachiyomi.data.source.FirstPages.hostOf(source) }.getOrNull() ?: return@withContext Site.THERE
        try {
            plain.newCall(okhttp3.Request.Builder().url("https://$host/").head().build()).execute().use {
                if (it.header("cf-mitigated").equals("challenge", ignoreCase = true)) Site.HUMAN_CHECK else Site.THERE
            }
        } catch (e: java.io.IOException) {
            Site.GONE
        } catch (e: IllegalArgumentException) {
            Site.THERE
        }
    }

    internal enum class Site { THERE, HUMAN_CHECK, GONE }

    /** An empty list, no error (tested). A source that never had a list isn't blamed for not having one. */
    internal fun empty(site: Site, workedBefore: Boolean): Pair<Health, String?> = when {
        site == Site.HUMAN_CHECK -> Health.VERIFICATION_REQUIRED to "Needs verification in WebView"
        site == Site.GONE && workedBefore -> Health.NO_CONNECTION to "No connection or site not found"
        workedBefore -> Health.UNAVAILABLE to "Empty list"
        else -> Health.ONLINE to null
    }

    private val plain by lazy {
        Injekt.get<eu.kanade.tachiyomi.network.NetworkHelper>().client.newBuilder().apply { interceptors().clear(); networkInterceptors().clear() }
            .connectTimeout(4, java.util.concurrent.TimeUnit.SECONDS).callTimeout(6, java.util.concurrent.TimeUnit.SECONDS).build()
    }

    /** The order of a check: see [run]. */
    private fun inOrder(ids: List<Long>): List<Long> {
        val pinned = runCatching { Injekt.get<eu.kanade.domain.source.service.SourcePreferences>().pinnedSources.get().mapNotNull { it.toLongOrNull() }.toSet() }.getOrDefault(emptySet())
        return MugiSourceOrderRule.checkFirst(ids, eu.kanade.tachiyomi.ui.browse.MugiHomeState.source.value, pinned, MugiSourceOrder.order.value, notWorkingIds())
    }

    private suspend fun said(answers: Map<Long, Answer>) = withContext(Dispatchers.Main) {
        val now = System.currentTimeMillis()
        // feed automatic pausing / resuming (genuine faults only; the existing rule decides; never your own choices)
        answers.forEach { (id, o) ->
            when {
                o.health == Health.ONLINE || o.health == Health.SLOW -> MugiSourcePause.recordSuccess(id)
                o.health == Health.AUTH_REQUIRED || o.health == Health.VERIFICATION_REQUIRED ||
                    o.health == Health.ACCESS_BLOCKED -> MugiSourcePause.recordNeedsLogin(id)
                !o.health.temporary -> o.cause?.let { MugiSourcePause.recordFailure(id, it) }
            }
        }
        val prev = results.value
        val changed = answers.mapValues { (id, o) -> merge(prev[id], o.health, o.ms, now, o.error, o.tries) }
        publish(prev + changed)
        persist(changed)
    }

    // ---------------------------------------------------------------- not working: to the end, and asked again

    /** Bad twice in a row, or paused. One good answer and it's back. */
    internal fun broken(r: Result?): Boolean = r != null && r.status.down && r.fails + r.temp >= 2

    fun notWorking(id: Long): Boolean = broken(results.value[id]) || MugiSourcePause.isPaused(id)
    fun notWorkingIds(): Set<Long> = results.value.filterValues { broken(it) }.keys + MugiSourcePause.pausedIds()

    /** 3 minutes after it was found broken, then 6, 12, ... at most an hour. */
    internal fun askAgainAt(r: Result): Long = r.at + (3L shl ((r.fails + r.temp) / 2 - 1).coerceIn(0, 5)).coerceAtMost(60L) * 60_000L

    /** Home calls this every minute while you're looking at it. */
    fun recheckBroken(ids: List<Long>) {
        if (checking.value || busy() || !online()) return
        val now = System.currentTimeMillis()
        val due = ids.filter { id -> !manuallyDisabled(id) && notWorking(id) && (results.value[id]?.let { askAgainAt(it) <= now } ?: true) }
        if (due.isNotEmpty()) job = scope.launch { run(due, background = true) }
    }

    /** You opened a source: that's a check too. A bad one is asked once more before anything is said. */
    fun heard(id: Long, ms: Long, error: Throwable?) {
        if (id in inFlight.value) return
        scope.launch {
            val (health, word) = classify(ms, error, false)
            if (!health.down) return@launch said(mapOf(id to Answer(health, ms, word, error)))
            kotlinx.coroutines.delay(1_000)
            if (!checking.value && online()) run(listOf(id), background = false)
        }
    }
}

/**
 * Your own order of sources (set in Browse → Discover with Edit order). The Library's Sources
 * popup and Discover both list sources in this order; new ones go after, by name.
 */
object MugiSourceOrder {
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_source_order"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val order = androidx.compose.runtime.mutableStateOf(
        prefs()?.getString("order", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() },
    )

    fun <T> sorted(items: List<T>, id: (T) -> Long): List<T> {
        val o = order.value
        if (o.isEmpty()) return items
        val idx = o.withIndex().associate { it.value to it.index }
        return items.withIndex().sortedWith(compareBy({ idx[id(it.value)] ?: Int.MAX_VALUE }, { it.index })).map { it.value }
    }

    /**
     * Every source in your order, pinned or not (owner, Dec 28: tabs in the order you want). One you never moved: a
     * pinned one goes to the front, any other to the end.
     */
    fun <T> all(items: List<T>, pinned: (T) -> Boolean, id: (T) -> Long): List<T> = MugiSourceOrderRule.all(items, order.value, pinned, id)

    /** Pinned just now: to the front, wherever it was. You can still drag it away from there. */
    fun toFront(id: Long) {
        val next = order.value - id
        if (next == order.value) return
        order.value = next
        prefs()?.edit()?.putString("order", next.joinToString(","))?.apply()
    }

    /** Before beta 80 pinned ones were always shown first, whatever the saved order said: once, that becomes the order. */
    fun keepPinnedFirst(kind: String, items: List<Pair<Long, Boolean>>) {
        val p = prefs() ?: return
        if (items.isEmpty() || p.getBoolean("front80_$kind", false)) return
        val next = MugiSourceOrderRule.pinnedFirst(order.value, items.filter { it.second }.map { it.first }.toSet())
        order.value = next
        p.edit().putString("order", next.joinToString(",")).putBoolean("front80_$kind", true).apply()
    }

    /** A whole new order of the tabs you see (what isn't among them keeps following). */
    fun set(list: List<Long>) {
        val next = list + order.value.filterNot { it in list }
        order.value = next
        prefs()?.edit()?.putString("order", next.joinToString(","))?.apply()
    }

    /** Drag and drop: puts [fromId] where [toId] is within [visible] (the list you're looking at). */
    fun moveTo(visible: List<Long>, fromId: Long, toId: Long) {
        val list = visible.toMutableList()
        val i = list.indexOf(fromId)
        val j = list.indexOf(toId)
        if (i < 0 || j < 0 || i == j) return
        list.add(j, list.removeAt(i))
        val next = list + order.value.filterNot { it in list }
        order.value = next
        prefs()?.edit()?.putString("order", next.joinToString(","))?.apply()
    }

    /** Moves [sourceId] one step up (-1) or down (+1) within [visible] (the list you're looking at). */
    fun move(visible: List<Long>, sourceId: Long, dir: Int) {
        val list = visible.toMutableList()
        val i = list.indexOf(sourceId)
        val j = i + dir
        if (i < 0 || j !in list.indices) return
        list[i] = list[j]; list[j] = sourceId
        // keep the order of sources not on screen after these
        val rest = order.value.filterNot { it in list }
        val next = list + rest
        order.value = next
        prefs()?.edit()?.putString("order", next.joinToString(","))?.apply()
    }
}
