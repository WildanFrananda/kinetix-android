package com.kinetix.shop.dto.notification

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ForgetDeviceRequestDto(
    @SerialName("device_token") val deviceToken: String,
)
