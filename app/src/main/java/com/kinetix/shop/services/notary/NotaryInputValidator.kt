package com.kinetix.shop.services.notary

import com.kinetix.shop.core.config.NetworkPolicy

object NotaryInputValidator {
    private val positiveEpochRegex = Regex("^[1-9][0-9]*$")
    private val unsafeFileCharRegex = Regex("[^A-Za-z0-9._-]")

    fun normalizeAndValidateEpoch(
        raw: String,
    ): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        if (trimmed == "latest" || trimmed == "0") {
            return trimmed
        }
        if (!positiveEpochRegex.matches(trimmed)) {
            return null
        }
        return if (trimmed.toLongOrNull() != null) trimmed else null
    }

    fun normalizeAndValidateReference(
        raw: String,
    ): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        if (trimmed.contains('\u0000')) {
            return null
        }
        if (trimmed.toByteArray(Charsets.UTF_8).size > NetworkPolicy.NOTARY_MAX_REFERENCE_UTF8_BYTES) {
            return null
        }
        return trimmed
    }

    fun sanitizeFileNameToken(
        raw: String,
        maxLength: Int = 48,
    ): String {
        val cleaned = unsafeFileCharRegex.replace(raw.trim(), "_")
            .trim('_')
            .take(maxLength)
        return cleaned.ifEmpty { "proof" }
    }
}
