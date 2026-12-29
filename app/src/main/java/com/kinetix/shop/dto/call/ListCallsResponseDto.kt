package com.kinetix.shop.dto.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ListCallsResponseDto(
    @SerialName("calls")
    val calls: List<CallRecordDto> = emptyList(),
    @SerialName("nextBefore")
    val nextBefore: String? = null,
)
