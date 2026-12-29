package com.kinetix.shop.dto.notification

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class VerifyDeviceRequestDto(
    @SerialName("device_token") val deviceToken: String,
    @SerialName("nonce") val nonce: String,
)
