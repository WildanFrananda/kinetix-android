package com.kinetix.shop.repositories.checkout

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.CheckoutAddressNotPlacedFailure
import com.kinetix.shop.core.failure.CheckoutKeyReusedFailure
import com.kinetix.shop.core.failure.CheckoutRollbackReasonCategory
import com.kinetix.shop.core.failure.CheckoutRolledBackFailure
import com.kinetix.shop.core.failure.CheckoutTierRefusedFailure
import com.kinetix.shop.core.failure.CheckoutWaitingRoomFailure
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList

@Singleton
class CheckoutErrorClassifier @Inject constructor(
    private val errorParser: ApiErrorParser,
) {
    fun classify(
        statusCode: Int,
        rawErrorBody: String?,
        retryAfterHeaderSeconds: Int? = null,
    ): CheckoutErrorClassification {
        val parsed = errorParser.parse(rawErrorBody)
        val isServiceJson = errorParser.isServiceJsonError(parsed)
        val machineCode = errorParser.extractErrorCode(parsed)
        val orderNumber = parsed?.orderNumber?.takeIf { it.isNotBlank() }

        return when (statusCode) {
            400 -> if (isServiceJson && machineCode == "SHIPPING_TIER_UNKNOWN") {
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = CheckoutTierRefusedFailure(
                        code = "SHIPPING_TIER_UNKNOWN",
                        requestedTier = parsed?.requestedTier?.takeIf { it.isNotBlank() },
                        availableTiers = parsed?.availableTiers.orEmpty().filter { it.isNotBlank() }.toImmutableList(),
                    ),
                )
            } else {
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = ValidationFailure(
                        code = machineCode ?: "HTTP_400",
                        field = parsed?.field?.takeIf { it.isNotBlank() },
                    ),
                )
            }

            401 -> CheckoutErrorClassification(
                disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                failure = UnauthorizedFailure(
                    code = machineCode ?: "HTTP_401",
                ),
            )

            403 -> CheckoutErrorClassification(
                disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                failure = ForbiddenFailure(
                    code = machineCode ?: "HTTP_403",
                    challengeUrl = parsed?.challengeUrl?.takeIf { it.isNotBlank() },
                ),
            )

            404 -> CheckoutErrorClassification(
                disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                failure = NotFoundFailure(
                    code = machineCode ?: "HTTP_404",
                ),
            )

            409 -> when {
                isServiceJson && (
                    machineCode == "CHECKOUT_ROLLED_BACK" ||
                        machineCode == "CHECKOUT_ROLLBACK_PENDING"
                    ) -> {
                    val rolledBack = parsed?.rolledBack ?: (machineCode == "CHECKOUT_ROLLED_BACK")
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.KEY_SPENT,
                        failure = CheckoutRolledBackFailure(
                            orderNumber = orderNumber,
                            rolledBack = rolledBack,
                            replayed = parsed?.replayed == true,
                            reasonCategory = classifyRollbackReason(parsed?.reason),
                        ),
                        orderNumber = orderNumber,
                    )
                }

                isServiceJson && (
                    machineCode == "CHECKOUT_IN_PROGRESS" ||
                        machineCode == "IDEMPOTENCY_IN_PROGRESS"
                    ) -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                        failure = UnknownOutcomeFailure(code = machineCode),
                        orderNumber = orderNumber,
                    )
                }

                isServiceJson && machineCode == "MERCHANT_NOT_TRADING" -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                        failure = ConflictFailure(code = "MERCHANT_NOT_TRADING"),
                    )
                }

                else -> CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure(code = machineCode ?: "HTTP_409"),
                    orderNumber = orderNumber,
                )
            }

            413, 415 -> CheckoutErrorClassification(
                disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                failure = ValidationFailure(
                    code = machineCode ?: "HTTP_$statusCode",
                ),
            )

            422 -> when {
                isServiceJson && machineCode == "IDEMPOTENCY_KEY_REUSED" -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.KEY_REUSED,
                        failure = CheckoutKeyReusedFailure(orderNumber = orderNumber),
                        orderNumber = orderNumber,
                    )
                }

                isServiceJson && machineCode == "SHIPPING_ADDRESS_NOT_PLACED" -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                        failure = CheckoutAddressNotPlacedFailure(
                            reasonCode = parsed?.reason?.takeIf { it.isNotBlank() },
                        ),
                    )
                }

                isServiceJson && machineCode == "SHIPPING_TIER_NOT_ESTABLISHED" -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                        failure = CheckoutTierRefusedFailure(
                            code = "SHIPPING_TIER_NOT_ESTABLISHED",
                            requestedTier = parsed?.requestedTier?.takeIf { it.isNotBlank() },
                            availableTiers = parsed?.availableTiers.orEmpty().filter { it.isNotBlank() }.toImmutableList(),
                        ),
                    )
                }

                else -> CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = ValidationFailure(
                        code = machineCode ?: "HTTP_422",
                        field = parsed?.field?.takeIf { it.isNotBlank() },
                    ),
                )
            }

            429 -> if (isServiceJson && machineCode == "WAITING_ROOM_QUEUED") {
                val pollSeconds = (
                    parsed?.pollAfterSeconds
                        ?: retryAfterHeaderSeconds
                        ?: NetworkPolicy.DEFAULT_WAITING_ROOM_POLL_SECONDS
                    ).coerceAtLeast(1)
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = CheckoutWaitingRoomFailure(
                        position = parsed?.position,
                        ahead = parsed?.ahead,
                        totalQueued = parsed?.totalQueued,
                        pollAfterSeconds = pollSeconds,
                    ),
                )
            } else {
                val delaySeconds = parsed?.retryAfterSeconds
                    ?: retryAfterHeaderSeconds
                    ?: NetworkPolicy.DEFAULT_RETRY_AFTER_SECONDS
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE,
                    failure = RateLimitedFailure(retryAfterSeconds = delaySeconds),
                )
            }

            500 -> CheckoutErrorClassification(
                disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                failure = UnknownOutcomeFailure(code = machineCode ?: "HTTP_500"),
                orderNumber = orderNumber,
            )

            502 -> when {
                isServiceJson && machineCode != null && machineCode in ORDER_SERVER_FAULT_502_CODES -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                        failure = UnavailableFailure(
                            code = machineCode,
                            retryAfterSeconds = null,
                        ),
                    )
                }

                isServiceJson && machineCode == "IDENTITY_FAILED" -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE,
                        failure = UnavailableFailure(
                            code = "IDENTITY_FAILED",
                            retryAfterSeconds = null,
                        ),
                    )
                }

                else -> CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure(
                        code = if (isServiceJson) {
                            machineCode ?: "HTTP_502"
                        } else {
                            "GATEWAY_502"
                        },
                    ),
                )
            }

            503 -> when {
                isServiceJson && machineCode == "CHECKOUT_DEPENDENCY_UNAVAILABLE" -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.KEY_SPENT,
                        failure = CheckoutRolledBackFailure(
                            orderNumber = orderNumber,
                            rolledBack = parsed?.rolledBack ?: true,
                            replayed = parsed?.replayed == true,
                            reasonCategory = CheckoutRollbackReasonCategory.DEPENDENCY_UNAVAILABLE,
                        ),
                        orderNumber = orderNumber,
                    )
                }

                isServiceJson && (
                    machineCode == "DATABASE_UNAVAILABLE" ||
                        machineCode == "API_UNAVAILABLE"
                    ) -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                        failure = UnknownOutcomeFailure(code = machineCode),
                        orderNumber = orderNumber,
                    )
                }

                isServiceJson && machineCode != null && machineCode in KEY_UNUSED_UNAVAILABLE_503_CODES -> {
                    CheckoutErrorClassification(
                        disposition = CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE,
                        failure = UnavailableFailure(
                            code = machineCode,
                            retryAfterSeconds = parsed?.retryAfterSeconds ?: retryAfterHeaderSeconds,
                        ),
                    )
                }

                else -> CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure(
                        code = if (isServiceJson) {
                            machineCode ?: "HTTP_503"
                        } else {
                            "GATEWAY_503"
                        },
                    ),
                )
            }

            else -> CheckoutErrorClassification(
                disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                failure = UnknownOutcomeFailure(
                    code = if (isServiceJson) {
                        machineCode ?: "HTTP_$statusCode"
                    } else {
                        "GATEWAY_$statusCode"
                    },
                ),
            )
        }
    }

    fun classifyRollbackReason(
        rawReason: String?,
    ): CheckoutRollbackReasonCategory {
        val normalized = rawReason?.trim()?.lowercase().orEmpty()
        return when {
            normalized.startsWith("voucher:") -> CheckoutRollbackReasonCategory.VOUCHER
            normalized.startsWith("flash sale") -> CheckoutRollbackReasonCategory.FLASH_SALE
            normalized.startsWith("stock for") -> CheckoutRollbackReasonCategory.STOCK
            normalized.startsWith("escrow:") -> CheckoutRollbackReasonCategory.ESCROW
            normalized.startsWith("fulfilment:") -> CheckoutRollbackReasonCategory.FULFILMENT
            else -> CheckoutRollbackReasonCategory.GENERAL
        }
    }

    companion object {
        private val ORDER_SERVER_FAULT_502_CODES = setOf(
            "SHIPPING_QUOTE_MALFORMED",
            "SHIPPING_FEE_CONTRADICTED",
            "ORDER_AMOUNTS_UNCHARGEABLE",
        )

        private val KEY_UNUSED_UNAVAILABLE_503_CODES = setOf(
            "CART_UNAVAILABLE",
            "CATALOG_UNAVAILABLE",
            "IDENTITY_UNAVAILABLE",
            "ADDRESS_LOOKUP_UNAVAILABLE",
            "SHIPPING_UNAVAILABLE",
            "PRICING_UNAVAILABLE",
            "FEATURE_DISABLED",
            "SESSION_STORE_UNAVAILABLE",
            "BOT_CHALLENGE_UNAVAILABLE",
        )
    }
}
