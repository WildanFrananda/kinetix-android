package com.kinetix.shop.dto.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class GetCallResponseDto(
    @SerialName("call")
    val call: CallRecordDto,
    @SerialName("sdpOffer")
    val sdpOffer: String? = null,
    @SerialName("pendingIceCandidates")
    val pendingIceCandidates: List<IceCandidateDto> = emptyList(),
    @SerialName("ringExpiresAtMs")
    val ringExpiresAtMs: JsonPrimitive? = null,
)
