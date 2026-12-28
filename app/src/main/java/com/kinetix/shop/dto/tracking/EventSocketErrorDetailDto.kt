package com.kinetix.shop.dto.tracking

import kotlinx.serialization.Serializable

@Serializable
data class EventSocketErrorDetailDto(
    val code: String,
    val reason: String? = null,
    val message: String? = null,
    val retryable: Boolean = false,
)
