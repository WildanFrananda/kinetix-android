package com.kinetix.shop.dto.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class IceServerConfigDto(
    @SerialName("iceServers")
    val iceServers: List<IceServerDto> = emptyList(),
    @SerialName("transportPolicy")
    val transportPolicy: String = "ICE_TRANSPORT_POLICY_RELAY",
    @SerialName("expiresAtMs")
    val expiresAtMs: JsonPrimitive? = null,
    @SerialName("ttlSeconds")
    val ttlSeconds: Int = 900,
)
