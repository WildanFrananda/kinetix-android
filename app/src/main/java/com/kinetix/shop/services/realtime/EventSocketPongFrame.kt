package com.kinetix.shop.services.realtime

data class EventSocketPongFrame(
    val requestId: String?,
) : EventSocketParsedFrame
