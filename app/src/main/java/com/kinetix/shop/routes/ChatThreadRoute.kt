package com.kinetix.shop.routes

import kotlinx.serialization.Serializable

@Serializable
data class ChatThreadRoute(
    val conversationId: String = "",
    val counterpartPrincipalId: String = "",
    val orderNumber: String? = null,
    val counterpartRole: String = "PARTICIPANT",
    val counterpartOnline: Boolean = false,
)
