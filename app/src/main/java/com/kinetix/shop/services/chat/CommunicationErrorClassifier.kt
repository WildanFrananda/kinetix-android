package com.kinetix.shop.services.chat

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommunicationErrorClassifier @Inject constructor(
    private val errorParser: ApiErrorParser,
) {
    fun classifyHttpError(
        statusCode: Int,
        rawErrorBody: String?,
        retryAfterSeconds: Int?,
    ): Failure? {
        val dto = errorParser.parse(rawErrorBody)
        val rawCode = errorParser.extractErrorCode(dto)
        if (rawCode != null) {
            classifyErrorCode(
                rawErrorCode = rawCode,
                retryAfterSeconds = retryAfterSeconds,
            )?.let { mapped ->
                return mapped
            }
        }
        return when (statusCode) {
            401 -> UnauthorizedFailure(code = "NOT_AUTHENTICATED")
            403 -> ForbiddenFailure(code = "CHAT_FORBIDDEN")
            404 -> NotFoundFailure(code = "CHAT_CONVERSATION_NOT_FOUND")
            429 -> RateLimitedFailure(
                retryAfterSeconds = retryAfterSeconds ?: NetworkPolicy.DEFAULT_RETRY_AFTER_SECONDS,
                code = "CHAT_RATE_LIMITED",
            )
            500, 502, 503, 504 -> UnavailableFailure(
                code = "CHAT_DEPENDENCY_UNAVAILABLE",
                retryAfterSeconds = retryAfterSeconds,
            )
            else -> null
        }
    }

    fun classifyCommandError(
        rawErrorCode: String?,
    ): Failure {
        return classifyErrorCode(
            rawErrorCode = rawErrorCode,
            retryAfterSeconds = null,
        ) ?: UnavailableFailure(
            code = "CHAT_COMMAND_REFUSED",
            retryAfterSeconds = null,
        )
    }

    fun mapCommandErrorMachineCode(
        rawErrorCode: String?,
    ): String {
        return when (rawErrorCode?.trim()?.lowercase()) {
            "malformed_input" -> "CHAT_MALFORMED_INPUT"
            "conversation_with_self" -> "CHAT_CONVERSATION_WITH_SELF"
            "not_authenticated" -> "NOT_AUTHENTICATED"
            "conversation_not_found",
            "not_a_participant" -> "CHAT_CONVERSATION_NOT_FOUND"
            "unknown_principal" -> "CHAT_UNKNOWN_PRINCIPAL"
            "message_not_found" -> "CHAT_MESSAGE_NOT_FOUND"
            "call_not_found" -> "VOICE_CALL_NOT_FOUND"
            "call_not_permitted" -> "CHAT_CALL_NOT_PERMITTED"
            "callee_busy" -> "VOICE_CALL_CALLEE_BUSY"
            "invalid_call_state" -> "VOICE_CALL_INVALID_STATE"
            "rate_limited" -> "CHAT_RATE_LIMITED"
            "corrupt_record" -> "CHAT_CORRUPT_RECORD"
            "dependency_unavailable" -> "CHAT_DEPENDENCY_UNAVAILABLE"
            else -> "CHAT_COMMAND_REFUSED"
        }
    }

    private fun classifyErrorCode(
        rawErrorCode: String?,
        retryAfterSeconds: Int?,
    ): Failure? {
        return when (rawErrorCode?.trim()?.lowercase()) {
            "malformed_input" -> ValidationFailure(code = "CHAT_MALFORMED_INPUT")
            "conversation_with_self" -> ValidationFailure(code = "CHAT_CONVERSATION_WITH_SELF")
            "not_authenticated" -> UnauthorizedFailure(code = "NOT_AUTHENTICATED")
            "call_not_permitted" -> ForbiddenFailure(code = "CHAT_CALL_NOT_PERMITTED")
            "conversation_not_found",
            "not_a_participant" -> NotFoundFailure(code = "CHAT_CONVERSATION_NOT_FOUND")
            "unknown_principal" -> NotFoundFailure(code = "CHAT_UNKNOWN_PRINCIPAL")
            "message_not_found" -> NotFoundFailure(code = "CHAT_MESSAGE_NOT_FOUND")
            "call_not_found" -> NotFoundFailure(code = "VOICE_CALL_NOT_FOUND")
            "callee_busy" -> ConflictFailure(code = "VOICE_CALL_CALLEE_BUSY")
            "invalid_call_state" -> ConflictFailure(code = "VOICE_CALL_INVALID_STATE")
            "rate_limited" -> RateLimitedFailure(
                retryAfterSeconds = retryAfterSeconds ?: NetworkPolicy.DEFAULT_RETRY_AFTER_SECONDS,
                code = "CHAT_RATE_LIMITED",
            )
            "corrupt_record" -> UnavailableFailure(
                code = "CHAT_CORRUPT_RECORD",
                retryAfterSeconds = null,
            )
            "dependency_unavailable" -> UnavailableFailure(
                code = "CHAT_DEPENDENCY_UNAVAILABLE",
                retryAfterSeconds = retryAfterSeconds,
            )
            else -> null
        }
    }
}
