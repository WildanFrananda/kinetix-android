package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NotaryLedgerDto(
    @SerialName("chainId") val chainId: String,
    @SerialName("address") val address: String,
)
