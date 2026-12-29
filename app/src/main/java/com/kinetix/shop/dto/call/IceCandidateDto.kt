package com.kinetix.shop.dto.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class IceCandidateDto(
    @SerialName("candidate")
    val candidate: String,
    @SerialName("sdpMid")
    val sdpMid: String = "",
    @SerialName("sdpMlineIndex")
    val sdpMlineIndex: Int = 0,
)
