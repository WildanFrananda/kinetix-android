package com.kinetix.shop.repositories.wallet

import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NetworkFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.TimeoutFailure
import com.kinetix.shop.core.failure.TopUpGatewayPendingFailure
import com.kinetix.shop.core.failure.TopUpGatewayRefusedFailure
import com.kinetix.shop.core.failure.TopUpLimitExceededFailure
import com.kinetix.shop.core.failure.TopUpNotCancellableFailure
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.RequestIdGenerator
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.dto.wallet.TopUpHistoryResponseDto
import com.kinetix.shop.dto.wallet.TopUpPolicyResponseDto
import com.kinetix.shop.dto.wallet.TopUpRequestDto
import com.kinetix.shop.dto.wallet.TopUpResponseDto
import com.kinetix.shop.dto.wallet.WalletBalanceResponseDto
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionOperationType
import com.kinetix.shop.models.transaction.PendingTransactionRecord
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.models.wallet.CreateTopUpInput
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.models.wallet.TopUpAdminFeeType
import com.kinetix.shop.models.wallet.TopUpHistoryItem
import com.kinetix.shop.models.wallet.TopUpHistoryPage
import com.kinetix.shop.models.wallet.TopUpInstructions
import com.kinetix.shop.models.wallet.TopUpMethodPolicy
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TopUpRecord
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.TrackedTopUpItem
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.repositories.auth.SessionRepository
import com.kinetix.shop.services.local.PendingTransactionStore
import com.kinetix.shop.services.remote.PaymentApiService
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

