package eu.kanade.tachiyomi.data.notification

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.extension.api.ExtensionApi
import eu.kanade.tachiyomi.jsplugin.JsPluginManager
import eu.kanade.tachiyomi.util.system.notify
import kotlinx.coroutines.delay
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

/**
 * MugiVerse: checks for updates in the background, every 12 hours (also when Read opens):
 * - extensions (the app's own check, at most once a day), and
 * - novel plugins (LNReader plugins like Novel Fire), which had no update notification before.
 * Each sends a notification only when there's something new to update.
 */
class MugiUpdateCheckJob(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runCatching { ExtensionApi().checkForUpdates(applicationContext) }
        runCatching { checkPlugins(applicationContext) }
        return Result.success()
    }

    companion object {
        private const val TAG = "MugiUpdateCheck"

        /** Read settings → Notifications: extension and novel plugin update alerts on/off. */
        val enabled by lazy { Injekt.get<tachiyomi.core.common.preference.PreferenceStore>().getBoolean("mugi_ext_notify", true) }
        private const val ID_PLUGIN_UPDATES = -405

        /** Runs every 12 hours while there's internet. Safe to call often (keeps the existing one). */
        fun setup(context: Context) {
            val request = PeriodicWorkRequestBuilder<MugiUpdateCheckJob>(12, TimeUnit.HOURS, 2, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(TAG, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Novel plugins with a newer version in your plugin repositories: one notification. */
        suspend fun checkPlugins(context: Context) {
            if (!enabled.get()) return
            val manager = Injekt.get<JsPluginManager>()
            // the installed list loads in the background when the app starts
            repeat(20) { if (manager.installedPlugins.value.isEmpty()) delay(250) }
            val installed = manager.installedPlugins.value
            if (installed.isEmpty()) return
            manager.refreshAvailablePlugins()
            val available = manager.availablePlugins.value.associateBy { it.id }
            val updates = installed.mapNotNull { ip -> available[ip.plugin.id]?.takeIf { it.version != ip.plugin.version }?.name }
            val prefs = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_metadata"), Context.MODE_PRIVATE)
            val key = updates.sorted().joinToString("|")
            if (updates.isEmpty()) {
                prefs.edit().remove("plugin_updates_notified").apply()
                return
            }
            // the same list isn't announced twice
            if (prefs.getString("plugin_updates_notified", null) == key) return
            prefs.edit().putString("plugin_updates_notified", key).apply()
            val names = updates.joinToString(", ")
            context.notify(ID_PLUGIN_UPDATES, Notifications.CHANNEL_EXTENSIONS_UPDATE) {
                setContentTitle(if (updates.size == 1) "1 novel plugin update" else "${updates.size} novel plugin updates")
                setContentText(names)
                setStyle(NotificationCompat.BigTextStyle().bigText(names))
                setSmallIcon(eu.kanade.tachiyomi.R.drawable.ic_fenrir_notification)
                setContentIntent(NotificationReceiver.openExtensionsPendingActivity(context))
                setAutoCancel(true)
            }
        }
    }
}
