package com.kinetix.shop.services.review

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.ReviewAlreadySubmittedFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReviewWriteErrorClassifier @Inject constructor(
    private val errorParser: ApiErrorParser,
) {
    fun classify(
        statusCode: Int,
        rawErrorBody: String?,
        retryAfterSeconds: Int?,
    ): Failure? {
        val parsed = errorParser.parse(rawErrorBody)
        val requestId = parsed?.traceId?.takeIf { it.isNotBlank() }
            ?: parsed?.requestId?.takeIf { it.isNotBlank() }

        return when (statusCode) {
            409 -> {
                val existingReviewId = parsed?.reviewId?.trim()?.takeIf { it.isNotEmpty() }
                ReviewAlreadySubmittedFailure(
                    existingReviewId = existingReviewId,
                    requestId = requestId,
                )
            }

            422 -> {
                val code = errorParser.extractErrorCode(parsed) ?: "VALIDATION_FAILED"
                ValidationFailure(
                    code = code,
                    field = parsed?.field,
                    requestId = requestId,
                )
            }

            else -> null
        }
    }
}
