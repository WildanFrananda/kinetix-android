package com.kinetix.shop.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.text.DecimalFormatSymbols
import java.util.Locale

class ThousandsSeparatorVisualTransformation(
    private val locale: Locale = Locale.getDefault(),
) : VisualTransformation {
    override fun filter(
        text: AnnotatedString,
    ): TransformedText {
        val raw = text.text
        if (raw.length <= 3) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val separator = DecimalFormatSymbols.getInstance(locale).groupingSeparator
        val formatted = buildString(raw.length + raw.length / 3) {
            raw.forEachIndexed { index, ch ->
                if (index > 0 && (raw.length - index) % 3 == 0) {
                    append(separator)
                }
                append(ch)
            }
        }
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                if (clamped == 0) {
                    return 0
                }
                val totalGroupsBeforeEnd = (raw.length - 1) / 3
                val remainingAfter = raw.length - clamped
                val groupsAfter = if (remainingAfter == 0) 0 else (remainingAfter - 1) / 3
                val separatorsBefore = (totalGroupsBeforeEnd - groupsAfter).coerceAtLeast(0)
                return (clamped + separatorsBefore).coerceIn(0, formatted.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, formatted.length)
                var digitsCount = 0
                for (i in 0 until clamped) {
                    if (formatted[i] != separator) {
                        digitsCount += 1
                    }
                }
                return digitsCount.coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}
