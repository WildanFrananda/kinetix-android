package com.kinetix.shop.models.call

import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId

data class IncomingCallWakeup(
    val kind: String,
    val callId: CallId,
    val conversationId: ConversationId,
    val orderNumber: OrderNumber,
    val callerPrincipalId: PrincipalId,
    val expiresAtEpochMillis: Long,
)
