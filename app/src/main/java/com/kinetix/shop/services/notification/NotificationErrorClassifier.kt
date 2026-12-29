package com.kinetix.shop.services.notification

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationErrorClassifier @Inject constructor(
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
                "INVALID_DEVICE_TOKEN" -> ValidationFailure(
                    code = "INVALID_DEVICE_TOKEN",
                    requestId = requestId,
                )

                "INVALID_PLATFORM" -> ValidationFailure(
                    code = "INVALID_PLATFORM",
                    requestId = requestId,
                )

                "INVALID_NONCE" -> ValidationFailure(
                    code = "INVALID_NONCE",
                    requestId = requestId,
                )

                "MALFORMED_BODY" -> ValidationFailure(
                    code = "MALFORMED_BODY",
                    requestId = requestId,
                )

                else -> null
            }

            413 -> ValidationFailure(
                code = "BODY_TOO_LARGE",
                requestId = requestId,
            )

            422 -> when (rawCode) {
                "ADDRESS_GONE" -> ValidationFailure(
                    code = "ADDRESS_GONE",
                    requestId = requestId,
                )

                "VERIFICATION_FAILED" -> ValidationFailure(
                    code = "VERIFICATION_FAILED",
                    requestId = requestId,
                )

                "VERIFICATION_NOT_PENDING" -> ValidationFailure(
                    code = "VERIFICATION_NOT_PENDING",
                    requestId = requestId,
                )

                else -> null
            }

            429 -> {
                val delaySeconds = (retryAfterSeconds ?: NetworkPolicy.DEFAULT_RETRY_AFTER_SECONDS)
                    .coerceAtLeast(1)
                when (rawCode) {
                    "VERIFICATION_ALREADY_PENDING" -> RateLimitedFailure(
                        retryAfterSeconds = delaySeconds,
                        requestId = requestId,
                        code = "VERIFICATION_ALREADY_PENDING",
                    )

                    "VERIFICATION_LIMIT_REACHED" -> RateLimitedFailure(
                        retryAfterSeconds = delaySeconds,
                        requestId = requestId,
                        code = "VERIFICATION_LIMIT_REACHED",
                    )

                    else -> null
                }
            }

            502 -> when (rawCode) {
                "SENDER_REJECTED" -> ConflictFailure(
                    code = "SENDER_REJECTED",
                    requestId = requestId,
                )

                else -> null
            }

            503 -> when (rawCode) {
                "SENDER_UNAVAILABLE" -> UnavailableFailure(
                    code = "SENDER_UNAVAILABLE",
                    retryAfterSeconds = retryAfterSeconds,
                    requestId = requestId,
                )

                "STORE_UNAVAILABLE" -> UnavailableFailure(
                    code = "STORE_UNAVAILABLE",
                    retryAfterSeconds = retryAfterSeconds,
                    requestId = requestId,
                )

                "TOKEN_UNVERIFIABLE" -> UnavailableFailure(
                    code = "TOKEN_UNVERIFIABLE",
                    retryAfterSeconds = retryAfterSeconds,
                    requestId = requestId,
                )

                else -> null
            }

            else -> null
        }
    }
}
