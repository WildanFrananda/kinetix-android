package com.kinetix.shop.services.notary

import java.security.MessageDigest
import java.util.Locale
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

object RawJsonProofArrayExtractor {
    private val keyDecoder = Json { ignoreUnknownKeys = true }

    fun extractProofElements(
        rawResponseBytes: ByteArray,
    ): List<ByteArray>? {
        val len = rawResponseBytes.size
        var index = skipWhitespace(rawResponseBytes, 0)
        if (index >= len || rawResponseBytes[index] != '{'.code.toByte()) {
            return null
        }
        index = skipWhitespace(rawResponseBytes, index + 1)
        var extractedProofs: List<ByteArray>? = null

        if (index < len && rawResponseBytes[index] == '}'.code.toByte()) {
            return null
        }

        while (index < len) {
            if (rawResponseBytes[index] != '"'.code.toByte()) {
                return null
            }
            val keyEnd = skipString(rawResponseBytes, index)
            if (keyEnd < 0) {
                return null
            }
            val decodedKey = decodeJsonStringKey(rawResponseBytes, index, keyEnd) ?: return null
            index = skipWhitespace(rawResponseBytes, keyEnd)
            if (index >= len || rawResponseBytes[index] != ':'.code.toByte()) {
                return null
            }
            index = skipWhitespace(rawResponseBytes, index + 1)

            if (decodedKey == "proofs") {
                val arrayResult = extractArrayElements(rawResponseBytes, index) ?: return null
                extractedProofs = arrayResult.first
                index = arrayResult.second
            } else {
                index = skipValue(rawResponseBytes, index)
                if (index < 0) {
                    return null
                }
            }

            index = skipWhitespace(rawResponseBytes, index)
            if (index >= len) {
                return null
            }
            when (rawResponseBytes[index].toInt().toChar()) {
                ',' -> {
                    index = skipWhitespace(rawResponseBytes, index + 1)
                }

                '}' -> {
                    val afterClose = skipWhitespace(rawResponseBytes, index + 1)
                    if (afterClose != len) {
                        return null
                    }
                    return extractedProofs
                }

                else -> return null
            }
        }
        return null
    }

    fun sha256Hex(
        bytes: ByteArray,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val builder = StringBuilder(digest.size * 2)
        for (byte in digest) {
            builder.append(String.format(Locale.ROOT, "%02x", byte.toInt() and 0xFF))
        }
        return builder.toString()
    }

    private fun extractArrayElements(
        bytes: ByteArray,
        start: Int,
    ): Pair<List<ByteArray>, Int>? {
        val len = bytes.size
        var index = skipWhitespace(bytes, start)
        if (index >= len || bytes[index] != '['.code.toByte()) {
            return null
        }
        index = skipWhitespace(bytes, index + 1)
        val elements = mutableListOf<ByteArray>()
        if (index < len && bytes[index] == ']'.code.toByte()) {
            return elements to (index + 1)
        }
        while (index < len) {
            val elemStart = skipWhitespace(bytes, index)
            if (elemStart >= len) {
                return null
            }
            val elemEnd = skipValue(bytes, elemStart)
            if (elemEnd < 0) {
                return null
            }
            elements.add(bytes.copyOfRange(elemStart, elemEnd))
            index = skipWhitespace(bytes, elemEnd)
            if (index >= len) {
                return null
            }
            when (bytes[index].toInt().toChar()) {
                ',' -> {
                    index = skipWhitespace(bytes, index + 1)
                }

                ']' -> {
                    return elements to (index + 1)
                }

                else -> return null
            }
        }
        return null
    }

    private fun decodeJsonStringKey(
        bytes: ByteArray,
        start: Int,
        endExclusive: Int,
    ): String? {
        val rawLiteral = bytes.copyOfRange(start, endExclusive).toString(Charsets.UTF_8)
        return try {
            keyDecoder.decodeFromString(String.serializer(), rawLiteral)
        } catch (_: Exception) {
            null
        }
    }

    private fun skipValue(
        bytes: ByteArray,
        start: Int,
    ): Int {
        val index = skipWhitespace(bytes, start)
        if (index >= bytes.size) {
            return -1
        }
        return when (bytes[index].toInt().toChar()) {
            '"' -> skipString(bytes, index)
            '{' -> skipObject(bytes, index)
            '[' -> skipArray(bytes, index)
            't' -> matchLiteral(bytes, index, "true")
            'f' -> matchLiteral(bytes, index, "false")
            'n' -> matchLiteral(bytes, index, "null")
            '-', in '0'..'9' -> skipNumber(bytes, index)
            else -> -1
        }
    }

