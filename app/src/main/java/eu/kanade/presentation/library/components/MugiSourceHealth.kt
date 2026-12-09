package eu.kanade.presentation.library.components

import androidx.compose.runtime.mutableStateOf
import eu.kanade.tachiyomi.source.CatalogueSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Source Health — ONE store for the whole Library side: the Library's Sources popup, Browse → Discover,
 * Browse → Sources, the extension list and the book page all read the same results.
 *
 * A check asks each installed source for the first page of its normal Popular list, a few at a time, with the
 * usual timeout. It shows what happened then, not a promise that every title works. Kept per source (on this
 * phone): status, time taken, when it was checked, a short error type, failures in a row and the last success —
 * no titles, links or account details.
 *
 * - Manual: [checkAll] (results stay when you leave the screen; [cancel] stops it).
 * - Background: [refreshStaleIfDue] re-checks only results older than a day, when a sources screen opens, at most
 *   every 6 hours, two at a time with a pause between, only with a connection — never at app start, during a
 *   search or while reading or playing (it's never called from those paths).
 * - Temporary problems never count as a source failure: no connection, timeouts and "too many requests" (HTTP 429)
 *   are recorded as Offline / Rate limited, and a run where most sources fail with network errors is treated as an
 *   internet outage and thrown away (the previous results stay).
 * - Automatic pausing of genuinely broken sources and resuming them when they work again stays in
 *   [MugiSourcePause] (searches and checks both feed it). It never touches sources you turned off yourself, your
 *   pins or your order.
 */
object MugiSourceHealth {
    enum class Status(val label: String) {
        WORKING("Working"), SLOW("Slow"), UNAVAILABLE("Unavailable"), OFFLINE("Offline"),
        RATE_LIMITED("Rate limited"), NOT_CHECKED("Not checked"),
    }

    /** [fails] = Unavailable results in a row; [lastOk] = when it last worked (0 = never seen working). */
    data class Result(val status: Status, val ms: Long, val at: Long, val error: String? = null, val fails: Int = 0, val lastOk: Long = 0) {
        fun isStale(now: Long = System.currentTimeMillis()) = now - at >= STALE_MS
    }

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

    /** When the last complete check finished (manual or background), or null. */
    val lastFullCheck = mutableStateOf(prefs()?.getLong("_last", 0L)?.takeIf { it > 0 })

    /** The last run was thrown away because the internet seemed to be down (shown as a note, not a failure). */
    val lastRunWasOutage = mutableStateOf(false)

    /** The same data as flows, for code that collects instead of reading Compose state. */
    val resultsFlow = kotlinx.coroutines.flow.MutableStateFlow(results.value)
    val progressFlow = kotlinx.coroutines.flow.MutableStateFlow(progress.value)

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private var job: kotlinx.coroutines.Job? = null

    private fun load(): Map<Long, Result> = prefs()?.all.orEmpty().mapNotNull { (k, v) ->
        val id = k.toLongOrNull() ?: return@mapNotNull null
        val p = (v as? String)?.split('|') ?: return@mapNotNull null
        val st = runCatching { Status.valueOf(p[0]) }.getOrNull() ?: return@mapNotNull null
        id to Result(
            st, p.getOrNull(1)?.toLongOrNull() ?: 0, p.getOrNull(2)?.toLongOrNull() ?: 0, p.getOrNull(3)?.ifBlank { null },
            p.getOrNull(4)?.toIntOrNull() ?: 0, p.getOrNull(5)?.toLongOrNull() ?: 0,
        )
    }.toMap()

    /** The last result, or null (Not checked) when there is none or it's more than a day old. */
    fun of(id: Long): Result? = results.value[id]?.takeIf { !it.isStale() }

    /** The last result even when it's old (callers show its age with [Result.at]). */
    fun latest(id: Long): Result? = results.value[id]

    private fun publish(map: Map<Long, Result>) {
        results.value = map
        resultsFlow.value = map
    }

    private fun setProgress(p: Progress) {
        progress.value = p
        progressFlow.value = p
        checking.value = p.running
    }

    private fun persist(changed: Map<Long, Result>) {
        prefs()?.edit()?.apply {
            changed.forEach { (id, r) -> putString(id.toString(), "${r.status.name}|${r.ms}|${r.at}|${r.error.orEmpty()}|${r.fails}|${r.lastOk}") }
        }?.apply()
    }

    /** One source's outcome (pure; unit-tested). [error] null = it answered. */
    internal fun classify(ms: Long, error: Throwable?, timedOut: Boolean): Pair<Status, String?> = when {
        timedOut -> Status.OFFLINE to "Timed out"
        error == null -> (if (ms > SLOW_MS) Status.SLOW else Status.WORKING) to null
        error is java.net.UnknownHostException -> Status.OFFLINE to "No connection or site not found"
        error is java.net.ConnectException || error is java.net.SocketTimeoutException || error is java.io.InterruptedIOException ->
            Status.OFFLINE to "Couldn't connect"
        is429(error) -> Status.RATE_LIMITED to "Too many requests"
        // a short, safe type only (never the message, which can hold links or names)
        else -> Status.UNAVAILABLE to (error::class.simpleName ?: "Error")
    }

    private fun is429(e: Throwable): Boolean =
        (e as? eu.kanade.tachiyomi.network.HttpException)?.code == 429 || "http error 429" in (e.message ?: "").lowercase()

    /**
     * A run where most answers were network problems looks like your internet, not the sources (pure; tested):
     * at least 3 sources checked and 80 % or more of them Offline.
     */
    internal fun looksLikeOutage(statuses: List<Status>): Boolean =
        statuses.size >= 3 && statuses.count { it == Status.OFFLINE } * 10 >= statuses.size * 8

    /** Merges a new outcome with the previous result (pure; tested): keeps failures-in-a-row and the last success. */
    internal fun merge(prev: Result?, status: Status, ms: Long, at: Long, error: String?): Result = when {
        status == Status.WORKING || status == Status.SLOW -> Result(status, ms, at, null, 0, at)
        status == Status.UNAVAILABLE -> Result(status, ms, at, error, (prev?.fails ?: 0) + 1, prev?.lastOk ?: 0)
        // unreachable in two checks in a row while other sources answered (outage runs are never recorded):
        // that's this source, not your connection
        status == Status.OFFLINE && prev?.status == Status.OFFLINE -> Result(Status.UNAVAILABLE, ms, at, "Not reachable in two checks", prev.fails + 1, prev.lastOk)
        // already unavailable and now unreachable: stays unavailable, not counted again
        status == Status.OFFLINE && prev?.status == Status.UNAVAILABLE -> prev.copy(at = at, ms = ms)
        // temporary: not a failure, the failure count stays as it was
        else -> Result(status, ms, at, error, prev?.fails ?: 0, prev?.lastOk ?: 0)
    }

    private fun online(): Boolean = runCatching {
        val cm = Injekt.get<android.app.Application>().getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(true)

    /** Checks the given installed sources now (manual "Check sources"). Leaving the screen doesn't stop it. */
    fun checkAll(ids: List<Long>) {
        if (checking.value || ids.isEmpty()) return
        job = scope.launch { run(ids.distinct(), background = false) }
    }

    /** Kept for existing callers: starts the check and waits for it. */
    suspend fun check(ids: List<Long>) {
        checkAll(ids)
        job?.join()
    }

    fun cancel() { job?.cancel() }

    /**
     * Background refresh of old results (only those older than a day) for the given sources. Call it when a sources
     * screen opens. At most every 6 hours, only with a working connection, two at a time.
     */
    fun refreshStaleIfDue(ids: List<Long>) {
        if (checking.value) return
        val p = prefs() ?: return
        val now = System.currentTimeMillis()
        if (now - p.getLong("_bg", 0L) < BACKGROUND_EVERY_MS) return
        val stale = ids.distinct().filter { results.value[it]?.isStale(now) != false }
        if (stale.isEmpty() || !online()) return
        p.edit().putLong("_bg", now).apply()
        job = scope.launch { run(stale, background = true) }
    }

    private suspend fun run(ids: List<Long>, background: Boolean) {
        if (!online()) {
            lastRunWasOutage.value = true
            return
        }
        setProgress(Progress(true, 0, ids.size, background))
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val outcomes = java.util.concurrent.ConcurrentHashMap<Long, Pair<Triple<Status, Long, String?>, Throwable?>>()
        try {
            val manager = Injekt.get<SourceManager>()
            val gate = Semaphore(if (background) 2 else 3)
            coroutineScope {
                ids.map { id ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            val source = manager.get(id) as? CatalogueSource
                            if (source != null) {
                                val start = System.currentTimeMillis()
                                var error: Throwable? = null
                                var timedOut = false
                                try {
                                    withTimeout(20_000L) { source.getPopularManga(1) }
                                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                                    timedOut = true
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Throwable) {
                                    error = e
                                }
                                val ms = System.currentTimeMillis() - start
                                val (st, err) = classify(ms, error, timedOut)
                                outcomes[id] = Triple(st, ms, err) to error
                                if (background) kotlinx.coroutines.delay(300)
                            }
                            setProgress(Progress(true, done.incrementAndGet(), ids.size, background))
                        }
                    }
                }.awaitAll()
            }
            val statuses = outcomes.values.map { it.first.first }
            if (looksLikeOutage(statuses)) {
                // your internet, not the sources: keep the previous results, change nothing
                lastRunWasOutage.value = true
                return
            }
            lastRunWasOutage.value = false
            val now = System.currentTimeMillis()
            val prev = results.value
            val changed = outcomes.mapValues { (id, o) -> merge(prev[id], o.first.first, o.first.second, now, o.first.third) }
            // feed automatic pausing / resuming (genuine faults only; never your own on/off choices)
            outcomes.forEach { (id, o) ->
                when (o.first.first) {
                    Status.WORKING, Status.SLOW -> MugiSourcePause.recordSuccess(id)
                    Status.UNAVAILABLE -> o.second?.let { MugiSourcePause.recordFailure(id, it) }
                    else -> Unit
                }
            }
            withContext(Dispatchers.Main) { publish(prev + changed) }
            persist(changed)
            if (!background) {
                lastFullCheck.value = now
                prefs()?.edit()?.putLong("_last", now)?.apply()
            }
        } finally {
            setProgress(Progress(false, done.get(), ids.size, background))
        }
    }
}

/**
 * Your own order of sources (set in Browse → Discover with Edit order). The Library's Sources
 * popup and Discover both list sources in this order; new ones go after, by name.
 */
object MugiSourceOrder {
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences("mugi_source_order", android.content.Context.MODE_PRIVATE)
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
