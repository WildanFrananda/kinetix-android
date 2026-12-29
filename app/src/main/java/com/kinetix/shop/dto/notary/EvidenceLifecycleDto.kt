package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EvidenceLifecycleDto(
    @SerialName("orderNumber") val orderNumber: String,
    @SerialName("kind") val kind: Int = 0,
    @SerialName("fromStatus") val fromStatus: Int = 0,
    @SerialName("toStatus") val toStatus: Int = 0,
    @SerialName("returnNumber") val returnNumber: String = "",
    @SerialName("returnStatus") val returnStatus: Int = 0,
    @SerialName("actorKind") val actorKind: Int = 0,
    @SerialName("actorPrincipalId") val actorPrincipalId: String = "",
    @SerialName("buyerPrincipalId") val buyerPrincipalId: String = "",
    @SerialName("merchantPrincipalId") val merchantPrincipalId: String = "",
    @SerialName("occurredAt") val occurredAt: String = "",
)
