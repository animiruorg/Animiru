package animiru.data.airing

import android.content.Context
import android.graphics.BitmapFactory
import android.os.SystemClock
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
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

    private var lastProgressNotificationTime = 0L

    @Synchronized
    fun showUpdateNotification(
        progress: Int,
        total: Int,
    ) {
        val now = SystemClock.elapsedRealtime()
        if (progress < total && now - lastProgressNotificationTime < NOTIF_PROGRESS_INTERVAL_MS) return
        lastProgressNotificationTime = now

        val notification = context.notificationBuilder(Notifications.CHANNEL_AIRING_UPDATE) {
            setContentTitle(context.stringResource(MR.strings.app_name))
            setSmallIcon(MaterialSymbolsR.drawable.rounded_refresh)
            setLargeIcon(notificationBitmap)
            setOngoing(true)
            setOnlyAlertOnce(true)
            setContentTitle(context.stringResource(AMMR.strings.airing_notifier_update_title))
            setProgress(total, progress, false)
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

    fun showError(error: String? = null) {
        val notification = context.notificationBuilder(Notifications.CHANNEL_AIRING_ERROR) {
            setContentTitle(context.stringResource(AMMR.strings.airing_notifier_title))
            setContentText(error ?: context.stringResource(AMMR.strings.airing_notifier_unknown_error))
            setSmallIcon(MaterialSymbolsR.drawable.rounded_filled_warning)
        }.build()

        context.notify(
            Notifications.ID_AIRING_ERROR,
            notification,
        )
    }

    fun cancelUpdateNotification() {
        context.cancelNotification(Notifications.ID_AIRING_UPDATE)
    }
}

private const val NOTIF_PROGRESS_INTERVAL_MS = 500L
