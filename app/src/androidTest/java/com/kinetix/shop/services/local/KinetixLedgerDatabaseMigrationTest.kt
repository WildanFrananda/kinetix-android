package com.kinetix.shop.services.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KinetixLedgerDatabaseMigrationTest {
    @Test
    fun migratesVersion1ToVersion3PreservingOutboxAndValidatingSchema() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "kinetix-ledger-migration-v1-v3-${UUID.randomUUID()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            legacyDb.execSQL(CREATE_OUTBOX_TABLE_V1_SQL)
            legacyDb.execSQL(CREATE_OUTBOX_DEDUPE_INDEX_SQL)
            legacyDb.execSQL(CREATE_OUTBOX_STATUS_INDEX_SQL)
            legacyDb.execSQL(CREATE_ROOM_MASTER_TABLE_SQL)
            legacyDb.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                    "VALUES (42, 'a43f13c556f1f5b2d61cd862b571f479')"
            )
            legacyDb.execSQL(
                "INSERT INTO outbox_entries (" +
                    "entryId, principalId, operationType, dedupeKey, payloadJson, status, " +
                    "attemptCount, nextAttemptAtEpochSeconds, lastError, " +
                    "createdAtEpochSeconds, updatedAtEpochSeconds" +
                    ") VALUES (" +
                    "'entry-1', 'buyer-1', 'CART_ADD', 'buyer-1:CART_ADD:SKU-1', " +
                    "'{\"sku\":\"SKU-1\"}', 'PENDING', 0, 1700000000, NULL, 1700000000, 1700000000" +
                    ")"
            )
            legacyDb.version = 1
        } finally {
            legacyDb.close()
        }

        val migrated = Room.databaseBuilder(
            context,
            KinetixLedgerDatabase::class.java,
            dbName,
        )
            .addMigrations(
                LedgerDatabaseMigration1To2,
                LedgerDatabaseMigration2To3,
            )
            .build()

        try {
            runBlocking {
                val preservedOutbox = migrated.outboxDao().findById("entry-1")
                assertNotNull(preservedOutbox)
                assertEquals("buyer-1", preservedOutbox?.principalId)
                assertEquals("CART_ADD", preservedOutbox?.operationType)

                val pending = PendingTransactionEntity(
                    idempotencyKey = "idem-topup-1",
                    principalId = "buyer-1",
                    operationType = "WALLET_TOPUP",
                    requestBodyJson = "{\"amount\":100000}",
                    state = "IN_FLIGHT",
                    referenceNumber = "TOPUP-001",
                    lastKnownStatus = "PENDING",
                    createdAtEpochSeconds = 1_700_000_010L,
                    updatedAtEpochSeconds = 1_700_000_010L,
                )
                migrated.pendingTransactionDao().insert(pending)
                val loadedPending = migrated.pendingTransactionDao().findByKey("idem-topup-1")
                assertEquals("TOPUP-001", loadedPending?.referenceNumber)

                val review = SubmittedReviewEntity(
                    targetKey = "buyer-1:PRODUCT:order-1:SKU-1",
                    principalId = "buyer-1",
                    orderId = "order-1",
                    targetType = "PRODUCT",
                    productSku = "SKU-1",
                    reviewId = "rev-001",
                    rating = 5,
                    comment = "Fast shipping",
                    syncStatus = "CONFIRMED",
                    lastErrorCode = null,
                    createdAtEpochSeconds = 1_700_000_020L,
                    updatedAtEpochSeconds = 1_700_000_020L,
                )
                migrated.submittedReviewDao().upsert(review)
                val loadedReview = migrated.submittedReviewDao()
                    .findByTargetKey("buyer-1:PRODUCT:order-1:SKU-1")
                assertEquals(5, loadedReview?.rating)
                assertEquals("rev-001", loadedReview?.reviewId)
            }
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migratesVersion2ToVersion3PreservingPendingTransactionsAndValidatingSchema() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "kinetix-ledger-migration-v2-v3-${UUID.randomUUID()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            legacyDb.execSQL(CREATE_OUTBOX_TABLE_V1_SQL)
            legacyDb.execSQL(CREATE_OUTBOX_DEDUPE_INDEX_SQL)
            legacyDb.execSQL(CREATE_OUTBOX_STATUS_INDEX_SQL)
            legacyDb.execSQL(LedgerDatabaseMigration1To2.CREATE_PENDING_TRANSACTIONS_TABLE_SQL)
            legacyDb.execSQL(LedgerDatabaseMigration1To2.CREATE_PRINCIPAL_OPERATION_STATE_INDEX_SQL)
            legacyDb.execSQL(LedgerDatabaseMigration1To2.CREATE_REFERENCE_NUMBER_INDEX_SQL)
            legacyDb.execSQL(CREATE_ROOM_MASTER_TABLE_SQL)
            legacyDb.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                    "VALUES (42, '69260a3421525b3935da204e56a65074')"
            )
            legacyDb.execSQL(
                "INSERT INTO pending_transactions (" +
                    "idempotencyKey, principalId, operationType, requestBodyJson, state, " +
                    "referenceNumber, lastKnownStatus, createdAtEpochSeconds, updatedAtEpochSeconds" +
                    ") VALUES (" +
                    "'idem-checkout-1', 'buyer-1', 'CHECKOUT', '{}', 'WAITING_ROOM', " +
                    "'ORD-001', 'PENDING_PAYMENT', 1700000005, 1700000005" +
                    ")"
            )
            legacyDb.version = 2
        } finally {
            legacyDb.close()
        }

        val migrated = Room.databaseBuilder(
            context,
            KinetixLedgerDatabase::class.java,
            dbName,
        )
            .addMigrations(
                LedgerDatabaseMigration1To2,
                LedgerDatabaseMigration2To3,
            )
            .build()

        try {
            runBlocking {
                val preservedPending = migrated.pendingTransactionDao().findByKey("idem-checkout-1")
                assertNotNull(preservedPending)
                assertEquals("ORD-001", preservedPending?.referenceNumber)
                assertEquals("WAITING_ROOM", preservedPending?.state)

                val review = SubmittedReviewEntity(
                    targetKey = "buyer-1:DRIVER:order-2",
                    principalId = "buyer-1",
                    orderId = "order-2",
                    targetType = "DRIVER_RATING",
                    productSku = null,
                    reviewId = "rev-002",
                    rating = 4,
                    comment = "Polite courier",
                    syncStatus = "CONFIRMED",
                    lastErrorCode = null,
                    createdAtEpochSeconds = 1_700_000_030L,
                    updatedAtEpochSeconds = 1_700_000_030L,
                )
                migrated.submittedReviewDao().upsert(review)
                val confirmedList = migrated.submittedReviewDao()
                    .listConfirmedByPrincipal("buyer-1", "CONFIRMED")
                assertEquals(1, confirmedList.size)
                assertEquals("rev-002", confirmedList.first().reviewId)
            }
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    private companion object {
        private const val CREATE_OUTBOX_TABLE_V1_SQL =
            "CREATE TABLE IF NOT EXISTS `outbox_entries` (" +
                "`entryId` TEXT NOT NULL, " +
                "`principalId` TEXT NOT NULL, " +
                "`operationType` TEXT NOT NULL, " +
                "`dedupeKey` TEXT NOT NULL, " +
                "`payloadJson` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, " +
                "`attemptCount` INTEGER NOT NULL, " +
                "`nextAttemptAtEpochSeconds` INTEGER NOT NULL, " +
                "`lastError` TEXT, " +
                "`createdAtEpochSeconds` INTEGER NOT NULL, " +
                "`updatedAtEpochSeconds` INTEGER NOT NULL, " +
                "PRIMARY KEY(`entryId`))"

        private const val CREATE_OUTBOX_DEDUPE_INDEX_SQL =
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_outbox_entries_dedupeKey` " +
                "ON `outbox_entries` (`dedupeKey`)"

        private const val CREATE_OUTBOX_STATUS_INDEX_SQL =
            "CREATE INDEX IF NOT EXISTS `index_outbox_entries_status_nextAttemptAtEpochSeconds` " +
                "ON `outbox_entries` (`status`, `nextAttemptAtEpochSeconds`)"

        private const val CREATE_ROOM_MASTER_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)"
    }
}
