package com.kinetix.shop.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
class CheckoutOrderPlacedContentUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersReceiptAndInvokesNavigationCallbacks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var viewedOrder = false
        var continuedShopping = false
        var returnedToCart = false

        val order = PlacedOrder(
            id = OrderId("019a0000-0000-7000-8000-000000000001"),
            orderNumber = OrderNumber("ORD-20261228-7F3A9C1B"),
            customerPrincipalId = PrincipalId("buyer-1"),
            merchantPrincipalId = PrincipalId("merchant-1"),
            driverPrincipalId = null,
            status = OrderStatus.PAID,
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
                ),
            ),
        )

        composeRule.setContent {
            KinetixTheme {
                CheckoutOrderPlacedContent(
                    order = order,
                    remainingCart = null,
                    cartRefreshFailed = false,
                    onViewOrder = { viewedOrder = true },
                    onBackToCart = { returnedToCart = true },
                    onContinueShopping = { continuedShopping = true },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.checkout_completed_title)).assertIsDisplayed()
        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.checkout_completed_order_number_format,
                    "ORD-20261228-7F3A9C1B",
                )
            )
            .assertIsDisplayed()
        val expectedShippingLabel = context.getString(
            R.string.checkout_completed_shipping_label_format,
            context.getString(R.string.checkout_shipping_tier_regular),
        )
        composeRule.onNodeWithText(expectedShippingLabel).assertIsDisplayed()
        composeRule
            .onNodeWithText(LocaleFormatter.formatMoney(BigDecimal("59750"), "IDR"))
            .assertIsDisplayed()

        composeRule
            .onNodeWithText(context.getString(R.string.checkout_completed_view_order))
            .performScrollTo()
            .performClick()
        assertTrue(viewedOrder)

        composeRule
            .onNodeWithText(context.getString(R.string.checkout_completed_continue_shopping))
            .performScrollTo()
            .performClick()
        assertTrue(continuedShopping)

        composeRule
            .onNodeWithText(context.getString(R.string.checkout_back_to_cart))
            .performScrollTo()
            .performClick()
        assertTrue(returnedToCart)
    }
}
