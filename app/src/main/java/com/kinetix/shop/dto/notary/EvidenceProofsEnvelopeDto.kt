package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class EvidenceProofsEnvelopeDto(
    @SerialName("proofs") val proofs: List<JsonElement> = emptyList(),
    @SerialName("pending") val pending: Int = 0,
)
