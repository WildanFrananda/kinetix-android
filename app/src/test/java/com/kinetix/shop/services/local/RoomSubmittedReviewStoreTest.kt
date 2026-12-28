package com.kinetix.shop.services.local

import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.fakes.FakeClock
import com.kinetix.shop.fakes.FakeCrashReporter
import com.kinetix.shop.fakes.FakeSubmittedReviewDao
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomSubmittedReviewStoreTest {
    @Test
    fun storesConfirmedAndQueuedReviewsWithStrictPrincipalIsolation() = runTest {
        val dao = FakeSubmittedReviewDao()
        val clock = FakeClock(1_700_000_000L)
        val crashReporter = FakeCrashReporter()
        val store = RoomSubmittedReviewStore(
            dao = dao,
            clock = clock,
            crashReporter = crashReporter,
        )

        val buyerOne = PrincipalId("buyer-1")
        val buyerTwo = PrincipalId("buyer-2")
        val orderId = OrderId("8D4F2A6C-1B3E-4C7D-9A5F-0E2B4C6D8F1A")

        val queued = store.saveQueued(
            targetKey = "buyer-1:PRODUCT:8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a:KOPI-1",
            principalId = buyerOne,
            orderId = orderId,
            targetType = ReviewTargetType.PRODUCT_REVIEW,
            productSku = ProductSku("KOPI-1"),
            rating = 5,
            comment = "Fresh roast",
        ) as Ok
        assertEquals(ReviewSyncStatus.QUEUED, queued.value.syncStatus)
        assertNull(queued.value.reviewId)

        clock.currentEpochSeconds += 30L
        val confirmed = store.saveConfirmed(
            targetKey = "buyer-1:PRODUCT:8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a:KOPI-1",
            principalId = buyerOne,
            orderId = orderId,
            targetType = ReviewTargetType.PRODUCT_REVIEW,
            productSku = ProductSku("KOPI-1"),
            reviewId = ReviewId("019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d"),
            rating = 5,
            comment = "Fresh roast",
        ) as Ok
        assertEquals(ReviewSyncStatus.CONFIRMED, confirmed.value.syncStatus)
        assertEquals(ReviewId("019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d"), confirmed.value.reviewId)

        store.saveConfirmed(
            targetKey = "buyer-2:DRIVER:8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a",
            principalId = buyerTwo,
            orderId = orderId,
            targetType = ReviewTargetType.DRIVER_RATING,
            productSku = null,
            reviewId = ReviewId("019a0b4f-0a1b-7c2d-8e3f-5a6b7c8d9e0f"),
            rating = 4,
            comment = null,
        )

        val buyerOneOrderReviews = (store.listByOrder(buyerOne, orderId) as Ok).value
        assertEquals(1, buyerOneOrderReviews.size)
        assertEquals(ProductSku("KOPI-1"), buyerOneOrderReviews.single().productSku)

        val buyerTwoConfirmed = (store.listConfirmedByPrincipal(buyerTwo) as Ok).value
        assertEquals(1, buyerTwoConfirmed.size)
        assertEquals(ReviewTargetType.DRIVER_RATING, buyerTwoConfirmed.single().targetType)
    }

    @Test
    fun rejectsCorruptEnumValuesAndDatabaseFailuresWithoutDefaulting() = runTest {
        val dao = FakeSubmittedReviewDao()
        val crashReporter = FakeCrashReporter()
        val store = RoomSubmittedReviewStore(
            dao = dao,
            clock = FakeClock(),
            crashReporter = crashReporter,
        )

        dao.seedRaw(
            SubmittedReviewEntity(
                targetKey = "buyer-1:BAD:ord-1",
                principalId = "buyer-1",
                orderId = "ord-1",
                targetType = "UNKNOWN_TARGET",
                productSku = null,
                reviewId = null,
                rating = 5,
                comment = null,
                syncStatus = "QUEUED",
                lastErrorCode = null,
                createdAtEpochSeconds = 100L,
                updatedAtEpochSeconds = 100L,
            )
        )

        val corrupt = store.listByOrder(PrincipalId("buyer-1"), OrderId("ord-1")) as Err
        assertEquals(StorageFailure(StorageFailureReason.CORRUPT_RECORD), corrupt.failure)
        assertEquals(1, crashReporter.nonFatalExceptions.size)

        dao.failureToThrow = IllegalStateException("sqlite_ioerr")
        val unavailable = store.saveQueued(
            targetKey = "buyer-1:DRIVER:ord-2",
            principalId = PrincipalId("buyer-1"),
            orderId = OrderId("ord-2"),
            targetType = ReviewTargetType.DRIVER_RATING,
            productSku = null,
            rating = 4,
            comment = null,
        ) as Err
        assertEquals(StorageFailure(StorageFailureReason.LEDGER_UNAVAILABLE), unavailable.failure)
        assertEquals(2, crashReporter.nonFatalExceptions.size)
    }

    @Test
    fun migration2To3SqlMatchesExportedRoomSchemaV3() {
        val schemaFile = resolveSchemaFile("3.json")
        assertTrue("Expected exported schema 3.json at ${schemaFile.path}", schemaFile.exists())

        val root = CoreModule.provideJson().parseToJsonElement(schemaFile.readText()).jsonObject
        val database = root.getValue("database").jsonObject
        assertEquals(3, database.getValue("version").jsonPrimitive.content.toInt())

        val entities = database.getValue("entities").jsonArray
        val reviewEntity = entities
            .map { it.jsonObject }
            .first { it.getValue("tableName").jsonPrimitive.content == "submitted_reviews" }

        val expectedTableSql = reviewEntity
            .getValue("createSql")
            .jsonPrimitive
            .content
            .replace($$"${TABLE_NAME}", "submitted_reviews")
        assertEquals(
            LedgerDatabaseMigration2To3.CREATE_SUBMITTED_REVIEWS_TABLE_SQL,
            expectedTableSql,
        )

        val indexSqls = reviewEntity
            .getValue("indices")
            .jsonArray
            .map {
                it.jsonObject
                    .getValue("createSql")
                    .jsonPrimitive
                    .content
                    .replace("\${TABLE_NAME}", "submitted_reviews")
            }
            .toSet()

        assertTrue(indexSqls.contains(LedgerDatabaseMigration2To3.CREATE_PRINCIPAL_ORDER_INDEX_SQL))
        assertTrue(indexSqls.contains(LedgerDatabaseMigration2To3.CREATE_REVIEW_ID_INDEX_SQL))
    }

    private fun resolveSchemaFile(
        fileName: String,
    ): File {
        val subPath = "schemas/com.kinetix.shop.services.local.KinetixLedgerDatabase/$fileName"
        val candidates = listOf(
            File(subPath),
            File("app/$subPath"),
        )
        return candidates.firstOrNull { it.exists() } ?: candidates.first()
    }
}
