package com.kinetix.shop.services.review

import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import java.util.Locale
import java.util.UUID

object ReviewInputSanitizer {
    fun stripNulAndTrim(
        rawComment: String?,
    ): String? {
        if (rawComment == null) {
            return null
        }
        val cleaned = rawComment.replace("\u0000", "").trim()
        return cleaned.ifEmpty { null }
    }

    fun normalizeOrderUuid(
        orderId: OrderId,
    ): String? {
        val trimmed = orderId.value.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        return try {
            val parsed = UUID.fromString(trimmed)
            val normalized = trimmed.lowercase(Locale.ROOT)
            if (parsed.toString().lowercase(Locale.ROOT) == normalized) {
                normalized
            } else {
                null
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun productReviewTargetKey(
        principalId: PrincipalId,
        normalizedOrderUuid: String,
        productSku: ProductSku,
    ): String {
        return "${principalId.value}:PRODUCT:${normalizedOrderUuid.lowercase(Locale.ROOT)}:${productSku.value}"
    }

    fun driverRatingTargetKey(
        principalId: PrincipalId,
        normalizedOrderUuid: String,
    ): String {
        return "${principalId.value}:DRIVER:${normalizedOrderUuid.lowercase(Locale.ROOT)}"
    }
}
