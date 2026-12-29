package eu.kanade.tachiyomi.data.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.notify
import tachiyomi.core.common.Constants
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * MugiVerse (Read side only): quiet hours for new-chapter alerts. Chapters are still checked
 * overnight; the alert waits until the "until" hour and arrives as one notification.
 * Stored in the app's normal settings, so it's part of the backup.
 */
object MugiQuietHours {
    private val store get() = Injekt.get<PreferenceStore>()
    val enabled by lazy { store.getBoolean("mugi_quiet_hours", false) }
    val fromHour by lazy { store.getInt("mugi_quiet_from", 23) }
    val untilHour by lazy { store.getInt("mugi_quiet_until", 8) }

    private const val TAG = "MugiQuietHoursRelease"
    private const val ID_HELD = -310

    fun isQuietNow(): Boolean {
        if (!enabled.get()) return false
        val from = fromHour.get()
        val until = untilHour.get()
        if (from == until) return false
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (from < until) h in from until until else h >= from || h < until
    }

    /** Holds these books' new chapters until quiet hours end. */
    fun hold(context: Context, books: List<Pair<String, Int>>) {
        val prefs = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_notify"), Context.MODE_PRIVATE)
        val held = LinkedHashMap<String, Int>()
        prefs.getString("held", null)?.lines()?.mapNotNull { line ->
            line.split('\t').takeIf { it.size == 2 }?.let { it[0] to (it[1].toIntOrNull() ?: 0) }
        }?.forEach { (t, n) -> held[t] = n }
        books.forEach { (t, n) -> held[t] = (held[t] ?: 0) + n }
        prefs.edit().putString("held", held.entries.joinToString("\n") { "${it.key.replace('\t', ' ').replace('\n', ' ')}\t${it.value}" }).apply()

        val now = Calendar.getInstance()
        val end = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, untilHour.get())
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            if (!after(now)) add(Calendar.DAY_OF_MONTH, 1)
        }
        val request = OneTimeWorkRequestBuilder<Release>()
            .setInitialDelay(end.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
    }

    class Release(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val prefs = applicationContext.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_notify"), Context.MODE_PRIVATE)
            val held = prefs.getString("held", null)?.lines()?.mapNotNull { line ->
                line.split('\t').takeIf { it.size == 2 }?.let { it[0] to (it[1].toIntOrNull() ?: 0) }
            }.orEmpty()
            prefs.edit().remove("held").apply()
            if (held.isEmpty()) return Result.success()
            val hide = runCatching {
                Injekt.get<SecurityPreferences>().hideNotificationContent.get() || eu.kanade.tachiyomi.vault.Vault.hideReadInNotifications()
            }.getOrDefault(true)
            val chapters = held.sumOf { it.second }
            val title = if (chapters == 1) "1 new chapter overnight" else "$chapters new chapters overnight"
            val body = if (hide) {
                if (held.size == 1) "In 1 book" else "In ${held.size} books"
            } else {
                held.joinToString("\n") { (t, n) -> if (n == 1) t else "$t ($n)" }
            }
            val intent = Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                action = Constants.SHORTCUT_UPDATES
            }
            val pending = PendingIntent.getActivity(
                applicationContext, ID_HELD, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            applicationContext.notify(ID_HELD, Notifications.CHANNEL_NEW_CHAPTERS) {
                setContentTitle(title)
                setContentText(body.lineSequence().first())
                setStyle(NotificationCompat.BigTextStyle().bigText(body))
                setSmallIcon(eu.kanade.tachiyomi.R.drawable.ic_fenrir_notification)
                setContentIntent(pending)
                setAutoCancel(true)
            }
            return Result.success()
        }
    }
}
