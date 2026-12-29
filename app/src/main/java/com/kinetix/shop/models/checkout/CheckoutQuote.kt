package com.kinetix.shop.models.checkout

import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.VoucherCode
import java.math.BigDecimal
import kotlinx.collections.immutable.ImmutableList

data class CheckoutQuote(
    val merchantPrincipalId: PrincipalId?,
    val merchantStoreName: String?,
    val subtotal: BigDecimal,
    val discountAmount: BigDecimal,
    val appliedVoucher: VoucherCode?,
    val selectedServiceTier: ShippingServiceTier?,
    val baseShippingFee: BigDecimal,
    val shippingDiscount: BigDecimal,
    val finalShippingFee: BigDecimal,
    val finalTotal: BigDecimal,
    val distanceKm: Double,
    val parcelWeightGrams: Int,
    val tiers: ImmutableList<ShippingTierQuote>,
)
