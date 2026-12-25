package com.kinetix.shop.models.wallet

import com.kinetix.shop.models.ids.PrincipalId
import java.math.BigDecimal

data class CustomerWallet(
    val id: Long?,
    val ownerPrincipalId: PrincipalId,
    val exists: Boolean,
    val availableBalance: BigDecimal,
    val heldOrPendingBalance: BigDecimal,
    val currency: String,
)
