package com.kinetix.shop.dto.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MintIceServersResponseDto(
    @SerialName("ice")
    val ice: IceServerConfigDto,
)
