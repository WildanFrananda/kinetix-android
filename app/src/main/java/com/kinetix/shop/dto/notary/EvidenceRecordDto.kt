package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EvidenceRecordDto(
    @SerialName("transaction") val transaction: String,
    @SerialName("sequence") val sequence: String,
    @SerialName("lifecycle") val lifecycle: EvidenceLifecycleDto? = null,
    @SerialName("delivery") val delivery: EvidenceDeliveryDto? = null,
    @SerialName("review") val review: EvidenceReviewDto? = null,
)
