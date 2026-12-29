package mihon.feature.upcoming

import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.notify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

/**
 * "Remind me" for books on the Upcoming calendar: a notification on the day the app expects the
 * book's next chapter (the same estimate the calendar shows). The estimate comes from the book's
 * own update history, so the reminder says "expected", never that a chapter is out.
 */
object UpcomingReminders {
    private const val PREFS = "mugi_upcoming_reminders"
    private const val KEY = "ids"
    private val _ids = MutableStateFlow<Set<Long>>(emptySet())
    val ids: StateFlow<Set<Long>> = _ids.asStateFlow()
    private var loaded = false

    private fun prefs(context: Context) = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName(PREFS), Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        _ids.value = prefs(context).getStringSet(KEY, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    }

    /** Turns the reminder on or off; on schedules it for [expectedAtMs] (skipped when that's past). */
    fun toggle(context: Context, mangaId: Long, title: String, expectedAtMs: Long?) {
        load(context)
        val next = if (mangaId in _ids.value) _ids.value - mangaId else _ids.value + mangaId
        _ids.value = next
        prefs(context).edit().putStringSet(KEY, next.map { it.toString() }.toSet()).apply()
        val work = WorkManager.getInstance(context)
        val name = "mugi_upcoming_reminder_$mangaId"
        if (mangaId !in next || expectedAtMs == null) {
            work.cancelUniqueWork(name)
            return
        }
        val delay = (expectedAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
        work.enqueueUniqueWork(
            name,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<UpcomingReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(eu.kanade.tachiyomi.mugi.MugiProfileJobs.stamp(workDataOf("id" to mangaId, "title" to title)))
                .build(),
        )
    }

    internal fun done(context: Context, mangaId: Long) {
        load(context)
        val next = _ids.value - mangaId
        _ids.value = next
        prefs(context).edit().putStringSet(KEY, next.map { it.toString() }.toSet()).apply()
    }
}

class UpcomingReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // MugiVerse: queued by another profile? wait until that profile is open again
        if (!eu.kanade.tachiyomi.mugi.MugiProfileJobs.belongsHere(applicationContext, inputData)) return Result.retry()
        val id = inputData.getLong("id", -1L)
        if (id < 0) return Result.success()
        val title = inputData.getString("title").orEmpty()
        // Secret Library books never reach system notifications at all
        if (runCatching { eu.kanade.tachiyomi.vault.Vault.isPrivate(id) }.getOrDefault(true)) return Result.success()
        // Regular Library: the title shows unless "Hide notification content" is on
        val hideTitle = runCatching {
            Injekt.get<eu.kanade.tachiyomi.core.security.SecurityPreferences>().hideNotificationContent.get() ||
                eu.kanade.tachiyomi.vault.Vault.hideReadInNotifications()
        }.getOrDefault(true)
        applicationContext.notify((0x7E0000 + (id % 0xFFFF)).toInt(), Notifications.CHANNEL_NEW_CHAPTERS) {
            setSmallIcon(R.drawable.ic_mihon)
            setContentTitle(if (hideTitle) "A book you follow" else title)
            setContentText("A new chapter is expected today.")
            setPriority(NotificationCompat.PRIORITY_DEFAULT)
            setAutoCancel(true)
        }
        UpcomingReminders.done(applicationContext, id)
        return Result.success()
    }
}
