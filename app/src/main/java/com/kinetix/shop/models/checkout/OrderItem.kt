package com.kinetix.shop.models.checkout

import com.kinetix.shop.models.ids.ProductSku
import java.math.BigDecimal

data class OrderItem(
    val id: String,
    val productId: ProductSku,
    val productTitle: String,
    val unitPrice: BigDecimal,
    val quantity: Int,
    val lineSubtotal: BigDecimal,
    val imageUrl: String? = null,
    val merchantStoreName: String? = null,
)
