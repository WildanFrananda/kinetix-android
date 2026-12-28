package com.kinetix.shop.services.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        OutboxEntryEntity::class,
        PendingTransactionEntity::class,
        SubmittedReviewEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class KinetixLedgerDatabase : RoomDatabase() {
    abstract fun outboxDao(): OutboxDao

    abstract fun pendingTransactionDao(): PendingTransactionDao

    abstract fun submittedReviewDao(): SubmittedReviewDao
}
