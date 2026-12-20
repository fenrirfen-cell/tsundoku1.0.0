package eu.kanade.tachiyomi.extension.api

import android.content.Context
import androidx.core.app.NotificationCompat
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notify
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.i18n.MR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class ExtensionUpdateNotifier(
    private val context: Context,
    private val securityPreferences: SecurityPreferences = Injekt.get(),
) {
    fun promptUpdates(names: List<String>) {
        // MugiVerse: Read settings → Notifications can turn these off
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugi &&
            runCatching { !eu.kanade.tachiyomi.data.notification.MugiUpdateCheckJob.enabled.get() }.getOrDefault(false)
        ) {
            return
        }
        context.notify(
            Notifications.ID_UPDATES_TO_EXTS,
            Notifications.CHANNEL_EXTENSIONS_UPDATE,
        ) {
            setContentTitle(
                context.pluralStringResource(
                    MR.plurals.update_check_notification_ext_updates,
                    names.size,
                    names.size,
                ),
            )
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                // MugiVerse (owner, Dec 20): reading extensions are never named in a notification (privacy); tapping
                // opens the Library's extension list (behind the Library lock when it's locked)
                setContentTitle(if (names.size == 1) "1 reading extension update" else "${names.size} reading extension updates")
                setContentText("Tap to see them in the Library")
                addAction(0, "Update all", NotificationReceiver.updateAllExtensionsPendingBroadcast(context))
            } else if (!securityPreferences.hideNotificationContent.get()) {
                val extNames = names.joinToString(", ")
                setContentText(extNames)
                setStyle(NotificationCompat.BigTextStyle().bigText(extNames))
            }
            setSmallIcon(eu.kanade.tachiyomi.R.drawable.ic_fenrir_notification)
            setContentIntent(NotificationReceiver.openExtensionsPendingActivity(context))
            setAutoCancel(true)
        }
    }

    fun dismiss() {
        context.cancelNotification(Notifications.ID_UPDATES_TO_EXTS)
    }
}
