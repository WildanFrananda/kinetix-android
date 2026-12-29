package com.kinetix.shop.routes

import kotlinx.serialization.Serializable

@Serializable
data class VoiceCallRoute(
    val conversationId: String = "",
    val callId: String = "",
    val counterpartPrincipalId: String = "",
    val orderNumber: String = "",
    val counterpartRole: String = "PARTICIPANT",
    val isIncoming: Boolean = false,
)
