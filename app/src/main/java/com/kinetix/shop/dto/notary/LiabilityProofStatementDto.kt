package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LiabilityProofStatementDto(
    @SerialName("court") val court: String,
    @SerialName("signature") val signature: String,
)
