package com.kinetix.shop.state.notary

import androidx.compose.runtime.Immutable
import com.kinetix.shop.models.notary.RawProofBytes

@Immutable
data class NotaryPendingExport(
    val suggestedFileName: String,
    val rawBytes: RawProofBytes,
)
