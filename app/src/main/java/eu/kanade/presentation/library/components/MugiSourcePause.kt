package eu.kanade.presentation.library.components

import androidx.compose.runtime.mutableStateOf
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Broken sources are paused until they work again. A source that fails 3 searches in a row with a
 * "broken" error (a script error like "window is not defined", the site answering 404 / 403 / 5xx,
 * an outdated extension) is skipped in searches, which makes searching faster, not slower. Being
 * offline or a slow connection never counts. It is tried again on its own once a day, and any
 * success (a search, or Source Health) turns it straight back on. You can also retry them yourself.
 */
object MugiSourcePause {
    private const val PREFS = "mugi_source_pause"
    private const val FAILS_TO_PAUSE = 3
    private const val RETRY_AFTER_MS = 24 * 60 * 60 * 1000L

    private data class Entry(val fails: Int, val pausedUntil: Long)

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    private val entries = mutableStateOf(load())

    /** Bumps whenever a source is paused or turned back on (screens can refresh from it). */
    val version = mutableStateOf(0)

    private fun load(): Map<Long, Entry> = prefs()?.all.orEmpty().mapNotNull { (k, v) ->
        val id = k.toLongOrNull() ?: return@mapNotNull null
        val p = (v as? String)?.split('|') ?: return@mapNotNull null
        id to Entry(p.getOrNull(0)?.toIntOrNull() ?: 0, p.getOrNull(1)?.toLongOrNull() ?: 0L)
    }.toMap()

    private fun put(id: Long, e: Entry?) {
        entries.value = if (e == null) entries.value - id else entries.value + (id to e)
        prefs()?.edit()?.apply { if (e == null) remove(id.toString()) else putString(id.toString(), "${e.fails}|${e.pausedUntil}") }?.apply()
    }

    /** Paused right now (skip it in searches). After a day it gets one try again. */
    fun isPaused(id: Long, now: Long = System.currentTimeMillis()): Boolean =
        entries.value[id]?.let { it.pausedUntil > now } == true

    fun pausedIds(now: Long = System.currentTimeMillis()): Set<Long> =
        entries.value.filterValues { it.pausedUntil > now }.keys

    fun recordSuccess(id: Long) {
        val had = entries.value[id] ?: return
        put(id, null)
        if (had.pausedUntil > 0) version.value += 1
    }

    fun recordFailure(id: Long, error: Throwable, now: Long = System.currentTimeMillis()) {
        if (!isBroken(error)) return
        val fails = (entries.value[id]?.fails ?: 0) + 1
        val pause = fails >= FAILS_TO_PAUSE
        put(id, Entry(fails, if (pause) now + RETRY_AFTER_MS else 0L))
        if (pause) version.value += 1
    }

    /** Turns every paused source back on (the "Try them again" button). */
    fun resumeAll() {
        entries.value.keys.toList().forEach { put(it, null) }
        version.value += 1
    }

    /** A real fault in the source, not your connection. */
    fun isBroken(e: Throwable): Boolean {
        if (e is kotlinx.coroutines.CancellationException) return false
        if (e is java.net.UnknownHostException || e is java.net.ConnectException ||
            e is java.net.SocketTimeoutException || e is java.io.InterruptedIOException ||
            e is javax.net.ssl.SSLException
        ) return false
        if (e is LinkageError) return true
        val msg = (e.message ?: "").lowercase()
        return brokenRule(e.javaClass.simpleName, msg)
    }

    /** The message rule (tested): script errors and HTTP error pages count, nothing network-ish. */
    fun brokenRule(type: String, message: String): Boolean {
        val m = message.lowercase()
        if ("timeout" in m || "timed out" in m || "unable to resolve host" in m || "no address" in m) return false
        val http = Regex("""http error (\d{3})""").find(m)?.groupValues?.get(1)?.toIntOrNull()
        if (http != null) return http == 403 || http == 404 || http == 410 || http >= 500
        return "referenceerror" in m || "typeerror" in m || "syntaxerror" in m || "is not defined" in m ||
            "is not a function" in m || type.contains("Parse", ignoreCase = true) || type.contains("Json", ignoreCase = true)
    }
}