    private fun skipObject(
        bytes: ByteArray,
        start: Int,
    ): Int {
        val len = bytes.size
        var index = skipWhitespace(bytes, start + 1)
        if (index < len && bytes[index] == '}'.code.toByte()) {
            return index + 1
        }
        while (index < len) {
            if (bytes[index] != '"'.code.toByte()) {
                return -1
            }
            index = skipString(bytes, index)
            if (index < 0) {
                return -1
            }
            index = skipWhitespace(bytes, index)
            if (index >= len || bytes[index] != ':'.code.toByte()) {
                return -1
            }
            index = skipValue(bytes, index + 1)
            if (index < 0) {
                return -1
            }
            index = skipWhitespace(bytes, index)
            if (index >= len) {
                return -1
            }
            when (bytes[index].toInt().toChar()) {
                ',' -> index = skipWhitespace(bytes, index + 1)
                '}' -> return index + 1
                else -> return -1
            }
        }
        return -1
    }

    private fun skipArray(
        bytes: ByteArray,
        start: Int,
    ): Int {
        val len = bytes.size
        var index = skipWhitespace(bytes, start + 1)
        if (index < len && bytes[index] == ']'.code.toByte()) {
            return index + 1
        }
        while (index < len) {
            index = skipValue(bytes, index)
            if (index < 0) {
                return -1
            }
            index = skipWhitespace(bytes, index)
            if (index >= len) {
                return -1
            }
            when (bytes[index].toInt().toChar()) {
                ',' -> index = skipWhitespace(bytes, index + 1)
                ']' -> return index + 1
                else -> return -1
            }
        }
        return -1
    }

    private fun skipString(
        bytes: ByteArray,
        start: Int,
    ): Int {
        val len = bytes.size
        if (start >= len || bytes[start] != '"'.code.toByte()) {
            return -1
        }
        var index = start + 1
        while (index < len) {
            val current = bytes[index].toInt() and 0xFF
            if (current == '\\'.code) {
                index += 2
                if (index > len) {
                    return -1
                }
            } else if (current == '"'.code) {
                return index + 1
            } else if (current < 0x20) {
                return -1
            } else {
                index += 1
            }
        }
        return -1
    }

    private fun skipNumber(
        bytes: ByteArray,
        start: Int,
    ): Int {
        val len = bytes.size
        var index = start
        if (index < len && bytes[index] == '-'.code.toByte()) {
            index += 1
        }
        if (index >= len) {
            return -1
        }
        if (bytes[index] == '0'.code.toByte()) {
            index += 1
        } else if (isAsciiDigit(bytes[index])) {
            while (index < len && isAsciiDigit(bytes[index])) {
                index += 1
            }
        } else {
            return -1
        }
        if (index < len && bytes[index] == '.'.code.toByte()) {
            index += 1
            val fracStart = index
            while (index < len && isAsciiDigit(bytes[index])) {
                index += 1
            }
            if (index == fracStart) {
                return -1
            }
        }
        if (index < len && (bytes[index] == 'e'.code.toByte() || bytes[index] == 'E'.code.toByte())) {
            index += 1
            if (index < len && (bytes[index] == '+'.code.toByte() || bytes[index] == '-'.code.toByte())) {
                index += 1
            }
            val expStart = index
            while (index < len && isAsciiDigit(bytes[index])) {
                index += 1
            }
            if (index == expStart) {
                return -1
            }
        }
        return index
    }

    private fun matchLiteral(
        bytes: ByteArray,
        start: Int,
        literal: String,
    ): Int {
        if (start + literal.length > bytes.size) {
            return -1
        }
        for (offset in literal.indices) {
            if (bytes[start + offset] != literal[offset].code.toByte()) {
                return -1
            }
        }
        return start + literal.length
    }

    private fun skipWhitespace(
        bytes: ByteArray,
        start: Int,
    ): Int {
        var index = start
        val len = bytes.size
        while (index < len) {
            val ch = bytes[index].toInt() and 0xFF
            if (ch == 0x20 || ch == 0x09 || ch == 0x0A || ch == 0x0D) {
                index += 1
            } else {
                break
            }
        }
        return index
    }

    private fun isAsciiDigit(
        byte: Byte,
    ): Boolean {
        val code = byte.toInt() and 0xFF
        return code in '0'.code..'9'.code
    }
}
