package com.kinetix.shop.models.wallet

import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.collections.immutable.ImmutableList

data class TopUpMethodPolicy(
    val method: TopUpPaymentMethod,
    val minimumAmount: BigDecimal,
    val adminFeeType: TopUpAdminFeeType,
    val adminFeeAmount: BigDecimal,
    val adminFeeBps: Int,
    val expiryMinutes: Int,
    val supportedBanks: ImmutableList<VirtualAccountBank>,
) {
    fun estimateAdminFee(
        amountRupiah: BigDecimal,
    ): BigDecimal? {
        if (amountRupiah.signum() <= 0) {
            return null
        }
        return when (adminFeeType) {
            TopUpAdminFeeType.FLAT -> adminFeeAmount
            TopUpAdminFeeType.PERCENTAGE_BPS_CEIL -> {
                if (adminFeeBps <= 0) {
                    BigDecimal.ZERO
                } else {
                    amountRupiah
                        .multiply(BigDecimal.valueOf(adminFeeBps.toLong()))
                        .divide(BPS_DENOMINATOR, 0, RoundingMode.CEILING)
                }
            }

            TopUpAdminFeeType.UNKNOWN -> null
        }
    }

    companion object {
        private val BPS_DENOMINATOR = BigDecimal("10000")
    }
}
