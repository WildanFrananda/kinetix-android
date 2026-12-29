package com.kinetix.shop.models.chat

import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.PrincipalId

data class ChatTimelineItem(
    val localKey: String,
    val serverMessageId: MessageId?,
    val clientMsgId: String,
    val sender: PrincipalId,
    val isFromCurrentUser: Boolean,
    val body: String,
    val sentAtEpochMillis: Long,
    val outgoingStatus: ChatOutgoingStatus?,
    val failureCode: String? = null,
)
