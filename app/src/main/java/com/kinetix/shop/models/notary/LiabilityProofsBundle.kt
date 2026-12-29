package com.kinetix.shop.models.notary

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

@Immutable
data class LiabilityProofsBundle(
    val epoch: String,
    val asOf: String,
    val digest: String,
    val ledger: NotaryLedgerRef,
    val proofs: ImmutableList<LiabilityProofDocument>,
    val rawBundleBytes: RawProofBytes,
    val suggestedBundleFileName: String,
)
