package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class LiabilityProofsEnvelopeDto(
    @SerialName("epoch") val epoch: String,
    @SerialName("asOf") val asOf: String,
    @SerialName("digest") val digest: String,
    @SerialName("ledger") val ledger: NotaryLedgerDto,
    @SerialName("proofs") val proofs: List<JsonElement> = emptyList(),
)
