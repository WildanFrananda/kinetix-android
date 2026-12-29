package com.kinetix.shop.models.wallet

import com.kinetix.shop.models.ids.TopUpReference
import java.math.BigDecimal
import kotlinx.collections.immutable.ImmutableMap

data class TopUpPolicy(
    val currency: String,
    val maximumAmount: BigDecimal,
    val maximumWalletBalance: BigDecimal,
    val maximumPendingCount: Int,
    val activePendingCount: Long,
    val activePendingReferenceNumber: TopUpReference?,
    val methods: ImmutableMap<TopUpPaymentMethod, TopUpMethodPolicy>,
) {
    val isPendingSlotFull: Boolean
        get() = maximumPendingCount > 0 && activePendingCount >= maximumPendingCount.toLong()

    fun methodPolicy(
        method: TopUpPaymentMethod,
    ): TopUpMethodPolicy? {
        return methods[method]
    }
}
