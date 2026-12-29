package com.kinetix.shop.models.pricing

import kotlinx.collections.immutable.ImmutableList

data class ProductPriceIndication(
    val catalogPrice: String,
    val effectivePrice: String,
    val currency: String,
    val appliedFlashSale: FlashSale?,
    val appliedDiscount: PromotionDiscount?,
    val applicableDiscounts: ImmutableList<PromotionDiscount>,
)
