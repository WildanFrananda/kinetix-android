package com.kinetix.shop.dto.notification

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RegisterDeviceRequestDto(
    @SerialName("device_token") val deviceToken: String,
    @SerialName("platform") val platform: String = "ANDROID",
)
