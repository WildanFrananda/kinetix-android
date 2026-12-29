package com.kinetix.shop.dto.notification

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RegisterDeviceResponseDto(
    @SerialName("registered") val registered: Boolean,
    @SerialName("already_registered") val alreadyRegistered: Boolean? = null,
    @SerialName("state") val state: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
)
