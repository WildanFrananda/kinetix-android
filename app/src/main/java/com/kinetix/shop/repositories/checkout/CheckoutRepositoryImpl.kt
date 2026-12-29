package com.kinetix.shop.repositories.checkout

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.CheckoutKeyReusedFailure
import com.kinetix.shop.core.failure.CheckoutRolledBackFailure
import com.kinetix.shop.core.failure.CheckoutWaitingRoomFailure
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.network.RequestIdGenerator
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.dto.checkout.CheckoutQuoteRequestDto
import com.kinetix.shop.dto.checkout.CheckoutQuoteResponseDto
import com.kinetix.shop.dto.checkout.CheckoutRequestDto
import com.kinetix.shop.dto.checkout.WaitingRoomStatusDto
import com.kinetix.shop.models.checkout.CheckoutInput
import com.kinetix.shop.models.checkout.CheckoutQuote
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.checkout.ShippingTierQuote
import com.kinetix.shop.models.checkout.UnfinishedCheckoutAttempt
import com.kinetix.shop.models.checkout.WaitingRoomStatus
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.VoucherCode
import java.math.BigDecimal
import com.kinetix.shop.models.transaction.PendingTransactionOperationType
import com.kinetix.shop.models.transaction.PendingTransactionRecord
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.repositories.auth.SessionRepository
import com.kinetix.shop.repositories.order.OrderMapper
import com.kinetix.shop.services.local.PendingTransactionStore
import com.kinetix.shop.services.remote.OrderApiService
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

