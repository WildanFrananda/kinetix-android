package com.kinetix.shop.dto.review

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CreatedDriverRatingResponseDto(
    val id: String,
    @SerialName("driver_principal_id")
    val driverPrincipalId: String,
    val rating: Int,
    val comment: String? = null,
    @SerialName("created_at")
    val createdAt: String,
    @SerialName("updated_at")
    val updatedAt: String? = null,
)
