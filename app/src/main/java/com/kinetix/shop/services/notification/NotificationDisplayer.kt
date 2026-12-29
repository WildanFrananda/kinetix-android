package com.kinetix.shop.services.notification

import com.kinetix.shop.models.call.IncomingCallWakeup
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.notification.ForegroundPushNotification

interface NotificationDisplayer {
    fun showForegroundNotification(
        notification: ForegroundPushNotification,
    )

    fun showIncomingCallNotification(
        wakeup: IncomingCallWakeup,
    )

    fun cancelIncomingCallNotification(
        callId: CallId,
    )
}
