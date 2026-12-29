package com.kinetix.shop.models.notary

import androidx.compose.runtime.Immutable

@Immutable
data class NotaryLedgerRef(
    val chainId: String,
    val address: String,
)
