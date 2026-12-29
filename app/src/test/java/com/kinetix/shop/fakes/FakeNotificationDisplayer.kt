package com.kinetix.shop.fakes

import com.kinetix.shop.models.call.IncomingCallWakeup
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.notification.ForegroundPushNotification
import com.kinetix.shop.services.notification.NotificationDisplayer

class FakeNotificationDisplayer : NotificationDisplayer {
    val shownNotifications = mutableListOf<ForegroundPushNotification>()
    val shownIncomingCalls = mutableListOf<IncomingCallWakeup>()
    val cancelledCallIds = mutableListOf<CallId>()

    override fun showForegroundNotification(
        notification: ForegroundPushNotification,
    ) {
        shownNotifications.add(notification)
    }

    override fun showIncomingCallNotification(
        wakeup: IncomingCallWakeup,
    ) {
        shownIncomingCalls.add(wakeup)
    }

    override fun cancelIncomingCallNotification(
        callId: CallId,
    ) {
        cancelledCallIds.add(callId)
    }
}
