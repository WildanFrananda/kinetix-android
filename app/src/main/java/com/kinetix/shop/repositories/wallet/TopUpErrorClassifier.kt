package com.kinetix.shop.repositories.wallet

import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.TopUpGatewayPendingFailure
import com.kinetix.shop.core.failure.TopUpGatewayRefusedFailure
import com.kinetix.shop.core.failure.TopUpLimitExceededFailure
import com.kinetix.shop.core.failure.TopUpNotCancellableFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.network.ApiErrorParser
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TopUpErrorClassifier @Inject constructor(
    private val errorParser: ApiErrorParser,
) {
    fun classifyCreateTopUpError(
        statusCode: Int,
        rawErrorBody: String?,
    ): Failure? {
        val parsed = errorParser.parse(rawErrorBody)
        val isServiceJson = errorParser.isServiceJsonError(parsed)
        val machineCode = errorParser.extractErrorCode(parsed)
        val referenceNumber = parsed?.referenceNumber?.takeIf { it.isNotBlank() }

        return when (statusCode) {
            403 -> if (isServiceJson && machineCode == null) {
                ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED")
            } else {
                null
            }

            409 -> if (isServiceJson) {
                ConflictFailure(code = "IDEMPOTENCY_KEY_REUSED")
            } else {
                null
            }

            422 -> if (
                machineCode == "TOP_UP_AMOUNT_BELOW_MINIMUM" ||
                machineCode == "TOP_UP_AMOUNT_ABOVE_LIMIT" ||
                machineCode == "WALLET_BALANCE_LIMIT_EXCEEDED" ||
                machineCode == "PENDING_TOP_UP_LIMIT_EXCEEDED"
            ) {
                TopUpLimitExceededFailure(
                    code = machineCode,
                    limitAmount = parsed?.limit?.takeIf { it.isNotBlank() },
                    referenceNumber = referenceNumber,
                )
            } else {
                null
            }

            502 -> if (isServiceJson && referenceNumber != null) {
                TopUpGatewayRefusedFailure(
                    referenceNumber = referenceNumber,
                )
            } else {
                UnknownOutcomeFailure(
                    code = if (isServiceJson) "HTTP_502" else "GATEWAY_502",
                )
            }

            503 -> if (isServiceJson && referenceNumber != null) {
                TopUpGatewayPendingFailure(
                    referenceNumber = referenceNumber,
                )
            } else {
                UnknownOutcomeFailure(
                    code = if (isServiceJson) "HTTP_503" else "GATEWAY_503",
                )
            }

            500, 504 -> UnknownOutcomeFailure(
                code = if (isServiceJson) "HTTP_$statusCode" else "GATEWAY_$statusCode",
            )

            else -> null
        }
    }

    fun classifyCancelTopUpError(
        statusCode: Int,
        rawErrorBody: String?,
    ): Failure? {
        val parsed = errorParser.parse(rawErrorBody)
        val isServiceJson = errorParser.isServiceJsonError(parsed)
        val machineCode = errorParser.extractErrorCode(parsed)
        val referenceNumber = parsed?.referenceNumber?.takeIf { it.isNotBlank() }
        val currentStatus = parsed?.status?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

        return when (statusCode) {
            403 -> if (isServiceJson && machineCode == null) {
                ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED")
            } else {
                null
            }

            404 -> if (isServiceJson) {
                NotFoundFailure(code = "TOP_UP_NOT_FOUND")
            } else {
                null
            }

            409 -> if (
                isServiceJson &&
                machineCode == "TOP_UP_NOT_CANCELLABLE" &&
                referenceNumber != null &&
                currentStatus != null
            ) {
                TopUpNotCancellableFailure(
                    referenceNumber = referenceNumber,
                    currentStatus = currentStatus,
                )
            } else {
                null
            }

            503 -> if (isServiceJson && referenceNumber != null) {
                UnavailableFailure(
                    code = "TOP_UP_CANCEL_UNAVAILABLE",
                    retryAfterSeconds = null,
                )
            } else {
                null
            }

            else -> null
        }
    }

    fun classifyWalletReadError(
        statusCode: Int,
        rawErrorBody: String?,
    ): Failure? {
        val parsed = errorParser.parse(rawErrorBody)
        val isServiceJson = errorParser.isServiceJsonError(parsed)
        if (!isServiceJson) {
            return null
        }

        val machineCode = errorParser.extractErrorCode(parsed)
        return when (statusCode) {
            403 -> if (machineCode == null) {
                ForbiddenFailure(code = "CUSTOMER_ROLE_REQUIRED")
            } else {
                null
            }

            404 -> NotFoundFailure(code = "TOP_UP_NOT_FOUND")
            else -> null
        }
    }
}
