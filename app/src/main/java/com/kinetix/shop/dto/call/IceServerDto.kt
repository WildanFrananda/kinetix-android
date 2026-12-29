package com.kinetix.shop.dto.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class IceServerDto(
    @SerialName("urls")
    val urls: List<String> = emptyList(),
    @SerialName("username")
    val username: String = "",
    @SerialName("credential")
    val credential: String = "",
)
