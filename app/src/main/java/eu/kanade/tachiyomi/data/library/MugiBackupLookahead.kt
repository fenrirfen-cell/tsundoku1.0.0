package eu.kanade.tachiyomi.data.library

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.interactor.GetLibraryManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * "Suggested backup" (owner Dec 20): for the few books you're reading that have no backup yet, quietly find the best
 * backup ahead of time, so the book page can offer it with one tap and no search. Only on Wi-Fi (unmetered), only the
 * 5 most recently read books, each at most once a day, one book at a time.
 */
object MugiBackupLookahead {
    data class Suggestion(val sourceId: Long, val sourceName: String, val url: String, val title: String, val latest: Double?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var ranThisSession = false

    private fun prefs(context: Context) = context.getSharedPreferences(
        eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_backup_lookahead"), Context.MODE_PRIVATE,
    )

    fun suggestion(context: Context, mangaId: Long): Suggestion? {
        val raw = prefs(context).getString("s_$mangaId", null) ?: return null
        val p = raw.split('\u0001')
        if (p.size < 5) return null
        return Suggestion(p[0].toLongOrNull() ?: return null, p[1], p[2], p[3], p[4].toDoubleOrNull())
    }

    fun clear(context: Context, mangaId: Long) = prefs(context).edit().remove("s_$mangaId").apply()

    fun runOnce(context: Context) {
        if (ranThisSession) return
        ranThisSession = true
        val app = context.applicationContext
        scope.launch {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@launch
            if (cm.isActiveNetworkMetered) return@launch
            val books = runCatching { Injekt.get<GetLibraryManga>().await() }.getOrDefault(emptyList())
                .filter { it.lastRead > 0 }.sortedByDescending { it.lastRead }.take(5).map { it.manga }
            val p = prefs(app)
            val now = System.currentTimeMillis()
            for (book in books) {
                if (MugiAltSources.backups(book.id).isNotEmpty()) continue
                if (now - p.getLong("t_${book.id}", 0L) < 24 * 3600_000L) continue
                p.edit().putLong("t_${book.id}", now).apply()
                val found = runCatching { MugiAltSources.findInOtherSources(book, limit = 25) }.getOrDefault(emptyList()).take(5)
                val main = MugiAltSources.mainLatest(book)
                val best = found.mapNotNull { c ->
                    val l = MugiAltSources.latest(book, c.source.id, c.manga.url, c.manga.title)
                    if (l != null && (main == null || l.chapter >= main)) c to l else null
                }.maxWithOrNull(compareBy<Pair<MugiAltSources.Candidate, MugiAltSources.Latest>> { it.second.chapter }.thenBy { it.second.uploadedAt })
                if (best == null) { p.edit().remove("s_${book.id}").apply(); continue }
                val (c, l) = best
                p.edit().putString(
                    "s_${book.id}",
                    listOf(c.source.id.toString(), c.source.name, c.manga.url, c.manga.title, l.chapter.toString()).joinToString("\u0001"),
                ).apply()
            }
        }
    }
}
