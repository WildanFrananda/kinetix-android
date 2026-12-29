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
import com.kinetix.shop.models.call.IncomingCallWakeup
import com.kinetix.shop.models.ids.CallId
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

    override fun showIncomingCallNotification(
        wakeup: IncomingCallWakeup,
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

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(DefaultPushMessageHandler.KEY_CALL_ID, wakeup.callId.value)
            putExtra(DefaultPushMessageHandler.KEY_CONVERSATION_ID, wakeup.conversationId.value)
            putExtra(DefaultPushMessageHandler.KEY_ORDER_NUMBER, wakeup.orderNumber.value)
            putExtra(DefaultPushMessageHandler.KEY_CALLER_PRINCIPAL_ID, wakeup.callerPrincipalId.value)
            putExtra(DefaultPushMessageHandler.KEY_EXPIRES_AT_MS, wakeup.expiresAtEpochMillis.toString())
        }
        val notificationId = callNotificationId(wakeup.callId)
        val pendingIntent = launchIntent?.let { resolvedIntent ->
            PendingIntent.getActivity(
                context,
                notificationId,
                resolvedIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val title = context.getString(R.string.voice_call_notification_title)
        val body = context.getString(
            R.string.voice_call_notification_body_format,
            wakeup.orderNumber.value,
        )
        val timeoutMillis = (wakeup.expiresAtEpochMillis - System.currentTimeMillis()).coerceIn(5_000L, 45_000L)

        val builder = NotificationCompat.Builder(context, NotificationChannelIds.CALLS)
            .setSmallIcon(R.drawable.ic_kinetix_notification)
            .setColor(ContextCompat.getColor(context, R.color.kinetix_primary))
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setTimeoutAfter(timeoutMillis)
            .setAutoCancel(true)
        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent)
        }

        manager.notify(notificationId, builder.build())
    }

    override fun cancelIncomingCallNotification(
        callId: CallId,
    ) {
        NotificationManagerCompat.from(context).cancel(callNotificationId(callId))
    }

    private fun callNotificationId(
        callId: CallId,
    ): Int {
        return CALL_NOTIFICATION_BASE_ID + (callId.value.hashCode() and 0x7FFF)
    }

    private companion object {
        const val CALL_NOTIFICATION_BASE_ID = 50_000
    }
}
