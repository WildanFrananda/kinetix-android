package com.kinetix.shop.services.notification

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.kinetix.shop.core.concurrency.ApplicationScope
import com.kinetix.shop.core.config.AppConfigCheckResult
import com.kinetix.shop.core.config.AppConfigValid
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.notification.ForegroundPushNotification
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

@AndroidEntryPoint
class KinetixFirebaseMessagingService : FirebaseMessagingService() {
    @Inject
    lateinit var configCheckResult: AppConfigCheckResult

    @Inject
    lateinit var pushMessageHandler: Lazy<PushMessageHandler>

    @Inject
    lateinit var pushDeviceCoordinator: Lazy<PushDeviceCoordinator>

    @Inject
    lateinit var notificationDisplayer: Lazy<NotificationDisplayer>

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(
        token: String,
    ) {
        if (configCheckResult !is AppConfigValid) {
            return
        }
        pushMessageHandler.get().onNewDeviceToken(token)
        applicationScope.launch {
            pushDeviceCoordinator.get().onTokenRotated(token)
        }
    }

    override fun onMessageReceived(
        message: RemoteMessage,
    ) {
        super.onMessageReceived(message)
        if (configCheckResult !is AppConfigValid) {
            return
        }

        val data = message.data
        if (data.isNotEmpty()) {
            pushMessageHandler.get().onDataMessageReceived(data)
            val kind = data[DefaultPushMessageHandler.KEY_KIND].orEmpty().trim()
            if (kind == DefaultPushMessageHandler.KIND_DEVICE_VERIFICATION) {
                val nonce = data[DefaultPushMessageHandler.KEY_NONCE].orEmpty().trim()
                val expiresAt = data[DefaultPushMessageHandler.KEY_EXPIRES_AT].orEmpty().trim()
                if (nonce.isNotEmpty() && expiresAt.isNotEmpty()) {
                    runBlocking {
                        withTimeoutOrNull(NetworkPolicy.NOTIFICATION_CHALLENGE_TIMEOUT_MILLIS.milliseconds) {
                            pushDeviceCoordinator.get().handleVerificationChallenge(
                                nonce = nonce,
                                expiresAtIso = expiresAt,
                            )
                        }
                    }
                }
                return
            }
            if (kind == DefaultPushMessageHandler.KIND_CALL_INCOMING) {
                val wakeup = DefaultPushMessageHandler.parseIncomingCallWakeup(data)
                if (wakeup != null) {
                    notificationDisplayer.get().showIncomingCallNotification(wakeup)
                }
                return
            }
            if (kind == DefaultPushMessageHandler.KIND_CALL_CANCELLED) {
                val callId = data[DefaultPushMessageHandler.KEY_CALL_ID].orEmpty().trim()
                if (callId.isNotEmpty()) {
                    notificationDisplayer.get().cancelIncomingCallNotification(CallId(callId))
                }
                return
            }
        }

        val visible = message.notification
        if (visible != null) {
            val title = visible.title?.trim().orEmpty()
            val body = visible.body?.trim().orEmpty()
            if (title.isNotEmpty() || body.isNotEmpty()) {
                notificationDisplayer.get().showForegroundNotification(
                    ForegroundPushNotification(
                        title = title,
                        body = body,
                        orderId = data[DefaultPushMessageHandler.KEY_ORDER_ID]?.trim()?.takeIf { it.isNotEmpty() },
                        orderNumber = data[KEY_ORDER_NUMBER]?.trim()?.takeIf { it.isNotEmpty() },
                        awbNumber = data[KEY_AWB_NUMBER]?.trim()?.takeIf { it.isNotEmpty() },
                        returnNumber = data[KEY_RETURN_NUMBER]?.trim()?.takeIf { it.isNotEmpty() },
                        template = data[DefaultPushMessageHandler.KEY_TEMPLATE]?.trim()?.takeIf { it.isNotEmpty() },
                    )
                )
            }
        }
    }

    companion object {
        const val KEY_ORDER_NUMBER = "order_number"
        const val KEY_AWB_NUMBER = "awb_number"
        const val KEY_RETURN_NUMBER = "return_number"
    }
}
