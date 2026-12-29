package com.kinetix.shop.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.wallet.TopUpHistoryItem
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.ui.theme.KinetixTheme
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WalletTopUpHistoryCardUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersBankMethodBadgeReferenceAndFormattedAmount() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val item = TopUpHistoryItem(
            referenceNumber = TopUpReference("TOPUP-20261228-0001"),
            status = TopUpStatus.SUCCESS,
            amount = BigDecimal("100000"),
            adminFee = BigDecimal("4500"),
            totalAmount = BigDecimal("104500"),
            paymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
            bank = VirtualAccountBank.BCA,
            createdAt = "2026-12-28T05:00:00Z",
        )

        composeRule.setContent {
            KinetixTheme {
                WalletTopUpHistoryCard(item = item)
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.wallet_method_va_bank_format, "BCA"))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.wallet_status_success))
            .assertIsDisplayed()
        composeRule.onNodeWithText("TOPUP-20261228-0001").assertIsDisplayed()
        composeRule
            .onNodeWithText(LocaleFormatter.formatMoney(BigDecimal("100000"), "IDR"))
            .assertIsDisplayed()
    }
}
