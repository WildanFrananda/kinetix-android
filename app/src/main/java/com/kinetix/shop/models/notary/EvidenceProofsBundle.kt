package com.kinetix.shop.models.notary

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

@Immutable
data class EvidenceProofsBundle(
    val reference: String,
    val proofs: ImmutableList<EvidenceProofDocument>,
    val pendingCount: Int,
    val rawBundleBytes: RawProofBytes,
    val suggestedBundleFileName: String,
)
