package com.kinetix.shop.services.realtime

data class EventSocketUnknownFrame(
    val event: String,
) : EventSocketParsedFrame
