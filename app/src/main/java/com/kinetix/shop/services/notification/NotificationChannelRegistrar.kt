package com.kinetix.shop.services.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.kinetix.shop.R

object NotificationChannelRegistrar {
    fun registerChannels(
        context: Context,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val generalChannel = NotificationChannel(
            NotificationChannelIds.GENERAL,
            context.getString(R.string.notification_channel_general_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notification_channel_general_desc)
        }
        val ordersChannel = NotificationChannel(
            NotificationChannelIds.ORDERS,
            context.getString(R.string.notification_channel_orders_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_orders_desc)
        }
        val callsChannel = NotificationChannel(
            NotificationChannelIds.CALLS,
            context.getString(R.string.notification_channel_calls_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_calls_desc)
        }
        manager.createNotificationChannel(generalChannel)
        manager.createNotificationChannel(ordersChannel)
        manager.createNotificationChannel(callsChannel)
    }
}
