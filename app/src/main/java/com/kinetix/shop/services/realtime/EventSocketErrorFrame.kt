package com.kinetix.shop.services.realtime

data class EventSocketErrorFrame(
    val requestId: String?,
    val code: String,
    val reason: String?,
    val retryable: Boolean,
) : EventSocketParsedFrame
