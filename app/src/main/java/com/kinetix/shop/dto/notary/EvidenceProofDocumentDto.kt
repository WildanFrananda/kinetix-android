package com.kinetix.shop.dto.notary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EvidenceProofDocumentDto(
    @SerialName("format") val format: String,
    @SerialName("scheme") val scheme: Int,
    @SerialName("chainId") val chainId: String,
    @SerialName("registry") val registry: String,
    @SerialName("batch") val batch: EvidenceBatchDto,
    @SerialName("record") val record: EvidenceRecordDto,
    @SerialName("salt") val salt: String,
    @SerialName("index") val index: String,
    @SerialName("siblings") val siblings: List<String> = emptyList(),
)
