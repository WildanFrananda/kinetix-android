package com.kinetix.shop.services.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SubmittedReviewDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(
        entity: SubmittedReviewEntity,
    )

    @Query("SELECT * FROM submitted_reviews WHERE targetKey = :targetKey LIMIT 1")
    suspend fun findByTargetKey(
        targetKey: String,
    ): SubmittedReviewEntity?

    @Query(
        "SELECT * FROM submitted_reviews " +
            "WHERE principalId = :principalId AND orderId = :orderId " +
            "ORDER BY createdAtEpochSeconds ASC"
    )
    suspend fun listByPrincipalAndOrder(
        principalId: String,
        orderId: String,
    ): List<SubmittedReviewEntity>

    @Query(
        "SELECT * FROM submitted_reviews " +
            "WHERE principalId = :principalId AND syncStatus = :confirmedStatus AND reviewId IS NOT NULL " +
            "ORDER BY updatedAtEpochSeconds DESC"
    )
    suspend fun listConfirmedByPrincipal(
        principalId: String,
        confirmedStatus: String,
    ): List<SubmittedReviewEntity>

    @Query(
        "UPDATE submitted_reviews " +
            "SET syncStatus = :syncStatus, lastErrorCode = :lastErrorCode, updatedAtEpochSeconds = :updatedAtEpochSeconds " +
            "WHERE targetKey = :targetKey"
    )
    suspend fun updateFailureState(
        targetKey: String,
        syncStatus: String,
        lastErrorCode: String?,
        updatedAtEpochSeconds: Long,
    )
}
