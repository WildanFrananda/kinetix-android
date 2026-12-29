package com.kinetix.shop.repositories.order

import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.dto.checkout.OrderResponseDto
import com.kinetix.shop.models.checkout.OrderItem
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import java.math.BigDecimal
import kotlinx.collections.immutable.toImmutableList

object OrderMapper {
    fun toPlacedOrder(
        dto: OrderResponseDto,
    ): Result<PlacedOrder> {
        val subtotal = parseDecimal(dto.subtotal.content) ?: return Err(UnreadableAnswerFailure())
        val discountAmount = parseDecimal(dto.discountAmount.content) ?: return Err(UnreadableAnswerFailure())
        val finalTotal = parseDecimal(dto.finalTotal.content) ?: return Err(UnreadableAnswerFailure())
        val baseShippingFee = parseDecimal(dto.baseShippingFee.content) ?: return Err(UnreadableAnswerFailure())
        val shippingDiscount = parseDecimal(dto.shippingDiscount.content) ?: return Err(UnreadableAnswerFailure())
        val finalShippingFee = parseDecimal(dto.finalShippingFee.content) ?: return Err(UnreadableAnswerFailure())

        val mappedItems = mutableListOf<OrderItem>()
        for (itemDto in dto.items) {
            val unitPrice = parseDecimal(itemDto.unitPrice.content) ?: return Err(UnreadableAnswerFailure())
            val lineSubtotal = parseDecimal(itemDto.lineSubtotal.content) ?: return Err(UnreadableAnswerFailure())
            mappedItems.add(
                OrderItem(
                    id = itemDto.id,
                    productId = ProductSku(itemDto.productId),
                    productTitle = itemDto.productTitle,
                    unitPrice = unitPrice,
                    quantity = itemDto.quantity,
                    lineSubtotal = lineSubtotal,
                    imageUrl = itemDto.imageUrl?.trim()?.takeIf { it.isNotEmpty() },
                    merchantStoreName = itemDto.merchantStoreName?.trim()?.takeIf { it.isNotEmpty() },
                )
            )
        }

        return Ok(
            PlacedOrder(
                id = OrderId(dto.id),
                orderNumber = OrderNumber(dto.orderNumber),
                customerPrincipalId = PrincipalId(dto.customerPrincipalId),
                merchantPrincipalId = PrincipalId(dto.merchantPrincipalId),
                driverPrincipalId = dto.driverPrincipalId?.takeIf { it.isNotBlank() }?.let { PrincipalId(it) },
                status = OrderStatus.fromWire(dto.status),
                subtotal = subtotal,
                discountAmount = discountAmount,
                appliedVoucher = dto.appliedVoucher?.takeIf { it.isNotBlank() },
                finalTotal = finalTotal,
                shippingAddress = dto.shippingAddress,
                shippingServiceTier = dto.shippingServiceTier,
                baseShippingFee = baseShippingFee,
                shippingDiscount = shippingDiscount,
                finalShippingFee = finalShippingFee,
                distanceKm = dto.distanceKm,
                shippingQuoteBasis = dto.shippingQuoteBasis,
                createdAt = dto.createdAt,
                items = mappedItems.toImmutableList(),
            )
        )
    }

    private fun parseDecimal(
        raw: String,
    ): BigDecimal? {
        return try {
            BigDecimal(raw.trim())
        } catch (_: NumberFormatException) {
            null
        }
    }
}
