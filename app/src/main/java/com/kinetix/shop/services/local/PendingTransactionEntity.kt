package com.kinetix.shop.services.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pending_transactions",
    indices = [
        Index(value = ["principalId", "operationType", "state"]),
        Index(value = ["referenceNumber"]),
    ],
)
data class PendingTransactionEntity(
    @PrimaryKey
    val idempotencyKey: String,
    val principalId: String,
    val operationType: String,
    val requestBodyJson: String,
    val state: String,
    val referenceNumber: String?,
    val lastKnownStatus: String?,
    val createdAtEpochSeconds: Long,
    val updatedAtEpochSeconds: Long,
)