@Singleton
class CheckoutRepositoryImpl @Inject constructor(
    private val apiService: OrderApiService,
    private val safeApiCaller: SafeApiCaller,
    private val sessionRepository: SessionRepository,
    private val pendingTransactionStore: PendingTransactionStore,
    private val errorClassifier: CheckoutErrorClassifier,
    private val requestIdGenerator: RequestIdGenerator,
    private val json: Json,
) : CheckoutRepository {
    override suspend fun getUnfinishedCheckout(): Result<UnfinishedCheckoutAttempt?> {
        val session = when (val sessionResult = sessionRepository.withValidSession { Ok(it) }) {
            is Ok -> sessionResult.value
            is Err -> return sessionResult
        }

        val active = when (
            val listResult = pendingTransactionStore.listByPrincipal(
                principalId = session.principalId,
                operationType = PendingTransactionOperationType.CHECKOUT,
                includeConcluded = false,
            )
        ) {
            is Ok -> listResult.value
            is Err -> return listResult
        }

        val unresolved = active.firstOrNull { record ->
            record.state == PendingTransactionState.SUBMITTING ||
                record.state == PendingTransactionState.UNKNOWN_OUTCOME
        } ?: return Ok(null)

        return Ok(toUnfinishedAttempt(unresolved))
    }

    override suspend fun quoteCheckout(
        shippingAddress: String,
        shippingServiceTier: ShippingServiceTier?,
        voucherCode: String?,
    ): Result<CheckoutQuote> {
        val trimmedAddress = shippingAddress.trim()
        if (trimmedAddress.isEmpty()) {
            return Err(ClientValidationFailure(ClientValidationReason.CHECKOUT_SHIPPING_ADDRESS_REQUIRED))
        }
        if (trimmedAddress.length > NetworkPolicy.MAX_SHIPPING_ADDRESS_LENGTH) {
            return Err(ClientValidationFailure(ClientValidationReason.CHECKOUT_SHIPPING_ADDRESS_TOO_LONG))
        }
        val normalizedVoucher = voucherCode?.let { raw ->
            if (raw.isEmpty()) "" else raw.trim()
        }
        if (normalizedVoucher != null && normalizedVoucher.length > NetworkPolicy.MAX_VOUCHER_CODE_LENGTH) {
            return Err(ClientValidationFailure(ClientValidationReason.CHECKOUT_VOUCHER_TOO_LONG))
        }

        val request = CheckoutQuoteRequestDto(
            shippingAddress = trimmedAddress,
            shippingServiceTier = shippingServiceTier?.wireName,
            voucherCode = normalizedVoucher,
        )

        return sessionRepository.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    apiService.quoteCheckout(
                        bearerToken = "Bearer ${session.accessToken}",
                        request = request,
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, retryAfterSeconds ->
                    errorClassifier.classify(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                        retryAfterHeaderSeconds = retryAfterSeconds,
                    ).failure
                },
                transform = { dto ->
                    mapCheckoutQuote(dto)
                },
            )
        }
    }

    override suspend fun placeOrder(
        input: CheckoutInput,
        turnstileToken: String?,
    ): Result<PlacedOrder> {
        validateInput(input)?.let { validationFailure ->
            return Err(validationFailure)
        }

        val session = when (val sessionResult = sessionRepository.withValidSession { Ok(it) }) {
            is Ok -> sessionResult.value
            is Err -> return sessionResult
        }

        val active = when (
            val listResult = pendingTransactionStore.listByPrincipal(
                principalId = session.principalId,
                operationType = PendingTransactionOperationType.CHECKOUT,
                includeConcluded = false,
            )
        ) {
            is Ok -> listResult.value
            is Err -> return listResult
        }

        if (active.any {
                it.state == PendingTransactionState.SUBMITTING ||
                    it.state == PendingTransactionState.UNKNOWN_OUTCOME
            }
        ) {
            return Err(ConflictFailure(code = "CHECKOUT_ATTEMPT_PENDING"))
        }

        val normalizedVoucher = input.voucherCode?.let { raw ->
            if (raw.isEmpty()) "" else raw.trim()
        }
        val requestDto = CheckoutRequestDto(
            shippingAddress = input.shippingAddress.trim(),
            recipientName = input.recipientName.trim(),
            recipientPhone = input.recipientPhone.trim(),
            shippingServiceTier = input.shippingServiceTier?.wireName,
            voucherCode = normalizedVoucher,
        )
        val payloadJson = json.encodeToString(
            CheckoutRequestDto.serializer(),
            requestDto,
        )
        val idempotencyKey = IdempotencyKey(requestIdGenerator.newRequestId())

        val persisted = pendingTransactionStore.createAttempt(
            idempotencyKey = idempotencyKey,
            principalId = session.principalId,
            operationType = PendingTransactionOperationType.CHECKOUT,
            requestBodyJson = payloadJson,
        )
        if (persisted is Err) {
            return persisted
        }

        return submitPersistedCheckout(
            idempotencyKey = idempotencyKey,
            payloadJson = payloadJson,
            expectedPrincipalId = session.principalId,
            turnstileToken = turnstileToken,
            existingReferenceNumber = null,
            isRetry = false,
        )
    }

    override suspend fun retryUnfinishedCheckout(
        idempotencyKey: IdempotencyKey,
        turnstileToken: String?,
    ): Result<PlacedOrder> {
        val session = when (val sessionResult = sessionRepository.withValidSession { Ok(it) }) {
            is Ok -> sessionResult.value
            is Err -> return sessionResult
        }

        val existing = when (val findResult = pendingTransactionStore.findByKey(idempotencyKey)) {
            is Ok -> findResult.value
            is Err -> return findResult
        } ?: return Err(NotFoundFailure(code = "CHECKOUT_NOT_FOUND"))

        if (existing.principalId != session.principalId ||
            existing.operationType != PendingTransactionOperationType.CHECKOUT
        ) {
            return Err(NotFoundFailure(code = "CHECKOUT_NOT_FOUND"))
        }

        if (existing.state != PendingTransactionState.SUBMITTING &&
            existing.state != PendingTransactionState.UNKNOWN_OUTCOME
        ) {
            return Err(ConflictFailure(code = "CHECKOUT_ALREADY_RESOLVED"))
        }

        pendingTransactionStore.updateOutcome(
            idempotencyKey = existing.idempotencyKey,
            state = PendingTransactionState.SUBMITTING,
            referenceNumber = existing.referenceNumber,
            lastKnownStatus = existing.lastKnownStatus,
        )

        return submitPersistedCheckout(
            idempotencyKey = existing.idempotencyKey,
            payloadJson = existing.requestBodyJson,
            expectedPrincipalId = session.principalId,
            turnstileToken = turnstileToken,
            existingReferenceNumber = existing.referenceNumber,
            isRetry = true,
        )
    }

    override suspend fun discardUnfinishedCheckout(
        idempotencyKey: IdempotencyKey,
    ): Result<UnitSentinel> {
        val session = when (val sessionResult = sessionRepository.withValidSession { Ok(it) }) {
            is Ok -> sessionResult.value
            is Err -> return sessionResult
        }

        val existing = when (val findResult = pendingTransactionStore.findByKey(idempotencyKey)) {
            is Ok -> findResult.value
            is Err -> return findResult
        } ?: return Ok(UnitSentinel)

        if (existing.principalId != session.principalId ||
            existing.operationType != PendingTransactionOperationType.CHECKOUT
        ) {
            return Err(NotFoundFailure(code = "CHECKOUT_NOT_FOUND"))
        }

        return pendingTransactionStore.updateOutcome(
            idempotencyKey = existing.idempotencyKey,
            state = PendingTransactionState.CONCLUDED,
            referenceNumber = existing.referenceNumber,
            lastKnownStatus = STATUS_DISMISSED,
        )
    }

    override suspend fun getOrder(
        orderId: OrderId,
    ): Result<PlacedOrder> {
        return sessionRepository.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    apiService.getOrder(
                        bearerToken = "Bearer ${session.accessToken}",
                        orderId = orderId.value,
                    )
                },
                transform = { dto ->
                    OrderMapper.toPlacedOrder(dto)
                },
            )
        }
    }

    override suspend fun pollWaitingRoom(): Result<WaitingRoomStatus> {
        return sessionRepository.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    apiService.getWaitingRoomStatus(
                        bearerToken = "Bearer ${session.accessToken}",
                    )
                },
                transform = { dto ->
                    mapWaitingRoomStatus(dto)
                },
            )
        }
    }

    private suspend fun submitPersistedCheckout(
        idempotencyKey: IdempotencyKey,
        payloadJson: String,
        expectedPrincipalId: PrincipalId,
        turnstileToken: String?,
        existingReferenceNumber: String?,
        isRetry: Boolean,
    ): Result<PlacedOrder> {
        val requestMediaType = "application/json; charset=UTF-8".toMediaType()
        var lastClassification: CheckoutErrorClassification? = null

        val result = sessionRepository.withValidSession { liveSession ->
            if (liveSession.principalId != expectedPrincipalId) {
                return@withValidSession Err(
                    UnauthorizedFailure(code = "PRINCIPAL_MISMATCH")
                )
            }

            safeApiCaller.execute(
                call = {
                    lastClassification = null
                    apiService.checkout(
                        bearerToken = "Bearer ${liveSession.accessToken}",
                        idempotencyKey = idempotencyKey.value,
                        turnstileToken = turnstileToken,
                        requestBody = payloadJson.toRequestBody(requestMediaType),
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, retryAfterSeconds ->
                    val classified = errorClassifier.classify(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                        retryAfterHeaderSeconds = retryAfterSeconds,
                    )
                    lastClassification = classified
                    classified.failure
                },
                transform = { dto ->
                    OrderMapper.toPlacedOrder(dto)
                },
            )
        }

        when (result) {
            is Ok -> {
                val order = result.value
                pendingTransactionStore.updateOutcome(
                    idempotencyKey = idempotencyKey,
                    state = PendingTransactionState.CONCLUDED,
                    referenceNumber = order.orderNumber.value,
                    lastKnownStatus = order.status.name,
                )
            }

            is Err -> {
                val failure = result.failure
                val classification = lastClassification
                if (failure is UnauthorizedFailure && failure.code == "PRINCIPAL_MISMATCH") {
                    return result
                }

                if (classification == null) {
                    pendingTransactionStore.updateOutcome(
                        idempotencyKey = idempotencyKey,
                        state = PendingTransactionState.UNKNOWN_OUTCOME,
                        referenceNumber = existingReferenceNumber,
                        lastKnownStatus = null,
                    )
                } else {
                    val resolvedReference = classification.orderNumber ?: existingReferenceNumber
                    when (classification.disposition) {
                        CheckoutKeyDisposition.KEY_SPENT -> {
                            val statusTag = when (val f = classification.failure) {
                                is CheckoutRolledBackFailure -> if (f.rolledBack) {
                                    STATUS_ROLLED_BACK
                                } else {
                                    STATUS_ROLLBACK_PENDING
                                }

                                else -> STATUS_SPENT
                            }
                            pendingTransactionStore.updateOutcome(
                                idempotencyKey = idempotencyKey,
                                state = PendingTransactionState.CONCLUDED,
                                referenceNumber = resolvedReference,
                                lastKnownStatus = statusTag,
                            )
                        }

                        CheckoutKeyDisposition.OUTCOME_UNKNOWN -> {
                            pendingTransactionStore.updateOutcome(
                                idempotencyKey = idempotencyKey,
                                state = PendingTransactionState.UNKNOWN_OUTCOME,
                                referenceNumber = resolvedReference,
                                lastKnownStatus = STATUS_IN_PROGRESS,
                            )
                        }

                        CheckoutKeyDisposition.KEY_REUSED -> {
                            val orderNum = (classification.failure as? CheckoutKeyReusedFailure)?.orderNumber
                                ?: resolvedReference
                            pendingTransactionStore.updateOutcome(
                                idempotencyKey = idempotencyKey,
                                state = PendingTransactionState.CONCLUDED,
                                referenceNumber = orderNum,
                                lastKnownStatus = STATUS_CONFLICT,
                            )
                        }

                        CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                        CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE -> {
                            if (isRetry && isEdgePreForwardRefusal(classification.failure)) {
                                pendingTransactionStore.updateOutcome(
                                    idempotencyKey = idempotencyKey,
                                    state = PendingTransactionState.UNKNOWN_OUTCOME,
                                    referenceNumber = existingReferenceNumber,
                                    lastKnownStatus = null,
                                )
                            } else {
                                pendingTransactionStore.remove(idempotencyKey)
                            }
                        }
                    }
                }
            }
        }

        return result
    }

    private fun isEdgePreForwardRefusal(
        failure: Failure,
    ): Boolean {
        return when (failure) {
            is ForbiddenFailure -> failure.code in EDGE_PRE_FORWARD_CODES
            is CheckoutWaitingRoomFailure -> true
            is RateLimitedFailure -> true
            is UnauthorizedFailure -> true
            is UnavailableFailure -> failure.code in EDGE_PRE_FORWARD_CODES
            else -> false
        }
    }

    private fun validateInput(
        input: CheckoutInput,
    ): ClientValidationFailure? {
        val name = input.recipientName.trim()
        val phone = input.recipientPhone.trim()
        val address = input.shippingAddress.trim()
        val voucher = input.voucherCode?.trim()

        return when {
            name.isEmpty() -> ClientValidationFailure(ClientValidationReason.CHECKOUT_RECIPIENT_NAME_REQUIRED)
            name.length > NetworkPolicy.MAX_RECIPIENT_NAME_LENGTH -> {
                ClientValidationFailure(ClientValidationReason.CHECKOUT_RECIPIENT_NAME_TOO_LONG)
            }

            phone.isEmpty() -> ClientValidationFailure(ClientValidationReason.CHECKOUT_RECIPIENT_PHONE_REQUIRED)
            phone.length > NetworkPolicy.MAX_RECIPIENT_PHONE_LENGTH -> {
                ClientValidationFailure(ClientValidationReason.CHECKOUT_RECIPIENT_PHONE_TOO_LONG)
            }

            address.isEmpty() -> ClientValidationFailure(ClientValidationReason.CHECKOUT_SHIPPING_ADDRESS_REQUIRED)
            address.length > NetworkPolicy.MAX_SHIPPING_ADDRESS_LENGTH -> {
                ClientValidationFailure(ClientValidationReason.CHECKOUT_SHIPPING_ADDRESS_TOO_LONG)
            }

            voucher != null && voucher.length > NetworkPolicy.MAX_VOUCHER_CODE_LENGTH -> {
                ClientValidationFailure(ClientValidationReason.CHECKOUT_VOUCHER_TOO_LONG)
            }

            else -> null
        }
    }

    private fun toUnfinishedAttempt(
        record: PendingTransactionRecord,
    ): UnfinishedCheckoutAttempt {
        val decoded = try {
            json.decodeFromString(
                CheckoutRequestDto.serializer(),
                record.requestBodyJson,
            )
        } catch (_: Exception) {
            null
        }

        return UnfinishedCheckoutAttempt(
            idempotencyKey = record.idempotencyKey,
            shippingAddress = decoded?.shippingAddress,
            recipientName = decoded?.recipientName,
            recipientPhone = decoded?.recipientPhone,
            shippingServiceTier = ShippingServiceTier.fromWire(decoded?.shippingServiceTier),
            voucherCode = decoded?.voucherCode,
            orderNumber = record.referenceNumber?.takeIf { it.isNotBlank() }?.let { OrderNumber(it) },
            state = record.state,
            createdAtEpochSeconds = record.createdAtEpochSeconds,
            updatedAtEpochSeconds = record.updatedAtEpochSeconds,
        )
    }

    private fun mapWaitingRoomStatus(
        dto: WaitingRoomStatusDto,
    ): Result<WaitingRoomStatus> {
        val pollSeconds = (dto.pollAfterSeconds ?: NetworkPolicy.DEFAULT_WAITING_ROOM_POLL_SECONDS)
            .coerceAtLeast(1)
        return Ok(
            WaitingRoomStatus(
                active = dto.active,
                admitted = dto.admitted,
                position = dto.position,
                ahead = dto.ahead,
                totalQueued = dto.totalQueued,
                pollAfterSeconds = pollSeconds,
                expiresInSeconds = dto.expiresInSeconds,
            )
        )
    }

    private fun mapCheckoutQuote(
        dto: CheckoutQuoteResponseDto,
    ): Result<CheckoutQuote> {
        val subtotal = parseDecimal(dto.subtotal.content) ?: return Err(UnreadableAnswerFailure())
        val discountAmount = parseDecimal(dto.discountAmount.content) ?: return Err(UnreadableAnswerFailure())
        val baseShippingFee = parseDecimal(dto.baseShippingFee.content) ?: return Err(UnreadableAnswerFailure())
        val shippingDiscount = parseDecimal(dto.shippingDiscount.content) ?: return Err(UnreadableAnswerFailure())
        val finalShippingFee = parseDecimal(dto.finalShippingFee.content) ?: return Err(UnreadableAnswerFailure())
        val finalTotal = parseDecimal(dto.finalTotal.content) ?: return Err(UnreadableAnswerFailure())

        val tiers = dto.tiers.mapNotNull { tierDto ->
            val tier = ShippingServiceTier.fromWire(tierDto.serviceTier) ?: return@mapNotNull null
            ShippingTierQuote(
                serviceTier = tier,
                serviceName = tierDto.serviceName?.trim()?.takeIf { it.isNotEmpty() },
                estimatedDeliveryTime = tierDto.estimatedDeliveryTime?.trim()?.takeIf { it.isNotEmpty() },
                distanceKm = tierDto.distanceKm,
                isAvailable = tierDto.isAvailable,
                unavailableReason = tierDto.unavailableReason?.trim()?.takeIf { it.isNotEmpty() },
                baseShippingFee = tierDto.baseShippingFee?.content?.let { parseDecimal(it) },
                estimatedFinalTotal = tierDto.estimatedFinalTotal?.content?.let { parseDecimal(it) },
            )
        }

        return Ok(
            CheckoutQuote(
                merchantPrincipalId = dto.merchantPrincipalId?.trim()?.takeIf { it.isNotEmpty() }?.let { PrincipalId(it) },
                merchantStoreName = dto.merchantStoreName?.trim()?.takeIf { it.isNotEmpty() },
                subtotal = subtotal,
                discountAmount = discountAmount,
                appliedVoucher = dto.appliedVoucher?.trim()?.takeIf { it.isNotEmpty() }?.let { VoucherCode(it) },
                selectedServiceTier = ShippingServiceTier.fromWire(dto.selectedServiceTier),
                baseShippingFee = baseShippingFee,
                shippingDiscount = shippingDiscount,
                finalShippingFee = finalShippingFee,
                finalTotal = finalTotal,
                distanceKm = dto.distanceKm,
                parcelWeightGrams = dto.parcelWeightGrams,
                tiers = tiers.toImmutableList(),
            )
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

    companion object {
        private const val STATUS_DISMISSED = "DISMISSED"
        private const val STATUS_CONFLICT = "CONFLICT"
        private const val STATUS_ROLLED_BACK = "ROLLED_BACK"
        private const val STATUS_ROLLBACK_PENDING = "ROLLBACK_PENDING"
        private const val STATUS_SPENT = "SPENT"
        private const val STATUS_IN_PROGRESS = "IN_PROGRESS"

        private val EDGE_PRE_FORWARD_CODES = setOf(
            "BOT_CHALLENGE_REQUIRED",
            "BOT_CHALLENGE_FAILED",
            "BOT_CHALLENGE_UNAVAILABLE",
            "FEATURE_DISABLED",
            "SESSION_STORE_UNAVAILABLE",
            "IDENTITY_FAILED",
            "ROLE_REFUSED",
            "FORBIDDEN",
        )
    }
}
