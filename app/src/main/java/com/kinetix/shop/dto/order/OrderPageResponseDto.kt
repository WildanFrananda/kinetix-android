package com.kinetix.shop.dto.order

import com.kinetix.shop.dto.checkout.OrderResponseDto
import kotlinx.serialization.Serializable

@Serializable
data class OrderPageResponseDto(
    val items: List<OrderResponseDto> = emptyList(),
    val page: Int,
    val pageSize: Int,
    val totalCount: Int,
)
