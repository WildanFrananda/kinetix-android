package com.kinetix.shop.models.call

import com.kinetix.shop.models.chat.ChatCommandStatus

data class VoiceCallCommandReply(
    val correlationId: String,
    val status: ChatCommandStatus,
    val call: VoiceCallRecord?,
    val errorCode: String?,
    val duplicate: Boolean,
    val iceConfig: VoiceCallIceConfig?,
)
