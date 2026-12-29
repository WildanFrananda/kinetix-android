package com.kinetix.shop.models.notary

import androidx.compose.runtime.Immutable

@Immutable
data class LiabilityProofDocument(
    val format: String,
    val scheme: Int,
    val epoch: String,
    val chainId: String,
    val ledgerAddress: String,
    val commitment: String,
    val amountMinor: String,
    val leafIndex: String,
    val siblingCount: Int,
    val accountKind: NotaryAccountKind,
    val accountHolder: String?,
    val hasCourtStatement: Boolean,
    val suggestedFileName: String,
    val rawBytes: RawProofBytes,
)
