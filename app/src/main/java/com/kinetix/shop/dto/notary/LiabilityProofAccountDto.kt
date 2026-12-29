package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LiabilityProofAccountDto(
    @SerialName("holder") val holder: String,
    @SerialName("kind") val kind: String,
    @SerialName("salt") val salt: String,
    @SerialName("secret") val secret: String? = null,
)
