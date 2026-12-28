package com.kinetix.shop.dto.wallet

import kotlinx.serialization.Serializable

@Serializable
data class TopUpHistoryResponseDto(
    val items: List<TopUpHistoryItemDto> = emptyList(),
    val page: Int = 1,
    val pageSize: Int = 20,
    val totalCount: Long = 0L,
)