@Singleton
class WalletRepositoryImpl @Inject constructor(
    private val apiService: PaymentApiService,
    private val safeApiCaller: SafeApiCaller,
    private val sessionRepository: SessionRepository,
    private val pendingTransactionStore: PendingTransactionStore,
    private val errorClassifier: TopUpErrorClassifier,
    private val requestIdGenerator: RequestIdGenerator,
    private val json: Json,
) : WalletRepository {
    override suspend fun getWalletBalance(): Result<CustomerWallet> {
        return sessionRepository.withValidSession { session ->
            if (!session.isBuyerAccount) {
                return@withValidSession Err(
                    ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED")
                )
            }

            safeApiCaller.execute(
                call = {
                    apiService.getCustomerWalletBalance(
                        bearerToken = "Bearer ${session.accessToken}",
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, _ ->
                    errorClassifier.classifyWalletReadError(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                    )
                },
                transform = { dto ->
                    mapWalletBalance(dto)
                },
            )
        }
    }

    override suspend fun getTopUpPolicy(): Result<TopUpPolicy> {
        return sessionRepository.withValidSession { session ->
            if (!session.isBuyerAccount) {
                return@withValidSession Err(
                    ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED")
                )
            }

            safeApiCaller.execute(
                call = {
                    apiService.getCustomerTopUpPolicy(
                        bearerToken = "Bearer ${session.accessToken}",
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, _ ->
                    errorClassifier.classifyWalletReadError(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                    )
                },
                transform = { dto ->
                    mapTopUpPolicy(dto)
                },
            )
        }
    }

    override suspend fun listTrackedTopUps(): Result<List<TrackedTopUpItem>> {
        val session = when (val sessionResult = requireBuyerSession()) {
            is Ok -> sessionResult.value
            is Err -> return sessionResult
        }

        val records = when (
            val listResult = pendingTransactionStore.listByPrincipal(
                principalId = session.principalId,
                operationType = PendingTransactionOperationType.TOP_UP,
                includeConcluded = true,
            )
        ) {
            is Ok -> listResult.value
            is Err -> return listResult
        }

        val visible = records
            .filterNot { it.state == PendingTransactionState.CONCLUDED && it.lastKnownStatus == STATUS_DISMISSED }
            .filterNot { it.state == PendingTransactionState.CONCLUDED && it.lastKnownStatus == STATUS_CONFLICT }
            .filterNot { it.state == PendingTransactionState.CONCLUDED && it.lastKnownStatus == STATUS_NOT_FOUND }

        val active = visible.filter { it.state != PendingTransactionState.CONCLUDED }
        val recentConcluded = visible
            .filter { it.state == PendingTransactionState.CONCLUDED }
            .take(MAX_RECENT_CONCLUDED)

        return Ok(
            (active + recentConcluded).map { record ->
                toTrackedTopUpItem(record)
            }
        )
    }

    override suspend fun listTopUpHistory(
        page: Int,
        pageSize: Int,
        status: TopUpStatus?,
    ): Result<TopUpHistoryPage> {
        val safePage = page.coerceIn(1, MAX_HISTORY_PAGE)
        val safePageSize = pageSize.coerceIn(1, MAX_HISTORY_PAGE_SIZE)
        return sessionRepository.withValidSession { session ->
            if (!session.isBuyerAccount) {
                return@withValidSession Err(
                    ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED")
                )
            }

            safeApiCaller.execute(
                call = {
                    apiService.listCustomerTopUps(
                        bearerToken = "Bearer ${session.accessToken}",
                        page = safePage,
                        pageSize = safePageSize,
                        status = status?.takeIf { it != TopUpStatus.UNKNOWN }?.name,
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, _ ->
                    errorClassifier.classifyWalletReadError(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                    )
                },
                transform = { dto ->
                    mapTopUpHistoryPage(dto)
                },
            )
        }
    }

    override suspend fun startTopUp(
        input: CreateTopUpInput,
    ): Result<TopUpRecord> {
        validateInput(input)?.let { validationFailure ->
            return Err(validationFailure)
        }

        val session = when (val sessionResult = requireBuyerSession()) {
            is Ok -> sessionResult.value
            is Err -> return sessionResult
        }

        val requestDto = TopUpRequestDto(
            amount = input.amountRupiah,
            paymentMethod = input.paymentMethod.wireName,
            bank = if (input.paymentMethod == TopUpPaymentMethod.MIDTRANS_VA) {
                input.bank?.wireName
            } else {
                null
            },
        )
        val payloadJson = json.encodeToString(
            TopUpRequestDto.serializer(),
            requestDto,
        )
        val idempotencyKey = IdempotencyKey(requestIdGenerator.newRequestId())

        val persisted = pendingTransactionStore.createAttempt(
            idempotencyKey = idempotencyKey,
            principalId = session.principalId,
            operationType = PendingTransactionOperationType.TOP_UP,
            requestBodyJson = payloadJson,
        )
        if (persisted is Err) {
            return persisted
        }

        return submitPersistedTopUp(
            idempotencyKey = idempotencyKey,
            payloadJson = payloadJson,
            expectedPrincipalId = session.principalId,
        )
    }

    override suspend fun retryPendingTopUp(
        idempotencyKey: IdempotencyKey,
    ): Result<TopUpRecord> {
        val session = when (val sessionResult = requireBuyerSession()) {
            is Ok -> sessionResult.value
            is Err -> return sessionResult
        }

        val existing = when (val findResult = pendingTransactionStore.findByKey(idempotencyKey)) {
            is Ok -> findResult.value
            is Err -> return findResult
        } ?: return Err(NotFoundFailure(code = "TOP_UP_NOT_FOUND"))

        if (existing.principalId != session.principalId ||
            existing.operationType != PendingTransactionOperationType.TOP_UP
        ) {
            return Err(NotFoundFailure(code = "TOP_UP_NOT_FOUND"))
        }

        if (existing.state != PendingTransactionState.SUBMITTING &&
            existing.state != PendingTransactionState.UNKNOWN_OUTCOME
        ) {
            return Err(ConflictFailure(code = "TOP_UP_ALREADY_RESOLVED"))
        }

        pendingTransactionStore.updateOutcome(
            idempotencyKey = existing.idempotencyKey,
            state = PendingTransactionState.SUBMITTING,
            referenceNumber = existing.referenceNumber,
            lastKnownStatus = existing.lastKnownStatus,
        )

        return submitPersistedTopUp(
            idempotencyKey = existing.idempotencyKey,
            payloadJson = existing.requestBodyJson,
            expectedPrincipalId = session.principalId,
        )
    }

    override suspend fun dismissPendingTopUp(
        idempotencyKey: IdempotencyKey,
    ): Result<UnitSentinel> {
        val session = when (val sessionResult = requireBuyerSession()) {
            is Ok -> sessionResult.value
            is Err -> return sessionResult
        }

        val existing = when (val findResult = pendingTransactionStore.findByKey(idempotencyKey)) {
            is Ok -> findResult.value
            is Err -> return findResult
        } ?: return Ok(UnitSentinel)

        if (existing.principalId != session.principalId) {
            return Err(NotFoundFailure(code = "TOP_UP_NOT_FOUND"))
        }

        if (existing.state == PendingTransactionState.AWAITING_SETTLEMENT) {
            return Err(ConflictFailure(code = "TOP_UP_CANNOT_CANCEL"))
        }

        return pendingTransactionStore.updateOutcome(
            idempotencyKey = existing.idempotencyKey,
            state = PendingTransactionState.CONCLUDED,
            referenceNumber = existing.referenceNumber,
            lastKnownStatus = STATUS_DISMISSED,
        )
    }

    override suspend fun refreshTopUpStatus(
        referenceNumber: TopUpReference,
        idempotencyKey: IdempotencyKey?,
    ): Result<TopUpRecord> {
        val result = sessionRepository.withValidSession { session ->
            if (!session.isBuyerAccount) {
                return@withValidSession Err(
                    ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED")
                )
            }

            safeApiCaller.execute(
                call = {
                    apiService.getCustomerTopUpStatus(
                        bearerToken = "Bearer ${session.accessToken}",
                        referenceNumber = referenceNumber.value,
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, _ ->
                    errorClassifier.classifyWalletReadError(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                    )
                },
                transform = { dto ->
                    mapTopUpRecord(dto)
                },
            )
        }

        if (idempotencyKey != null) {
            when (result) {
                is Ok -> {
                    val record = result.value
                    val nextState = if (record.status == TopUpStatus.PENDING) {
                        PendingTransactionState.AWAITING_SETTLEMENT
                    } else {
                        PendingTransactionState.CONCLUDED
                    }
                    pendingTransactionStore.updateOutcome(
                        idempotencyKey = idempotencyKey,
                        state = nextState,
                        referenceNumber = record.referenceNumber.value,
                        lastKnownStatus = record.status.name,
                    )
                }

                is Err -> {
                    if (result.failure is NotFoundFailure) {
                        pendingTransactionStore.updateOutcome(
                            idempotencyKey = idempotencyKey,
                            state = PendingTransactionState.CONCLUDED,
                            referenceNumber = referenceNumber.value,
                            lastKnownStatus = STATUS_NOT_FOUND,
                        )
                    }
                }
            }
        }

        return result
    }

    override suspend fun cancelTopUp(
        referenceNumber: TopUpReference,
        idempotencyKey: IdempotencyKey?,
    ): Result<TopUpRecord> {
        val result = sessionRepository.withValidSession { session ->
            if (!session.isBuyerAccount) {
                return@withValidSession Err(
                    ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED")
                )
            }

            safeApiCaller.execute(
                call = {
                    apiService.cancelCustomerTopUp(
                        bearerToken = "Bearer ${session.accessToken}",
                        referenceNumber = referenceNumber.value,
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, _ ->
                    errorClassifier.classifyCancelTopUpError(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                    )
                },
                transform = { dto ->
                    mapTopUpRecord(dto)
                },
            )
        }

        if (idempotencyKey != null) {
            when (result) {
                is Ok -> {
                    val record = result.value
                    val nextState = if (record.status == TopUpStatus.PENDING) {
                        PendingTransactionState.AWAITING_SETTLEMENT
                    } else {
                        PendingTransactionState.CONCLUDED
                    }
                    pendingTransactionStore.updateOutcome(
                        idempotencyKey = idempotencyKey,
                        state = nextState,
                        referenceNumber = record.referenceNumber.value,
                        lastKnownStatus = record.status.name,
                    )
                }

                is Err -> {
                    when (val failure = result.failure) {
                        is TopUpNotCancellableFailure -> {
                            pendingTransactionStore.updateOutcome(
                                idempotencyKey = idempotencyKey,
                                state = PendingTransactionState.CONCLUDED,
                                referenceNumber = failure.referenceNumber,
                                lastKnownStatus = failure.currentStatus,
                            )
                        }

                        is NotFoundFailure -> {
                            pendingTransactionStore.updateOutcome(
                                idempotencyKey = idempotencyKey,
                                state = PendingTransactionState.CONCLUDED,
                                referenceNumber = referenceNumber.value,
                                lastKnownStatus = STATUS_NOT_FOUND,
                            )
                        }

                        else -> Unit
                    }
                }
            }
        }

        return result
    }

    private suspend fun submitPersistedTopUp(
        idempotencyKey: IdempotencyKey,
        payloadJson: String,
        expectedPrincipalId: PrincipalId,
    ): Result<TopUpRecord> {
        val requestMediaType = "application/json; charset=UTF-8".toMediaType()
        val result = sessionRepository.withValidSession { liveSession ->
            if (liveSession.principalId != expectedPrincipalId) {
                return@withValidSession Err(
                    UnauthorizedFailure(code = "PRINCIPAL_MISMATCH")
                )
            }
            if (!liveSession.isBuyerAccount) {
                return@withValidSession Err(
                    ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED")
                )
            }

            safeApiCaller.execute(
                call = {
                    apiService.createCustomerTopUp(
                        bearerToken = "Bearer ${liveSession.accessToken}",
                        idempotencyKey = idempotencyKey.value,
                        requestBody = payloadJson.toRequestBody(requestMediaType),
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, _ ->
                    errorClassifier.classifyCreateTopUpError(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                    )
                },
                transform = { dto ->
                    mapTopUpRecord(dto)
                },
            )
        }

        when (result) {
            is Ok -> {
                val record = result.value
                val nextState = if (record.status == TopUpStatus.PENDING) {
                    PendingTransactionState.AWAITING_SETTLEMENT
                } else {
                    PendingTransactionState.CONCLUDED
                }
                pendingTransactionStore.updateOutcome(
                    idempotencyKey = idempotencyKey,
                    state = nextState,
                    referenceNumber = record.referenceNumber.value,
                    lastKnownStatus = record.status.name,
                )
            }

            is Err -> {
                when (val failure = result.failure) {
                    is TopUpGatewayRefusedFailure -> {
                        pendingTransactionStore.updateOutcome(
                            idempotencyKey = idempotencyKey,
                            state = PendingTransactionState.CONCLUDED,
                            referenceNumber = failure.referenceNumber,
                            lastKnownStatus = TopUpStatus.FAILED.name,
                        )
                    }

                    is TopUpGatewayPendingFailure -> {
                        pendingTransactionStore.updateOutcome(
                            idempotencyKey = idempotencyKey,
                            state = PendingTransactionState.AWAITING_SETTLEMENT,
                            referenceNumber = failure.referenceNumber,
                            lastKnownStatus = TopUpStatus.PENDING.name,
                        )
                    }

                    is TopUpLimitExceededFailure,
                    is ValidationFailure,
                    is ForbiddenFailure -> {
                        pendingTransactionStore.remove(idempotencyKey)
                    }

                    is ConflictFailure -> {
                        pendingTransactionStore.updateOutcome(
                            idempotencyKey = idempotencyKey,
                            state = PendingTransactionState.CONCLUDED,
                            referenceNumber = null,
                            lastKnownStatus = STATUS_CONFLICT,
                        )
                    }

                    is UnknownOutcomeFailure,
                    is TimeoutFailure,
                    is NetworkFailure,
                    is UnreadableAnswerFailure,
                    is UnavailableFailure,
                    is RateLimitedFailure,
                    is UnauthorizedFailure -> {
                        pendingTransactionStore.updateOutcome(
                            idempotencyKey = idempotencyKey,
                            state = PendingTransactionState.UNKNOWN_OUTCOME,
                            referenceNumber = null,
                            lastKnownStatus = null,
                        )
                    }

                    else -> {
                        pendingTransactionStore.updateOutcome(
                            idempotencyKey = idempotencyKey,
                            state = PendingTransactionState.UNKNOWN_OUTCOME,
                            referenceNumber = null,
                            lastKnownStatus = null,
                        )
                    }
                }
            }
        }

        return result
    }

    private suspend fun requireBuyerSession(): Result<StoredSession> {
        return sessionRepository.withValidSession { session ->
            if (!session.isBuyerAccount) {
                Err(ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED"))
            } else {
                Ok(session)
            }
        }
    }

    private fun validateInput(
        input: CreateTopUpInput,
    ): ClientValidationFailure? {
        if (input.amountRupiah <= 0L) {
            return ClientValidationFailure(ClientValidationReason.TOP_UP_AMOUNT_INVALID)
        }
        return when (input.paymentMethod) {
            TopUpPaymentMethod.MIDTRANS_VA -> {
                if (input.bank == null) {
                    ClientValidationFailure(ClientValidationReason.TOP_UP_BANK_REQUIRED)
                } else {
                    null
                }
            }

            TopUpPaymentMethod.MIDTRANS_QRIS -> {
                if (input.bank != null) {
                    ClientValidationFailure(ClientValidationReason.TOP_UP_BANK_NOT_ALLOWED)
                } else {
                    null
                }
            }

            TopUpPaymentMethod.UNKNOWN -> ClientValidationFailure(ClientValidationReason.TOP_UP_AMOUNT_INVALID)
        }
    }

    private fun mapWalletBalance(
        dto: WalletBalanceResponseDto,
    ): Result<CustomerWallet> {
        val available = parseDecimal(dto.availableBalance.content) ?: return Err(UnreadableAnswerFailure())
        val held = parseDecimal(dto.heldOrPendingBalance.content) ?: return Err(UnreadableAnswerFailure())

        return Ok(
            CustomerWallet(
                id = dto.id,
                ownerPrincipalId = PrincipalId(dto.ownerPrincipalId),
                exists = dto.exists,
                availableBalance = available,
                heldOrPendingBalance = held,
                currency = dto.currency,
            )
        )
    }

    private fun mapTopUpPolicy(
        dto: TopUpPolicyResponseDto,
    ): Result<TopUpPolicy> {
        val maximumAmount = parseDecimal(dto.maximumAmount.content) ?: return Err(UnreadableAnswerFailure())
        val maximumWalletBalance = parseDecimal(dto.maximumWalletBalance.content) ?: return Err(UnreadableAnswerFailure())
        val mappedMethods = linkedMapOf<TopUpPaymentMethod, TopUpMethodPolicy>()
        for ((wireMethod, methodDto) in dto.methods) {
            val method = TopUpPaymentMethod.fromWire(wireMethod)
            if (method == TopUpPaymentMethod.UNKNOWN) {
                continue
            }
            val minimumAmount = parseDecimal(methodDto.minimumAmount.content) ?: return Err(UnreadableAnswerFailure())
            val adminFeeAmount = parseDecimal(methodDto.adminFeeAmount.content) ?: return Err(UnreadableAnswerFailure())
            mappedMethods[method] = TopUpMethodPolicy(
                method = method,
                minimumAmount = minimumAmount,
                adminFeeType = TopUpAdminFeeType.fromWire(methodDto.adminFeeType),
                adminFeeAmount = adminFeeAmount,
                adminFeeBps = methodDto.adminFeeBps,
                expiryMinutes = methodDto.expiryMinutes,
                supportedBanks = methodDto.supportedBanks.mapNotNull { VirtualAccountBank.fromWire(it) }.toImmutableList(),
            )
        }

        return Ok(
            TopUpPolicy(
                currency = dto.currency,
                maximumAmount = maximumAmount,
                maximumWalletBalance = maximumWalletBalance,
                maximumPendingCount = dto.maximumPendingCount,
                activePendingCount = dto.activePendingCount,
                activePendingReferenceNumber = dto.activePendingReferenceNumber
                    ?.takeIf { it.isNotBlank() }
                    ?.let { TopUpReference(it) },
                methods = mappedMethods.toImmutableMap(),
            )
        )
    }

    private fun mapTopUpRecord(
        dto: TopUpResponseDto,
    ): Result<TopUpRecord> {
        val amount = parseDecimal(dto.amount.content) ?: return Err(UnreadableAnswerFailure())
        val adminFee = parseDecimal(dto.adminFee.content) ?: return Err(UnreadableAnswerFailure())
        val totalAmount = parseDecimal(dto.totalAmount.content) ?: return Err(UnreadableAnswerFailure())
        val instructions = dto.instructions?.let { raw ->
            TopUpInstructions(
                bank = raw.bank,
                virtualAccountNumber = raw.virtualAccountNumber,
                qrCodeUrl = raw.qrCodeUrl,
                expiresAt = raw.expiresAt,
            )
        }

        return Ok(
            TopUpRecord(
                referenceNumber = TopUpReference(dto.referenceNumber),
                status = TopUpStatus.fromWire(dto.status),
                amount = amount,
                adminFee = adminFee,
                totalAmount = totalAmount,
                paymentMethod = TopUpPaymentMethod.fromWire(dto.paymentMethod),
                instructions = instructions,
            )
        )
    }

    private fun toTrackedTopUpItem(
        record: PendingTransactionRecord,
    ): TrackedTopUpItem {
        val decodedRequest = try {
            json.decodeFromString(
                TopUpRequestDto.serializer(),
                record.requestBodyJson,
            )
        } catch (_: Exception) {
            null
        }

        val parsedStatus = record.lastKnownStatus?.let { raw ->
            TopUpStatus.fromWire(raw)
        }

        return TrackedTopUpItem(
            idempotencyKey = record.idempotencyKey,
            state = record.state,
            requestedAmountRupiah = decodedRequest?.amount,
            requestedPaymentMethod = TopUpPaymentMethod.fromWire(decodedRequest?.paymentMethod),
            requestedBank = VirtualAccountBank.fromWire(decodedRequest?.bank),
            referenceNumber = record.referenceNumber?.takeIf { it.isNotBlank() }?.let { TopUpReference(it) },
            status = parsedStatus,
            liveRecord = null,
            createdAtEpochSeconds = record.createdAtEpochSeconds,
            updatedAtEpochSeconds = record.updatedAtEpochSeconds,
        )
    }

    private fun parseDecimal(
        raw: String,
    ): BigDecimal? {
        return try {
            BigDecimal(raw.trim())
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun mapTopUpHistoryPage(
        dto: TopUpHistoryResponseDto,
    ): Result<TopUpHistoryPage> {
        val mappedItems = mutableListOf<TopUpHistoryItem>()
        for (itemDto in dto.items) {
            val amount = parseDecimal(itemDto.amount.content) ?: return Err(UnreadableAnswerFailure())
            val adminFee = parseDecimal(itemDto.adminFee.content) ?: return Err(UnreadableAnswerFailure())
            val totalAmount = parseDecimal(itemDto.totalAmount.content) ?: return Err(UnreadableAnswerFailure())
            mappedItems.add(
                TopUpHistoryItem(
                    referenceNumber = TopUpReference(itemDto.referenceNumber),
                    status = TopUpStatus.fromWire(itemDto.status),
                    amount = amount,
                    adminFee = adminFee,
                    totalAmount = totalAmount,
                    paymentMethod = TopUpPaymentMethod.fromWire(itemDto.paymentMethod),
                    bank = VirtualAccountBank.fromWire(itemDto.bank),
                    createdAt = itemDto.createdAt,
                )
            )
        }
        return Ok(
            TopUpHistoryPage(
                items = mappedItems.toImmutableList(),
                page = dto.page.coerceAtLeast(1),
                pageSize = dto.pageSize.coerceAtLeast(1),
                totalCount = dto.totalCount.coerceAtLeast(0L),
            )
        )
    }

    companion object {
        private const val STATUS_DISMISSED = "DISMISSED"
        private const val STATUS_CONFLICT = "CONFLICT"
        private const val STATUS_NOT_FOUND = "NOT_FOUND"
        private const val MAX_RECENT_CONCLUDED = 5
        private const val MAX_HISTORY_PAGE = 10_000
        private const val MAX_HISTORY_PAGE_SIZE = 50
    }
}
