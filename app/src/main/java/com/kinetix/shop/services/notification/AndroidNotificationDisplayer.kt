package com.kinetix.shop.services.notification

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kinetix.shop.R
import com.kinetix.shop.models.notification.ForegroundPushNotification
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidNotificationDisplayer @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificationDisplayer {
    private val nextNotificationId = AtomicInteger(1000)

    override fun showForegroundNotification(
        notification: ForegroundPushNotification,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return
            }
        }
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) {
            return
        }

        val channelId = if (!notification.orderId.isNullOrBlank()) {
            NotificationChannelIds.ORDERS
        } else {
            NotificationChannelIds.GENERAL
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            val orderId = notification.orderId?.takeIf { it.isNotBlank() }
            if (orderId != null) {
                putExtra(DefaultPushMessageHandler.KEY_ORDER_ID, orderId)
            }
        }
        val notificationId = nextNotificationId.incrementAndGet()
        val pendingIntent = launchIntent?.let { resolvedIntent ->
            PendingIntent.getActivity(
                context,
                notificationId,
                resolvedIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_kinetix_notification)
            .setColor(ContextCompat.getColor(context, R.color.kinetix_primary))
            .setContentTitle(notification.title)
            .setContentText(notification.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.body))
            .setAutoCancel(true)
        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent)
        }

        manager.notify(notificationId, builder.build())
    }
}
