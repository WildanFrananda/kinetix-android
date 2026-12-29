package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LiabilityProofSiblingDto(
    @SerialName("hash") val hash: String,
    @SerialName("sum") val sum: String,
)
