package com.kinetix.shop.services.chat

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChatInputValidator @Inject constructor() {
    fun validateMessageBody(
        rawBody: String,
    ): Result<String> {
        val trimmed = trimCommunicationWhitespace(rawBody)
        if (trimmed.isEmpty()) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_MESSAGE_EMPTY))
        }
        val utf8Bytes = trimmed.toByteArray(StandardCharsets.UTF_8)
        if (utf8Bytes.size > NetworkPolicy.COMMUNICATION_MAX_MESSAGE_BODY_BYTES) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_MESSAGE_TOO_LONG))
        }
        if (!isPrintableWithLayout(utf8Bytes)) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_MESSAGE_INVALID_CHARS))
        }
        return Ok(trimmed)
    }

    fun validateClientRequestId(
        rawId: String,
    ): Boolean {
        val trimmed = trimCommunicationWhitespace(rawId)
        if (trimmed.isEmpty()) {
            return false
        }
        val bytes = trimmed.toByteArray(StandardCharsets.UTF_8)
        return bytes.size <= NetworkPolicy.COMMUNICATION_MAX_CLIENT_ID_LENGTH && bytes.all { byte ->
            val unsigned = byte.toInt() and 0xFF
            unsigned >= 0x20 && unsigned != 0x7F
        }
    }

    fun sanitizeClientIdSegment(
        rawSegment: String,
    ): String {
        val builder = StringBuilder(rawSegment.length)
        for (ch in rawSegment) {
            val code = ch.code
            val allowed = code in 0x21..0x7E && ch != '/' && ch != '+' && ch != '#'
            if (allowed) {
                builder.append(ch)
            }
        }
        return builder.toString()
    }

    private fun trimCommunicationWhitespace(
        raw: String,
    ): String {
        var start = 0
        var end = raw.length
        while (start < end && isCommunicationWhitespace(raw[start])) {
            start += 1
        }
        while (end > start && isCommunicationWhitespace(raw[end - 1])) {
            end -= 1
        }
        return raw.substring(start, end)
    }

    private fun isCommunicationWhitespace(
        ch: Char,
    ): Boolean {
        return ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r' || ch == '\u000B' || ch == '\u000C'
    }

    private fun isPrintableWithLayout(
        bytes: ByteArray,
    ): Boolean {
        return bytes.all { byte ->
            val unsigned = byte.toInt() and 0xFF
            unsigned == 0x09 || unsigned == 0x0A || (unsigned >= 0x20 && unsigned != 0x7F)
        }
    }
}
