package com.kinetix.shop.services.notification

import com.kinetix.shop.models.notification.ForegroundPushNotification

interface NotificationDisplayer {
    fun showForegroundNotification(
        notification: ForegroundPushNotification,
    )
}
