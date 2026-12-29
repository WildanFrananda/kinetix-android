package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EvidenceBatchDto(
    @SerialName("stream") val stream: String,
    @SerialName("number") val number: String,
    @SerialName("previousDigest") val previousDigest: String,
    @SerialName("root") val root: String,
    @SerialName("leafCount") val leafCount: String,
    @SerialName("throughTransaction") val throughTransaction: String,
    @SerialName("throughSequence") val throughSequence: String,
    @SerialName("closedAt") val closedAt: String,
    @SerialName("digest") val digest: String,
)
