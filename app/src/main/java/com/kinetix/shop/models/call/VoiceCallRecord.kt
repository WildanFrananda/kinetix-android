package com.kinetix.shop.models.call

import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId

data class VoiceCallRecord(
    val id: CallId,
    val conversationId: ConversationId,
    val orderNumber: OrderNumber,
    val caller: PrincipalId,
    val callee: PrincipalId,
    val state: VoiceCallState,
    val endReason: VoiceCallEndReason,
    val startedAtEpochMillis: Long,
    val answeredAtEpochMillis: Long?,
    val endedAtEpochMillis: Long?,
    val durationSeconds: Int,
    val clientCallId: String,
)
