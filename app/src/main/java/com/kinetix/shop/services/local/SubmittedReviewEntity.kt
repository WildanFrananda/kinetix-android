package com.kinetix.shop.services.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "submitted_reviews",
    indices = [
        Index(value = ["principalId", "orderId"]),
        Index(value = ["reviewId"]),
    ],
)
data class SubmittedReviewEntity(
    @PrimaryKey
    val targetKey: String,
    val principalId: String,
    val orderId: String,
    val targetType: String,
    val productSku: String?,
    val reviewId: String?,
    val rating: Int,
    val comment: String?,
    val syncStatus: String,
    val lastErrorCode: String?,
    val createdAtEpochSeconds: Long,
    val updatedAtEpochSeconds: Long,
)
