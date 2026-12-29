package com.kinetix.shop.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.catalog.ProductSummary
import com.kinetix.shop.models.catalog.StockStatus
import com.kinetix.shop.models.ids.CategorySlug
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.ui.theme.KinetixTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProductSummaryCardUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersTitleStorePriceStockAndTriggersClick() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var clicked = false
        val item = ProductSummary(
            id = 1L,
            sku = ProductSku("SKU-AUDIO-1"),
            title = "Studio Monitor Headphones",
            categoryName = "Audio",
            categorySlug = CategorySlug("audio"),
            price = "890000",
            currency = "IDR",
            imageUrl = "",
            merchantPrincipalId = PrincipalId("merchant-1"),
            merchantStoreName = "Kinetix Sound Lab",
            weightGrams = 350,
            availableStock = 14,
            stockStatus = StockStatus.IN_STOCK,
        )

        composeRule.setContent {
            KinetixTheme {
                ProductSummaryCard(
                    item = item,
                    onClick = { clicked = true },
                )
            }
        }

        composeRule.onNodeWithText("AUDIO").assertIsDisplayed()
        composeRule.onNodeWithText("Studio Monitor Headphones").assertIsDisplayed()
        composeRule.onNodeWithText("Kinetix Sound Lab").assertIsDisplayed()
        composeRule
            .onNodeWithText(LocaleFormatter.formatMoney("890000", "IDR"))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.stock_available_with_count, 14))
            .assertIsDisplayed()

        composeRule.onNodeWithText("Studio Monitor Headphones").performClick()
        assertTrue(clicked)
    }

    @Test
    fun rendersOutOfStockLabelWhenInventoryDepleted() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val item = ProductSummary(
            id = 2L,
            sku = ProductSku("SKU-AUDIO-2"),
            title = "Closed-Back Studio Monitor",
            categoryName = "Audio",
            categorySlug = CategorySlug("audio"),
            price = "640000",
            currency = "IDR",
            imageUrl = "",
            merchantPrincipalId = PrincipalId("merchant-1"),
            merchantStoreName = null,
            weightGrams = 310,
            availableStock = 0,
            stockStatus = StockStatus.OUT_OF_STOCK,
        )

        composeRule.setContent {
            KinetixTheme {
                ProductSummaryCard(
                    item = item,
                    onClick = {},
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.stock_out_of_stock))
            .assertIsDisplayed()
    }
}
