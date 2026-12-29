package com.kinetix.shop.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.checkout.OrderItem
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.ui.theme.KinetixTheme
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrderSummaryCardUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersOrderNumberLocalizedTierStatusTotalAndTriggersClick() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var clicked = false
        val order = PlacedOrder(
            id = OrderId("019a0000-0000-7000-8000-000000000001"),
            orderNumber = OrderNumber("ORD-20261228-8AA3A287"),
            customerPrincipalId = PrincipalId("buyer-1"),
            merchantPrincipalId = PrincipalId("merchant-1"),
            driverPrincipalId = null,
            status = OrderStatus.COMPLETED,
            subtotal = BigDecimal("50000"),
            discountAmount = BigDecimal.ZERO,
            appliedVoucher = null,
            finalTotal = BigDecimal("59750"),
            shippingAddress = "Jalan Bangka I 1A, Jakarta Selatan",
            shippingServiceTier = "KINETIX_REGULAR",
            baseShippingFee = BigDecimal("9750"),
            shippingDiscount = BigDecimal.ZERO,
            finalShippingFee = BigDecimal("9750"),
            distanceKm = 2.05,
            shippingQuoteBasis = "DISTANCE_QUOTED",
            createdAt = "2026-12-28T05:00:00Z",
            items = persistentListOf(
                OrderItem(
                    id = "item-1",
                    productId = ProductSku("ELC-KB-RGB-TKL01"),
                    productTitle = "Mechanical Keyboard RGB TKL",
                    unitPrice = BigDecimal("50000"),
                    quantity = 1,
                    lineSubtotal = BigDecimal("50000"),
                    merchantStoreName = "Kinetix Official Store",
                ),
            ),
        )

        composeRule.setContent {
            KinetixTheme {
                OrderSummaryCard(
                    order = order,
                    onClick = { clicked = true },
                )
            }
        }

        composeRule.onNodeWithText("ORD-20261228-8AA3A287").assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.order_status_completed))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(
                context.getString(R.string.checkout_shipping_tier_regular),
                substring = true,
            )
            .assertIsDisplayed()
        composeRule.onNodeWithText("KINETIX_REGULAR", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Kinetix Official Store").assertIsDisplayed()
        composeRule
            .onNodeWithText(LocaleFormatter.formatMoney(BigDecimal("59750"), "IDR"))
            .assertIsDisplayed()

        composeRule.onNodeWithText("ORD-20261228-8AA3A287").performClick()
        assertTrue(clicked)
    }
}
