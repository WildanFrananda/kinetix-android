package com.kinetix.shop.services.local

import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionOperationType
import com.kinetix.shop.models.transaction.PendingTransactionRecord
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.services.telemetry.CrashReporter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class RoomPendingTransactionStore @Inject constructor(
    private val dao: PendingTransactionDao,
    private val clock: Clock,
    private val crashReporter: CrashReporter,
) : PendingTransactionStore {
    private val mutex = Mutex()

    override suspend fun createAttempt(
        idempotencyKey: IdempotencyKey,
        principalId: PrincipalId,
        operationType: PendingTransactionOperationType,
        requestBodyJson: String,
    ): Result<PendingTransactionRecord> {
        return runSafely("create_attempt") {
            mutex.withLock {
                val now = clock.nowEpochSeconds()
                val entity = PendingTransactionEntity(
                    idempotencyKey = idempotencyKey.value,
                    principalId = principalId.value,
                    operationType = operationType.name,
                    requestBodyJson = requestBodyJson,
                    state = PendingTransactionState.SUBMITTING.name,
                    referenceNumber = null,
                    lastKnownStatus = null,
                    createdAtEpochSeconds = now,
                    updatedAtEpochSeconds = now,
                )
                dao.insert(entity)
                Ok(
                    PendingTransactionRecord(
                        idempotencyKey = idempotencyKey,
                        principalId = principalId,
                        operationType = operationType,
                        requestBodyJson = requestBodyJson,
                        state = PendingTransactionState.SUBMITTING,
                        referenceNumber = null,
                        lastKnownStatus = null,
                        createdAtEpochSeconds = now,
                        updatedAtEpochSeconds = now,
                    )
                )
            }
        }
    }

    override suspend fun findByKey(
        idempotencyKey: IdempotencyKey,
    ): Result<PendingTransactionRecord?> {
        return runSafely("find_by_key") {
            mutex.withLock {
                val entity = dao.findByKey(idempotencyKey.value) ?: return@withLock Ok(null)
                decodeEntity(entity)
            }
        }
    }

    override suspend fun listByPrincipal(
        principalId: PrincipalId,
        operationType: PendingTransactionOperationType,
        includeConcluded: Boolean,
    ): Result<List<PendingTransactionRecord>> {
        return runSafely("list_by_principal") {
            mutex.withLock {
                val entities = if (includeConcluded) {
                    dao.listByPrincipalAndOperation(
                        principalId = principalId.value,
                        operationType = operationType.name,
                    )
                } else {
                    dao.listActiveByPrincipalAndOperation(
                        principalId = principalId.value,
                        operationType = operationType.name,
                        concludedState = PendingTransactionState.CONCLUDED.name,
                    )
                }

                val decoded = mutableListOf<PendingTransactionRecord>()
                for (entity in entities) {
                    when (val recordResult = decodeEntity(entity)) {
                        is Ok -> decoded.add(recordResult.value)
                        is Err -> return@withLock recordResult
                    }
                }

                Ok(decoded)
            }
        }
    }

    override suspend fun updateOutcome(
        idempotencyKey: IdempotencyKey,
        state: PendingTransactionState,
        referenceNumber: TopUpReference?,
        lastKnownStatus: String?,
    ): Result<UnitSentinel> {
        return runSafely("update_outcome") {
            mutex.withLock {
                dao.updateState(
                    idempotencyKey = idempotencyKey.value,
                    state = state.name,
                    referenceNumber = referenceNumber?.value,
                    lastKnownStatus = lastKnownStatus,
                    updatedAtEpochSeconds = clock.nowEpochSeconds(),
                )
                Ok(UnitSentinel)
            }
        }
    }

    override suspend fun remove(
        idempotencyKey: IdempotencyKey,
    ): Result<UnitSentinel> {
        return runSafely("remove") {
            mutex.withLock {
                dao.deleteByKey(idempotencyKey.value)
                Ok(UnitSentinel)
            }
        }
    }

    private fun decodeEntity(
        entity: PendingTransactionEntity,
    ): Result<PendingTransactionRecord> {
        val operationType = PendingTransactionOperationType.entries.firstOrNull {
            it.name == entity.operationType
        }
        val state = PendingTransactionState.entries.firstOrNull {
            it.name == entity.state
        }
        if (operationType == null || state == null) {
            crashReporter.recordNonFatal(
                throwable = IllegalStateException(
                    "Unrecognized pending transaction record ${entity.operationType}/${entity.state}"
                ),
                contextMap = mapOf(
                    "pending_tx_operation" to entity.operationType,
                    "pending_tx_state" to entity.state,
                ),
            )
            return Err(StorageFailure(StorageFailureReason.CORRUPT_RECORD))
        }

        return Ok(
            PendingTransactionRecord(
                idempotencyKey = IdempotencyKey(entity.idempotencyKey),
                principalId = PrincipalId(entity.principalId),
                operationType = operationType,
                requestBodyJson = entity.requestBodyJson,
                state = state,
                referenceNumber = entity.referenceNumber?.takeIf { it.isNotBlank() }?.let { TopUpReference(it) },
                lastKnownStatus = entity.lastKnownStatus,
                createdAtEpochSeconds = entity.createdAtEpochSeconds,
                updatedAtEpochSeconds = entity.updatedAtEpochSeconds,
            )
        )
    }

    private suspend fun <T> runSafely(
        operation: String,
        block: suspend () -> Result<T>,
    ): Result<T> {
        return try {
            block()
        } catch (exception: CancellationException) {
            throw exception
        } catch (throwable: Throwable) {
            crashReporter.recordNonFatal(
                throwable = throwable,
                contextMap = mapOf(
                    "ledger_operation" to operation,
                ),
            )
            Err(StorageFailure(StorageFailureReason.LEDGER_UNAVAILABLE))
        }
    }
}
