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
 *
 * Sources that need a login or a verification (401 / 403 / 407, Cloudflare, captcha) are NOT broken: they never count
 * toward the pause above. After 2 such answers in a row they are only held back from searches for 6 hours (your settings
 * are untouched), then tried again; any success — or you signing in and it working — releases them at once.
 */
object MugiSourcePause {
    private const val PREFS = "mugi_source_pause"
    private const val FAILS_TO_PAUSE = 3
    private const val RETRY_AFTER_MS = 24 * 60 * 60 * 1000L
    private const val LOGIN_FAILS_TO_HOLD = 2
    private const val LOGIN_HOLD_MS = 6 * 60 * 60 * 1000L

    private data class Entry(val fails: Int, val pausedUntil: Long, val loginFails: Int = 0, val loginUntil: Long = 0L)

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    private val entries = mutableStateOf(load())

    /** Bumps whenever a source is paused or turned back on (screens can refresh from it). */
    val version = mutableStateOf(0)

    private fun load(): Map<Long, Entry> = prefs()?.all.orEmpty().mapNotNull { (k, v) ->
        val id = k.toLongOrNull() ?: return@mapNotNull null
        val p = (v as? String)?.split('|') ?: return@mapNotNull null
        id to Entry(
            p.getOrNull(0)?.toIntOrNull() ?: 0, p.getOrNull(1)?.toLongOrNull() ?: 0L,
            p.getOrNull(2)?.toIntOrNull() ?: 0, p.getOrNull(3)?.toLongOrNull() ?: 0L,
        )
    }.toMap()

    private fun put(id: Long, e: Entry?) {
        entries.value = if (e == null) entries.value - id else entries.value + (id to e)
        prefs()?.edit()?.apply { if (e == null) remove(id.toString()) else putString(id.toString(), "${e.fails}|${e.pausedUntil}|${e.loginFails}|${e.loginUntil}") }?.apply()
    }

    /** Paused right now (skip it in searches). After a day it gets one try again. */
    fun isPaused(id: Long, now: Long = System.currentTimeMillis()): Boolean =
        entries.value[id]?.let { it.pausedUntil > now } == true

    fun pausedIds(now: Long = System.currentTimeMillis()): Set<Long> =
        entries.value.filterValues { it.pausedUntil > now }.keys

    /** Held back from searches because it needs a login / verification (not broken, not turned off). */
    fun needsLogin(id: Long, now: Long = System.currentTimeMillis()): Boolean =
        entries.value[id]?.let { it.loginUntil > now } == true

    fun needsLoginIds(now: Long = System.currentTimeMillis()): Set<Long> =
        entries.value.filterValues { it.loginUntil > now }.keys

    /** Everything searches skip right now: paused (broken) plus held for login. */
    fun skippedIds(now: Long = System.currentTimeMillis()): Set<Long> = pausedIds(now) + needsLoginIds(now)

    fun recordSuccess(id: Long) {
        val had = entries.value[id] ?: return
        put(id, null)
        if (had.pausedUntil > 0 || had.loginUntil > 0) version.value += 1
    }

    fun recordFailure(id: Long, error: Throwable, now: Long = System.currentTimeMillis()) {
        if (isAuth(error)) return recordNeedsLogin(id, now)
        if (!isBroken(error)) return
        val e = entries.value[id] ?: Entry(0, 0L)
        val fails = e.fails + 1
        val pause = fails >= FAILS_TO_PAUSE
        put(id, e.copy(fails = fails, pausedUntil = if (pause) now + RETRY_AFTER_MS else 0L))
        if (pause) version.value += 1
    }

    /** A login / verification answer: never counts as broken; 2 in a row hold it back from searches for 6 h. */
    fun recordNeedsLogin(id: Long, now: Long = System.currentTimeMillis()) {
        val e = entries.value[id] ?: Entry(0, 0L)
        val n = e.loginFails + 1
        val hold = n >= LOGIN_FAILS_TO_HOLD
        put(id, e.copy(loginFails = n, loginUntil = if (hold) now + LOGIN_HOLD_MS else e.loginUntil))
        if (hold && e.loginUntil <= now) version.value += 1
    }

    /** Turns every paused source back on (the "Try them again" button). */
    fun resumeAll() {
        entries.value.keys.toList().forEach { put(it, null) }
        version.value += 1
    }

    /** Needs a login or a verification (not broken). */
    fun isAuth(e: Throwable): Boolean {
        if (e is kotlinx.coroutines.CancellationException) return false
        val code = (e as? eu.kanade.tachiyomi.network.HttpException)?.code
        return (code != null && authCode(code)) || authRule(e.message ?: "")
    }

    private fun authCode(code: Int) = code == 401 || code == 403 || code == 407

    /** The message rule (tested) for login / verification answers. */
    fun authRule(message: String): Boolean {
        val m = message.lowercase()
        // a script error that merely mentions "login" is a broken script, not a login prompt
        if ("referenceerror" in m || "typeerror" in m || "syntaxerror" in m || "is not defined" in m) return false
        val http = Regex("""http error (\d{3})""").find(m)?.groupValues?.get(1)?.toIntOrNull()
        if (http != null && authCode(http)) return true
        return loginWords(m)
    }

    /** Words that clearly mean a login or verification (a bare 403 without them is "Access blocked"). */
    fun loginWords(message: String): Boolean {
        val m = message.lowercase()
        return verificationWords(m) || "login" in m || "log in" in m || "sign in" in m || "unauthorized" in m
    }

    /** A human check (Cloudflare, captcha), as opposed to an account login. */
    fun verificationWords(message: String): Boolean {
        val m = message.lowercase()
        return "cloudflare" in m || "captcha" in m || "verify you are human" in m || "challenge" in m
    }

    /** A real fault in the source, not your connection. */
    fun isBroken(e: Throwable): Boolean {
        if (e is kotlinx.coroutines.CancellationException) return false
        if (isAuth(e)) return false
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
        if (authRule(m)) return false
        val http = Regex("""http error (\d{3})""").find(m)?.groupValues?.get(1)?.toIntOrNull()
        if (http != null) return http == 404 || http == 410 || http >= 500
        return "referenceerror" in m || "typeerror" in m || "syntaxerror" in m || "is not defined" in m ||
            "is not a function" in m || type.contains("Parse", ignoreCase = true) || type.contains("Json", ignoreCase = true)
    }
}
