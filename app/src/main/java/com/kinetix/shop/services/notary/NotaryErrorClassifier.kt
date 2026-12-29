package com.kinetix.shop.services.notary

import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotaryErrorClassifier @Inject constructor(
    private val errorParser: ApiErrorParser,
) {
    fun classify(
        statusCode: Int,
        rawErrorBody: String?,
        retryAfterSeconds: Int?,
    ): Failure? {
        val parsed = errorParser.parse(rawErrorBody)
        val rawCode = errorParser.extractErrorCode(parsed)
        val requestId = parsed?.traceId?.takeIf { it.isNotBlank() }
            ?: parsed?.requestId?.takeIf { it.isNotBlank() }

        return when (statusCode) {
            400 -> when (rawCode) {
                "invalid_epoch" -> ValidationFailure(
                    code = "INVALID_EPOCH",
                    requestId = requestId,
                )

                "invalid_reference" -> ValidationFailure(
                    code = "INVALID_REFERENCE",
                    requestId = requestId,
                )

                else -> null
            }

            404 -> when (rawCode) {
                "epoch_not_found" -> NotFoundFailure(
                    code = "EPOCH_NOT_FOUND",
                    requestId = requestId,
                )

                "no_evidence" -> NotFoundFailure(
                    code = "NO_EVIDENCE",
                    requestId = requestId,
                )

                else -> null
            }

            409 -> when (rawCode) {
                "epoch_not_final" -> ConflictFailure(
                    code = "EPOCH_NOT_FINAL",
                    requestId = requestId,
                )

                else -> null
            }

            410 -> ConflictFailure(
                code = "EPOCH_ABANDONED",
                requestId = requestId,
            )

            500 -> when (rawCode) {
                "disagreement" -> UnavailableFailure(
                    code = "NOTARY_DISAGREEMENT",
                    retryAfterSeconds = retryAfterSeconds,
                    requestId = requestId,
                )

                "internal" -> UnavailableFailure(
                    code = "NOTARY_INTERNAL",
                    retryAfterSeconds = retryAfterSeconds,
                    requestId = requestId,
                )

                else -> null
            }

            503 -> when (rawCode) {
                "identity_unavailable" -> UnavailableFailure(
                    code = "IDENTITY_UNAVAILABLE",
                    retryAfterSeconds = retryAfterSeconds,
                    requestId = requestId,
                )

                "signer_unavailable" -> UnavailableFailure(
                    code = "SIGNER_UNAVAILABLE",
                    retryAfterSeconds = retryAfterSeconds,
                    requestId = requestId,
                )

                "chain_unavailable" -> UnavailableFailure(
                    code = "CHAIN_UNAVAILABLE",
                    retryAfterSeconds = retryAfterSeconds,
                    requestId = requestId,
                )

                "unavailable" -> UnavailableFailure(
                    code = "NOTARY_UNAVAILABLE",
                    retryAfterSeconds = retryAfterSeconds,
                    requestId = requestId,
                )

                else -> null
            }

            else -> null
        }
    }
}
