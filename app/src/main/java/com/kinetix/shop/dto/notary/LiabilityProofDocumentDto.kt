package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LiabilityProofDocumentDto(
    @SerialName("format") val format: String,
    @SerialName("scheme") val scheme: Int,
    @SerialName("chainId") val chainId: String,
    @SerialName("ledger") val ledger: String,
    @SerialName("epoch") val epoch: String,
    @SerialName("commitment") val commitment: String,
    @SerialName("amount") val amount: String,
    @SerialName("index") val index: String,
    @SerialName("siblings") val siblings: List<LiabilityProofSiblingDto> = emptyList(),
    @SerialName("account") val account: LiabilityProofAccountDto? = null,
    @SerialName("statement") val statement: LiabilityProofStatementDto? = null,
)
