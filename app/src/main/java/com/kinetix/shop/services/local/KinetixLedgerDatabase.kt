package com.kinetix.shop.services.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        OutboxEntryEntity::class,
        PendingTransactionEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class KinetixLedgerDatabase : RoomDatabase() {
    abstract fun outboxDao(): OutboxDao

    abstract fun pendingTransactionDao(): PendingTransactionDao
}
