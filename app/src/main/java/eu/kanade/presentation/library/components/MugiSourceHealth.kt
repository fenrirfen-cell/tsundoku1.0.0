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
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Source Health: the result of the last check you started (never in the background). A check asks
 * each installed source for the first page of its normal Popular list, a few at a time, with the
 * usual timeout. It shows what happened then, not a promise every title works. Only the status,
 * time taken, when, and a short error type are kept: no titles, links or account details.
 */
object MugiSourceHealth {
    enum class Status(val label: String) { WORKING("Working"), SLOW("Slow"), UNAVAILABLE("Unavailable"), OFFLINE("Offline"), NOT_CHECKED("Not checked") }
    data class Result(val status: Status, val ms: Long, val at: Long, val error: String? = null)

    private const val PREFS = "mugi_source_health"
    private const val SLOW_MS = 3_000L
    private const val STALE_MS = 24 * 60 * 60 * 1000L
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val results = mutableStateOf(load())
    val checking = mutableStateOf(false)

    private fun load(): Map<Long, Result> = prefs()?.all.orEmpty().mapNotNull { (k, v) ->
        val id = k.toLongOrNull() ?: return@mapNotNull null
        val p = (v as? String)?.split('|') ?: return@mapNotNull null
        val st = runCatching { Status.valueOf(p[0]) }.getOrNull() ?: return@mapNotNull null
        id to Result(st, p.getOrNull(1)?.toLongOrNull() ?: 0, p.getOrNull(2)?.toLongOrNull() ?: 0, p.getOrNull(3)?.ifBlank { null })
    }.toMap()

    /** The last result, or Not checked when there is none or it's more than a day old. */
    fun of(id: Long): Result? = results.value[id]?.takeIf { System.currentTimeMillis() - it.at < STALE_MS }

    private fun save(id: Long, r: Result) {
        results.value = results.value + (id to r)
        prefs()?.edit()?.putString(id.toString(), "${r.status.name}|${r.ms}|${r.at}|${r.error.orEmpty()}")?.apply()
    }

    /** Checks the given installed sources (3 at a time). Leaving the popup cancels it; a cancel is never a failure. */
    suspend fun check(ids: List<Long>) {
        if (checking.value) return
        checking.value = true
        try {
            val manager = Injekt.get<SourceManager>()
            val gate = Semaphore(3)
            coroutineScope {
                ids.distinct().map { id ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            val source = manager.get(id) as? CatalogueSource ?: return@withPermit
                            val start = System.currentTimeMillis()
                            val r = try {
                                withTimeout(20_000L) { source.getPopularManga(1) }
                                val ms = System.currentTimeMillis() - start
                                MugiSourcePause.recordSuccess(id)
                                Result(if (ms > SLOW_MS) Status.SLOW else Status.WORKING, ms, System.currentTimeMillis())
                            } catch (e: CancellationException) {
                                if (e is kotlinx.coroutines.TimeoutCancellationException) {
                                    Result(Status.UNAVAILABLE, System.currentTimeMillis() - start, System.currentTimeMillis(), "Timed out")
                                } else {
                                    throw e
                                }
                            } catch (e: java.net.UnknownHostException) {
                                Result(Status.OFFLINE, System.currentTimeMillis() - start, System.currentTimeMillis(), "No connection or site not found")
                            } catch (e: java.net.ConnectException) {
                                Result(Status.OFFLINE, System.currentTimeMillis() - start, System.currentTimeMillis(), "Couldn't connect")
                            } catch (e: Exception) {
                                // a short, safe type only (never the message, which can hold links or names)
                                Result(Status.UNAVAILABLE, System.currentTimeMillis() - start, System.currentTimeMillis(), e::class.simpleName ?: "Error")
                            }
                            withContext(Dispatchers.Main) { save(id, r) }
                        }
                    }
                }.awaitAll()
            }
        } finally {
            checking.value = false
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
