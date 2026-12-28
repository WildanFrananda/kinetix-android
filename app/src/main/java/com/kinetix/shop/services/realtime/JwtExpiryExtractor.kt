package com.kinetix.shop.services.realtime

import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Singleton
class JwtExpiryExtractor @Inject constructor(
    private val json: Json,
) {
    fun extractExpiryEpochSeconds(
        accessToken: String,
    ): Long? {
        val segments = accessToken.split('.')
        if (segments.size < 2 || segments[1].isBlank()) {
            return null
        }

        return try {
            val decodedBytes = Base64.getUrlDecoder().decode(segments[1])
            val payload = String(decodedBytes, StandardCharsets.UTF_8)
            val parsed = json.parseToJsonElement(payload) as? JsonObject ?: return null
            parsed["exp"]?.jsonPrimitive?.longOrNull
        } catch (_: Exception) {
            null
        }
    }
}
