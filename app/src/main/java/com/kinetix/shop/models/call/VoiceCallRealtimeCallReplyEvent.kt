package com.kinetix.shop.models.call

import com.kinetix.shop.models.chat.ChatRealtimeEvent

data class VoiceCallRealtimeCallReplyEvent(
    val reply: VoiceCallCommandReply,
) : ChatRealtimeEvent
