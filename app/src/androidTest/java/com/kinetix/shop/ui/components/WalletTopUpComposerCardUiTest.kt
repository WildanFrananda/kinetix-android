package com.kinetix.shop.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.wallet.TopUpAdminFeeType
import com.kinetix.shop.models.wallet.TopUpMethodPolicy
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.ui.theme.KinetixTheme
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WalletTopUpComposerCardUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clickingPresetMethodAndSubmitTriggersCallbacksAndShowsFeePreview() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var chosenPreset: Long? = null
        var chosenMethod: TopUpPaymentMethod? = null
        var chosenBank: VirtualAccountBank? = null
        var submitted = false

        composeRule.setContent {
            KinetixTheme {
                WalletTopUpComposerCard(
                    amountInput = "100000",
                    selectedMethod = TopUpPaymentMethod.MIDTRANS_VA,
                    selectedBank = VirtualAccountBank.BCA,
                    policy = samplePolicy(activePendingCount = 0L),
                    activePendingCount = 0,
                    isTopUpEnabled = true,
                    isLedgerAvailable = true,
                    isSubmitting = false,
                    onAmountChanged = {},
                    onSelectPresetAmount = { chosenPreset = it },
                    onSelectMethod = { chosenMethod = it },
                    onSelectBank = { chosenBank = it },
                    onSubmit = { submitted = true },
                )
            }
        }

        composeRule
            .onNodeWithText(LocaleFormatter.formatMoney(BigDecimal("104500"), "IDR"))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(LocaleFormatter.formatMoney(BigDecimal("4500"), "IDR"))
            .assertIsDisplayed()

        composeRule.onNodeWithText(context.getString(R.string.wallet_preset_250k)).performClick()
        assertEquals(250_000L, chosenPreset)

        composeRule.onNodeWithText(VirtualAccountBank.BNI.wireName).performClick()
        assertEquals(VirtualAccountBank.BNI, chosenBank)

        composeRule.onNodeWithText(context.getString(R.string.wallet_method_qris)).performClick()
        assertEquals(TopUpPaymentMethod.MIDTRANS_QRIS, chosenMethod)

        composeRule.onNodeWithText(context.getString(R.string.wallet_create_topup_idle)).performClick()
        assertTrue(submitted)
    }

    @Test
    fun disablesSubmitAndShowsNoticeWhenPendingSlotFull() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        composeRule.setContent {
            KinetixTheme {
                WalletTopUpComposerCard(
                    amountInput = "100000",
                    selectedMethod = TopUpPaymentMethod.MIDTRANS_VA,
                    selectedBank = VirtualAccountBank.BCA,
                    policy = samplePolicy(activePendingCount = 1L),
                    activePendingCount = 1,
                    isTopUpEnabled = true,
                    isLedgerAvailable = true,
                    isSubmitting = false,
                    onAmountChanged = {},
                    onSelectPresetAmount = {},
                    onSelectMethod = {},
                    onSelectBank = {},
                    onSubmit = {},
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.wallet_pending_slot_full_notice))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.wallet_create_topup_idle))
            .assertIsNotEnabled()
    }

    private fun samplePolicy(
        activePendingCount: Long,
    ): TopUpPolicy {
        return TopUpPolicy(
            currency = "IDR",
            maximumAmount = BigDecimal("2000000"),
            maximumWalletBalance = BigDecimal("2000000"),
            maximumPendingCount = 1,
            activePendingCount = activePendingCount,
            activePendingReferenceNumber = null,
            methods = persistentMapOf(
                TopUpPaymentMethod.MIDTRANS_VA to TopUpMethodPolicy(
                    method = TopUpPaymentMethod.MIDTRANS_VA,
                    minimumAmount = BigDecimal("20000"),
                    adminFeeType = TopUpAdminFeeType.FLAT,
                    adminFeeAmount = BigDecimal("4500"),
                    adminFeeBps = 0,
                    expiryMinutes = 120,
                    supportedBanks = persistentListOf(
                        VirtualAccountBank.BCA,
                        VirtualAccountBank.BNI,
                    ),
                ),
            ),
        )
    }
}
