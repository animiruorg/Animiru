package animiru.data.airing

import android.content.Context
import android.graphics.BitmapFactory
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import mihon.icons.materialsymbols.R as MaterialSymbolsR

@Inject
class AiringUpdateNotifier(
    private val context: Context,
) {

    /**
     * Pending intent of action that cancels the airing update
     */
    private val cancelIntent by lazy {
        NotificationReceiver.cancelAiringUpdatePendingBroadcast(context)
    }

    /**
     * Bitmap of the app for notifications.
     */
    private val notificationBitmap by lazy {
        BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
    }

    fun showUpdateNotification() {
        val notification = context.notificationBuilder(Notifications.CHANNEL_LIBRARY_PROGRESS) {
            setContentTitle(context.stringResource(MR.strings.app_name))
            setSmallIcon(MaterialSymbolsR.drawable.rounded_refresh)
            setLargeIcon(notificationBitmap)
            setOngoing(true)
            setOnlyAlertOnce(true)
            setContentTitle("Updating airing")
            setProgress(100, 0, true)
            addAction(
                MaterialSymbolsR.drawable.rounded_close,
                context.stringResource(MR.strings.action_cancel),
                cancelIntent,
            )
        }
            .build()

        context.notify(
            Notifications.ID_AIRING_UPDATE,
            notification,
        )
    }

    fun cancelUpdateNotification() {
        context.cancelNotification(Notifications.ID_AIRING_UPDATE)
    }
}
