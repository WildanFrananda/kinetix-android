package com.kinetix.shop.services.local

import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.fakes.FakeClock
import com.kinetix.shop.fakes.FakeCrashReporter
import com.kinetix.shop.fakes.FakePendingTransactionDao
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionOperationType
import com.kinetix.shop.models.transaction.PendingTransactionState
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomPendingTransactionStoreTest {
    @Test
    fun storesMultipleAttemptsPerPrincipalWithExactBodiesAndStrictPrincipalIsolation() = runTest {
        val dao = FakePendingTransactionDao()
        val clock = FakeClock(1_700_000_000L)
        val crashReporter = FakeCrashReporter()
        val store = RoomPendingTransactionStore(
            dao = dao,
            clock = clock,
            crashReporter = crashReporter,
        )

        val buyerOne = PrincipalId("buyer-1")
        val buyerTwo = PrincipalId("buyer-2")

        val first = store.createAttempt(
            idempotencyKey = IdempotencyKey("key-1"),
            principalId = buyerOne,
            operationType = PendingTransactionOperationType.TOP_UP,
            requestBodyJson = """{"amount":150000,"paymentMethod":"MIDTRANS_VA","bank":"BCA"}""",
        ) as Ok
        clock.currentEpochSeconds += 10L
        val second = store.createAttempt(
            idempotencyKey = IdempotencyKey("key-2"),
            principalId = buyerOne,
            operationType = PendingTransactionOperationType.TOP_UP,
            requestBodyJson = """{"amount":250000,"paymentMethod":"MIDTRANS_QRIS"}""",
        ) as Ok
        store.createAttempt(
            idempotencyKey = IdempotencyKey("key-3"),
            principalId = buyerTwo,
            operationType = PendingTransactionOperationType.TOP_UP,
            requestBodyJson = """{"amount":50000,"paymentMethod":"MIDTRANS_QRIS"}""",
        )

        assertEquals(PendingTransactionState.SUBMITTING, first.value.state)
        assertEquals("""{"amount":250000,"paymentMethod":"MIDTRANS_QRIS"}""", second.value.requestBodyJson)

        store.updateOutcome(
            idempotencyKey = IdempotencyKey("key-1"),
            state = PendingTransactionState.AWAITING_SETTLEMENT,
            referenceNumber = TopUpReference("TOPUP-1"),
            lastKnownStatus = "PENDING",
        )

        val buyerOneRows = (store.listByPrincipal(
            principalId = buyerOne,
            operationType = PendingTransactionOperationType.TOP_UP,
            includeConcluded = false,
        ) as Ok).value
        assertEquals(2, buyerOneRows.size)
        assertEquals(IdempotencyKey("key-2"), buyerOneRows[0].idempotencyKey)
        assertEquals(TopUpReference("TOPUP-1"), buyerOneRows[1].referenceNumber)

        val buyerTwoRows = (store.listByPrincipal(
            principalId = buyerTwo,
            operationType = PendingTransactionOperationType.TOP_UP,
            includeConcluded = true,
        ) as Ok).value
        assertEquals(1, buyerTwoRows.size)
        assertEquals(IdempotencyKey("key-3"), buyerTwoRows.single().idempotencyKey)
    }

    @Test
    fun rejectsCorruptEnumValuesAndDatabaseFailuresWithoutDefaulting() = runTest {
        val dao = FakePendingTransactionDao()
        val crashReporter = FakeCrashReporter()
        val store = RoomPendingTransactionStore(
            dao = dao,
            clock = FakeClock(),
            crashReporter = crashReporter,
        )

        dao.seedRaw(
            PendingTransactionEntity(
                idempotencyKey = "bad-key",
                principalId = "buyer-1",
                operationType = "INVENTED_OP",
                requestBodyJson = "{}",
                state = "SUBMITTING",
                referenceNumber = null,
                lastKnownStatus = null,
                createdAtEpochSeconds = 100L,
                updatedAtEpochSeconds = 100L,
            )
        )

        val corruptResult = store.findByKey(IdempotencyKey("bad-key")) as Err
        assertEquals(
            StorageFailure(StorageFailureReason.CORRUPT_RECORD),
            corruptResult.failure,
        )
        assertEquals(1, crashReporter.nonFatalExceptions.size)

        dao.failureToThrow = IllegalStateException("sqlite_cantopen")
        val unavailableResult = store.createAttempt(
            idempotencyKey = IdempotencyKey("key-new"),
            principalId = PrincipalId("buyer-1"),
            operationType = PendingTransactionOperationType.TOP_UP,
            requestBodyJson = "{}",
        ) as Err
        assertEquals(
            StorageFailure(StorageFailureReason.LEDGER_UNAVAILABLE),
            unavailableResult.failure,
        )
        assertEquals(2, crashReporter.nonFatalExceptions.size)
    }

    @Test
    fun migration1To2SqlMatchesExportedRoomSchemaV2() {
        val schemaFile = resolveSchemaFile("2.json")
        assertTrue("Expected exported schema 2.json at ${schemaFile.path}", schemaFile.exists())

        val root = CoreModule.provideJson().parseToJsonElement(schemaFile.readText()).jsonObject
        val database = root.getValue("database").jsonObject
        assertEquals(2, database.getValue("version").jsonPrimitive.content.toInt())

        val entities = database.getValue("entities").jsonArray
        val pendingEntity = entities
            .map { it.jsonObject }
            .first { it.getValue("tableName").jsonPrimitive.content == "pending_transactions" }

        val expectedTableSql = pendingEntity
            .getValue("createSql")
            .jsonPrimitive
            .content
            .replace("\${TABLE_NAME}", "pending_transactions")
        assertEquals(expectedTableSql, LedgerDatabaseMigration1To2.CREATE_PENDING_TRANSACTIONS_TABLE_SQL)

        val indexSqls = pendingEntity
            .getValue("indices")
            .jsonArray
            .map {
                it.jsonObject
                    .getValue("createSql")
                    .jsonPrimitive
                    .content
                    .replace("\${TABLE_NAME}", "pending_transactions")
            }
            .toSet()

        assertTrue(indexSqls.contains(LedgerDatabaseMigration1To2.CREATE_PRINCIPAL_OPERATION_STATE_INDEX_SQL))
        assertTrue(indexSqls.contains(LedgerDatabaseMigration1To2.CREATE_REFERENCE_NUMBER_INDEX_SQL))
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
