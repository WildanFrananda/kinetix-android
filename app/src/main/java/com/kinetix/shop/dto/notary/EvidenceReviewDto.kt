package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EvidenceReviewDto(
    @SerialName("reviewId") val reviewId: String,
    @SerialName("kind") val kind: Int = 0,
    @SerialName("orderId") val orderId: String = "",
    @SerialName("subjectId") val subjectId: String = "",
    @SerialName("authorPrincipalId") val authorPrincipalId: String = "",
    @SerialName("merchantPrincipalId") val merchantPrincipalId: String = "",
    @SerialName("rating") val rating: Int = 0,
    @SerialName("commentSha256") val commentSha256: String? = null,
    @SerialName("createdAt") val createdAt: String = "",
)
