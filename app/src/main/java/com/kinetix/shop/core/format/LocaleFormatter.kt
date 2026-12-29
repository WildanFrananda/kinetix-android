package com.kinetix.shop.core.format

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale
import kotlin.math.roundToInt

object LocaleFormatter {
    private val minorDivisor = BigDecimal("100")

    fun formatMoney(
        amount: BigDecimal,
        currencyCode: String,
        locale: Locale = Locale.getDefault(),
    ): String {
        val normalizedCode = currencyCode.trim().uppercase(Locale.ROOT)
        if (normalizedCode == "IDR") {
            val numberFormatter = NumberFormat.getNumberInstance(locale)
            val isWhole = amount.stripTrailingZeros().scale() <= 0
            numberFormatter.minimumFractionDigits = if (isWhole) 0 else 2
            numberFormatter.maximumFractionDigits = if (isWhole) 0 else 2
            return "Rp ${numberFormatter.format(amount)}"
        }
        return try {
            val currency = Currency.getInstance(normalizedCode)
            val formatter = NumberFormat.getCurrencyInstance(locale)
            formatter.currency = currency
            formatter.minimumFractionDigits = currency.defaultFractionDigits.coerceAtLeast(0)
            formatter.maximumFractionDigits = currency.defaultFractionDigits.coerceAtLeast(0)
            formatter.format(amount)
        } catch (_: IllegalArgumentException) {
            val numberFormatter = NumberFormat.getNumberInstance(locale)
            numberFormatter.minimumFractionDigits = 0
            numberFormatter.maximumFractionDigits = 2
            "$normalizedCode ${numberFormatter.format(amount)}"
        }
    }

    fun formatMoney(
        amountString: String,
        currencyCode: String,
        locale: Locale = Locale.getDefault(),
    ): String {
        val parsed = amountString.trim().toBigDecimalOrNull() ?: return "$currencyCode $amountString"
        return formatMoney(
            amount = parsed,
            currencyCode = currencyCode,
            locale = locale,
        )
    }

    fun formatMinorMoney(
        amountMinor: Long,
        currencyCode: String,
        locale: Locale = Locale.getDefault(),
    ): String {
        val majorAmount = BigDecimal.valueOf(amountMinor)
            .divide(minorDivisor, 2, RoundingMode.HALF_UP)
        return formatMoney(
            amount = majorAmount,
            currencyCode = currencyCode,
            locale = locale,
        )
    }

    fun formatMinorMoney(
        amountMinorString: String,
        currencyCode: String,
        locale: Locale = Locale.getDefault(),
    ): String {
        val parsed = amountMinorString.trim().toBigDecimalOrNull()
            ?: return "$currencyCode $amountMinorString"
        val majorAmount = parsed.divide(minorDivisor, 2, RoundingMode.HALF_UP)
        return formatMoney(
            amount = majorAmount,
            currencyCode = currencyCode,
            locale = locale,
        )
    }

    fun formatIsoTimestamp(
        isoTimestamp: String,
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        return try {
            val instant = Instant.parse(isoTimestamp.trim())
            val formatter = DateTimeFormatter
                .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale)
                .withZone(zoneId)
            formatter.format(instant)
        } catch (_: DateTimeParseException) {
            isoTimestamp
        }
    }

    fun formatEpochSecondsTimestamp(
        epochSecondsText: String,
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val seconds = epochSecondsText.trim().toLongOrNull() ?: return epochSecondsText
        return try {
            val instant = Instant.ofEpochSecond(seconds)
            val formatter = DateTimeFormatter
                .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale)
                .withZone(zoneId)
            formatter.format(instant)
        } catch (_: Exception) {
            epochSecondsText
        }
    }

    fun formatCompactHex(
        value: String,
        prefixLength: Int = 8,
        suffixLength: Int = 6,
    ): String {
        val trimmed = value.trim()
        if (trimmed.length <= prefixLength + suffixLength + 1) {
            return trimmed
        }
        return "${trimmed.take(prefixLength)}…${trimmed.takeLast(suffixLength)}"
    }

    fun formatEpochMillisTime(
        epochMillis: Long,
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val instant = Instant.ofEpochMilli(epochMillis)
        val formatter = DateTimeFormatter
            .ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(locale)
            .withZone(zoneId)
        return formatter.format(instant)
    }

    fun formatEpochMillisDateTime(
        epochMillis: Long,
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val instant = Instant.ofEpochMilli(epochMillis)
        val formatter = DateTimeFormatter
            .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .withZone(zoneId)
        return formatter.format(instant)
    }

    fun formatCoordinates(
        latitude: Double,
        longitude: Double,
        locale: Locale = Locale.ROOT,
    ): String {
        return String.format(locale, "%.5f, %.5f", latitude, longitude)
    }

    fun formatSpeedKmh(
        speedKmh: Double,
        locale: Locale = Locale.getDefault(),
    ): String {
        val numberFormatter = NumberFormat.getNumberInstance(locale)
        numberFormatter.minimumFractionDigits = 1
        numberFormatter.maximumFractionDigits = 1
        return "${numberFormatter.format(speedKmh)} km/h"
    }

    fun formatHeadingDegrees(
        bearingDeg: Double,
    ): String {
        val normalized = ((bearingDeg % 360.0) + 360.0) % 360.0
        val rounded = normalized.roundToInt() % 360
        val cardinals = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = (((normalized + 22.5) / 45.0).toInt()) % 8
        return "$rounded\u00B0 ${cardinals[index]}"
    }
}
