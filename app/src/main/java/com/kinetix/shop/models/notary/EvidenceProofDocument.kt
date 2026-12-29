package com.kinetix.shop.models.notary

import androidx.compose.runtime.Immutable

@Immutable
data class EvidenceProofDocument(
    val format: String,
    val scheme: Int,
    val chainId: String,
    val registryAddress: String,
    val stream: NotaryEvidenceStream,
    val batchNumber: String,
    val batchDigest: String,
    val batchClosedAtEpochSeconds: String,
    val leafIndex: String,
    val siblingCount: Int,
    val transactionId: String,
    val sequence: String,
    val orderNumber: String?,
    val reviewId: String?,
    val rating: Int?,
    val occurredAtIso: String?,
    val suggestedFileName: String,
    val rawBytes: RawProofBytes,
)
