package com.kinetix.shop.services.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PendingTransactionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(
        entity: PendingTransactionEntity,
    )

    @Query("SELECT * FROM pending_transactions WHERE idempotencyKey = :idempotencyKey LIMIT 1")
    suspend fun findByKey(
        idempotencyKey: String,
    ): PendingTransactionEntity?

    @Query(
        "SELECT * FROM pending_transactions " +
            "WHERE principalId = :principalId AND operationType = :operationType " +
            "ORDER BY createdAtEpochSeconds DESC"
    )
    suspend fun listByPrincipalAndOperation(
        principalId: String,
        operationType: String,
    ): List<PendingTransactionEntity>

    @Query(
        "SELECT * FROM pending_transactions " +
            "WHERE principalId = :principalId AND operationType = :operationType AND state != :concludedState " +
            "ORDER BY createdAtEpochSeconds DESC"
    )
    suspend fun listActiveByPrincipalAndOperation(
        principalId: String,
        operationType: String,
        concludedState: String,
    ): List<PendingTransactionEntity>

    @Query(
        "UPDATE pending_transactions " +
            "SET state = :state, referenceNumber = :referenceNumber, " +
            "lastKnownStatus = :lastKnownStatus, updatedAtEpochSeconds = :updatedAtEpochSeconds " +
            "WHERE idempotencyKey = :idempotencyKey"
    )
    suspend fun updateState(
        idempotencyKey: String,
        state: String,
        referenceNumber: String?,
        lastKnownStatus: String?,
        updatedAtEpochSeconds: Long,
    )

    @Query("DELETE FROM pending_transactions WHERE idempotencyKey = :idempotencyKey")
    suspend fun deleteByKey(
        idempotencyKey: String,
    )
}
