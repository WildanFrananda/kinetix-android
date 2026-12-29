package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EvidenceDeliveryDto(
    @SerialName("orderNumber") val orderNumber: String,
    @SerialName("driverPrincipalId") val driverPrincipalId: String = "",
    @SerialName("photoSha256") val photoSha256: String = "",
    @SerialName("signatureSha256") val signatureSha256: String? = null,
    @SerialName("deliveredAt") val deliveredAt: String = "",
)
