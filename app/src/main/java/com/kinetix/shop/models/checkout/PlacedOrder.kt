package com.kinetix.shop.models.checkout

import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import java.math.BigDecimal
import kotlinx.collections.immutable.ImmutableList

data class PlacedOrder(
    val id: OrderId,
    val orderNumber: OrderNumber,
    val customerPrincipalId: PrincipalId,
    val merchantPrincipalId: PrincipalId,
    val driverPrincipalId: PrincipalId?,
    val status: OrderStatus,
    val subtotal: BigDecimal,
    val discountAmount: BigDecimal,
    val appliedVoucher: String?,
    val finalTotal: BigDecimal,
    val shippingAddress: String,
    val shippingServiceTier: String,
    val baseShippingFee: BigDecimal,
    val shippingDiscount: BigDecimal,
    val finalShippingFee: BigDecimal,
    val distanceKm: Double,
    val shippingQuoteBasis: String,
    val createdAt: String,
    val items: ImmutableList<OrderItem>,
)
