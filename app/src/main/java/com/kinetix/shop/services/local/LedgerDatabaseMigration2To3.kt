package com.kinetix.shop.services.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object LedgerDatabaseMigration2To3 : Migration(2, 3) {
    const val CREATE_SUBMITTED_REVIEWS_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS `submitted_reviews` (" +
            "`targetKey` TEXT NOT NULL, " +
            "`principalId` TEXT NOT NULL, " +
            "`orderId` TEXT NOT NULL, " +
            "`targetType` TEXT NOT NULL, " +
            "`productSku` TEXT, " +
            "`reviewId` TEXT, " +
            "`rating` INTEGER NOT NULL, " +
            "`comment` TEXT, " +
            "`syncStatus` TEXT NOT NULL, " +
            "`lastErrorCode` TEXT, " +
            "`createdAtEpochSeconds` INTEGER NOT NULL, " +
            "`updatedAtEpochSeconds` INTEGER NOT NULL, " +
            "PRIMARY KEY(`targetKey`))"

    const val CREATE_PRINCIPAL_ORDER_INDEX_SQL =
        "CREATE INDEX IF NOT EXISTS `index_submitted_reviews_principalId_orderId` " +
            "ON `submitted_reviews` (`principalId`, `orderId`)"

    const val CREATE_REVIEW_ID_INDEX_SQL =
        "CREATE INDEX IF NOT EXISTS `index_submitted_reviews_reviewId` " +
            "ON `submitted_reviews` (`reviewId`)"

    override fun migrate(
        db: SupportSQLiteDatabase,
    ) {
        db.execSQL(CREATE_SUBMITTED_REVIEWS_TABLE_SQL)
        db.execSQL(CREATE_PRINCIPAL_ORDER_INDEX_SQL)
        db.execSQL(CREATE_REVIEW_ID_INDEX_SQL)
    }
}
