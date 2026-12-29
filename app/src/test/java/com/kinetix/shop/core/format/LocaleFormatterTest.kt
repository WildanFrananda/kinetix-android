package com.kinetix.shop.core.format

import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocaleFormatterTest {
    @Test
    fun formatsIdrAndUsdCurrencyAmountsAccordingToLocale() {
        val indonesianLocale = Locale.forLanguageTag("id-ID")
        val idrFormatted = LocaleFormatter.formatMoney(
            amountString = "89000.00",
            currencyCode = "IDR",
            locale = indonesianLocale,
        )
        assertEquals("Rp 89.000", idrFormatted)

        val usIdrFormatted = LocaleFormatter.formatMoney(
            amountString = "50000",
            currencyCode = "IDR",
            locale = Locale.US,
        )
        assertEquals("Rp 50,000", usIdrFormatted)

        val minorFormatted = LocaleFormatter.formatMinorMoney(
            amountMinor = 8_900_000L,
            currencyCode = "IDR",
            locale = indonesianLocale,
        )
        assertEquals(idrFormatted, minorFormatted)

        val usdFormatted = LocaleFormatter.formatMoney(
            amountString = "149.99",
            currencyCode = "USD",
            locale = Locale.US,
        )
        assertEquals("$149.99", usdFormatted)
    }

    @Test
    fun formatsValidIsoTimestampAndPreservesUnparseableStrings() {
        val formatted = LocaleFormatter.formatIsoTimestamp(
            isoTimestamp = "2026-11-22T09:30:00Z",
            locale = Locale.US,
            zoneId = ZoneOffset.UTC,
        )
        assertNotEquals("2026-11-22T09:30:00Z", formatted)
        assertTrue(formatted.contains("2026"))

        val rawFallback = LocaleFormatter.formatIsoTimestamp(
            isoTimestamp = "2026-10-23 10:15:00",
            locale = Locale.US,
            zoneId = ZoneOffset.UTC,
        )
        assertEquals("2026-10-23 10:15:00", rawFallback)
    }

    @Test
    fun formatsTrackingHeadingSpeedCoordinatesAndEpochTime() {
        assertEquals("88\u00B0 E", LocaleFormatter.formatHeadingDegrees(87.5))
        assertEquals("0\u00B0 N", LocaleFormatter.formatHeadingDegrees(360.0))
        assertEquals("270\u00B0 W", LocaleFormatter.formatHeadingDegrees(-90.0))
        assertEquals("21.6 km/h", LocaleFormatter.formatSpeedKmh(21.6, Locale.US))
        assertEquals("-6.17810, 106.82350", LocaleFormatter.formatCoordinates(-6.1781, 106.8235))

        val formattedTime = LocaleFormatter.formatEpochMillisTime(
            epochMillis = 1_700_000_000_000L,
            locale = Locale.US,
            zoneId = ZoneOffset.UTC,
        )
        assertTrue(formattedTime.isNotBlank())

        assertEquals(
            "Rp 150.000",
            LocaleFormatter.formatMinorMoney(
                amountMinorString = "15000000",
                currencyCode = "IDR",
                locale = Locale.forLanguageTag("id-ID"),
            ),
        )
        assertTrue(
            LocaleFormatter.formatEpochSecondsTimestamp(
                epochSecondsText = "1792627200",
                locale = Locale.US,
                zoneId = ZoneOffset.UTC,
            ).contains("2026"),
        )
        assertEquals(
            "0x2c0749…0268",
            LocaleFormatter.formatCompactHex(
                value = "0x2c07490320a82afe293e3576a8cca22b2cf977e216225260a25fe61101e50268",
                prefixLength = 8,
                suffixLength = 4,
            ),
        )
    }
}
