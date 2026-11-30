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
