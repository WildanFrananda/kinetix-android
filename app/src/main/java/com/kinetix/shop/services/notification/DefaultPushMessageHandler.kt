package com.kinetix.shop.services.notification

import com.kinetix.shop.models.call.IncomingCallWakeup
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.notification.DeviceVerificationChallenge
import com.kinetix.shop.services.telemetry.AnalyticsTracker
import com.kinetix.shop.services.telemetry.CrashReporter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class DefaultPushMessageHandler @Inject constructor(
    private val fcmTokenStore: FcmTokenStore,
    private val crashReporter: CrashReporter,
    private val analyticsTracker: AnalyticsTracker,
) : PushMessageHandler {
    private val mutableVerificationChallenge = MutableStateFlow<DeviceVerificationChallenge?>(null)
    override val latestVerificationChallenge: StateFlow<DeviceVerificationChallenge?> =
        mutableVerificationChallenge.asStateFlow()

    private val mutablePendingDeepLinkOrderId = MutableStateFlow<OrderId?>(null)
    override val pendingDeepLinkOrderId: StateFlow<OrderId?> =
        mutablePendingDeepLinkOrderId.asStateFlow()

    private val mutablePendingIncomingCall = MutableStateFlow<IncomingCallWakeup?>(null)
    override val pendingIncomingCall: StateFlow<IncomingCallWakeup?> =
        mutablePendingIncomingCall.asStateFlow()

    override fun onNewDeviceToken(
        token: String,
    ) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            return
        }
        fcmTokenStore.saveToken(trimmed)
        crashReporter.recordBreadcrumb(
            category = "fcm",
            message = "Updated FCM registration token",
        )
        analyticsTracker.logEvent(
            name = "fcm_token_refreshed",
        )
    }

    override fun onDataMessageReceived(
        data: Map<String, String>,
    ) {
        val messageKind = data[KEY_KIND].orEmpty()
            .ifEmpty { data[KEY_TYPE].orEmpty() }
            .ifEmpty { data[KEY_TEMPLATE].orEmpty() }
        if (messageKind == KIND_DEVICE_VERIFICATION) {
            val nonce = data[KEY_NONCE].orEmpty().trim()
            val expiresAt = data[KEY_EXPIRES_AT].orEmpty().trim()
            if (nonce.isNotEmpty() && expiresAt.isNotEmpty()) {
                mutableVerificationChallenge.value = DeviceVerificationChallenge(
                    nonce = nonce,
                    expiresAt = expiresAt,
                )
                crashReporter.recordBreadcrumb(
                    category = "fcm",
                    message = "Received DEVICE_VERIFICATION challenge expires_at=$expiresAt",
                )
            }
            return
        }

        if (messageKind == KIND_CALL_INCOMING) {
            val wakeup = parseIncomingCallWakeup(data)
            if (wakeup != null) {
                mutablePendingIncomingCall.value = wakeup
                crashReporter.recordBreadcrumb(
                    category = "fcm",
                    message = "Received CALL_INCOMING wakeup",
                )
            }
            return
        }

        if (messageKind == KIND_CALL_CANCELLED) {
            val cancelledCallId = data[KEY_CALL_ID].orEmpty().trim()
            val current = mutablePendingIncomingCall.value
            if (cancelledCallId.isNotEmpty() && current?.callId?.value == cancelledCallId) {
                mutablePendingIncomingCall.value = null
            }
            return
        }

        if (messageKind.isNotEmpty()) {
            analyticsTracker.logEvent(
                name = "push_message_received",
                params = mapOf(KEY_KIND to messageKind),
            )
        }
    }

    override fun clearVerificationChallenge() {
        mutableVerificationChallenge.value = null
    }

    override fun onNotificationOrderDeepLink(
        rawOrderId: String?,
    ) {
        val trimmed = rawOrderId?.trim().orEmpty()
        if (trimmed.isEmpty() || !UUID_REGEX.matches(trimmed)) {
            return
        }
        mutablePendingDeepLinkOrderId.value = OrderId(trimmed.lowercase())
    }

    override fun consumePendingDeepLinkOrderId() {
        mutablePendingDeepLinkOrderId.value = null
    }

    override fun onIncomingCallDeepLink(
        wakeup: IncomingCallWakeup?,
    ) {
        if (wakeup != null) {
            mutablePendingIncomingCall.value = wakeup
        }
    }

    override fun consumePendingIncomingCall() {
        mutablePendingIncomingCall.value = null
    }

    companion object {
        const val KEY_KIND = "kind"
        const val KEY_TYPE = "type"
        const val KEY_TEMPLATE = "template"
        const val KEY_ORDER_ID = "order_id"
        const val KIND_DEVICE_VERIFICATION = "DEVICE_VERIFICATION"
        const val KIND_CALL_INCOMING = "CALL_INCOMING"
        const val KIND_CALL_CANCELLED = "CALL_CANCELLED"
        const val KEY_NONCE = "nonce"
        const val KEY_EXPIRES_AT = "expires_at"
        const val KEY_CALL_ID = "call_id"
        const val KEY_CONVERSATION_ID = "conversation_id"
        const val KEY_ORDER_NUMBER = "order_number"
        const val KEY_CALLER_PRINCIPAL_ID = "caller_principal_id"
        const val KEY_EXPIRES_AT_MS = "expires_at_ms"

        fun parseIncomingCallWakeup(
            data: Map<String, String>,
        ): IncomingCallWakeup? {
            val kind = data[KEY_KIND].orEmpty().trim().ifEmpty { KIND_CALL_INCOMING }
            val callId = data[KEY_CALL_ID].orEmpty().trim()
            val conversationId = data[KEY_CONVERSATION_ID].orEmpty().trim()
            val orderNumber = data[KEY_ORDER_NUMBER].orEmpty().trim()
            val callerPrincipalId = data[KEY_CALLER_PRINCIPAL_ID].orEmpty().trim()
            val expiresAtMs = data[KEY_EXPIRES_AT_MS]?.trim()?.toLongOrNull() ?: 0L
            if (callId.isEmpty() || conversationId.isEmpty() || callerPrincipalId.isEmpty()) {
                return null
            }
            return IncomingCallWakeup(
                kind = kind,
                callId = CallId(callId),
                conversationId = ConversationId(conversationId),
                orderNumber = OrderNumber(orderNumber),
                callerPrincipalId = PrincipalId(callerPrincipalId),
                expiresAtEpochMillis = expiresAtMs,
            )
        }

        private val UUID_REGEX = Regex(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
        )
    }
}
