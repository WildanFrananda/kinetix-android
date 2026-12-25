package com.kinetix.shop.services.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object LedgerDatabaseMigration1To2 : Migration(1, 2) {
    const val CREATE_PENDING_TRANSACTIONS_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS `pending_transactions` (" +
            "`idempotencyKey` TEXT NOT NULL, " +
            "`principalId` TEXT NOT NULL, " +
            "`operationType` TEXT NOT NULL, " +
            "`requestBodyJson` TEXT NOT NULL, " +
            "`state` TEXT NOT NULL, " +
            "`referenceNumber` TEXT, " +
            "`lastKnownStatus` TEXT, " +
            "`createdAtEpochSeconds` INTEGER NOT NULL, " +
            "`updatedAtEpochSeconds` INTEGER NOT NULL, " +
            "PRIMARY KEY(`idempotencyKey`))"

    const val CREATE_PRINCIPAL_OPERATION_STATE_INDEX_SQL =
        "CREATE INDEX IF NOT EXISTS `index_pending_transactions_principalId_operationType_state` " +
            "ON `pending_transactions` (`principalId`, `operationType`, `state`)"

    const val CREATE_REFERENCE_NUMBER_INDEX_SQL =
        "CREATE INDEX IF NOT EXISTS `index_pending_transactions_referenceNumber` " +
            "ON `pending_transactions` (`referenceNumber`)"

    override fun migrate(
        db: SupportSQLiteDatabase,
    ) {
        db.execSQL(CREATE_PENDING_TRANSACTIONS_TABLE_SQL)
        db.execSQL(CREATE_PRINCIPAL_OPERATION_STATE_INDEX_SQL)
        db.execSQL(CREATE_REFERENCE_NUMBER_INDEX_SQL)
    }
}
