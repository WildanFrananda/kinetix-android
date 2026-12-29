package com.kinetix.shop.models.notary

import androidx.compose.runtime.Immutable

@Immutable
class RawProofBytes(
    bytes: ByteArray,
    val sha256Hex: String,
) {
    private val payload: ByteArray = bytes.copyOf()

    val size: Int
        get() = payload.size

    fun toByteArray(): ByteArray {
        return payload.copyOf()
    }

    fun utf8Text(): String {
        return payload.toString(Charsets.UTF_8)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is RawProofBytes) {
            return false
        }
        return sha256Hex == other.sha256Hex && payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = payload.contentHashCode()
        result = 31 * result + sha256Hex.hashCode()
        return result
    }
}
