package com.kinetix.shop.ui.screens.root

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.R
import com.kinetix.shop.ui.theme.KinetixTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppRootTopBarUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun topLevelModeDisplaysWordmarkAndTriggersWalletNavigation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var navigatedWallet = false

        composeRule.setContent {
            KinetixTheme {
                AppRootTopBar(
                    isTopLevelTab = true,
                    subScreenTitle = null,
                    canNavigateBack = false,
                    showUnfinishedTopUpBanner = false,
                    showUnfinishedCheckoutBanner = false,
                    onNavigateBack = {},
                    onNavigateToWallet = { navigatedWallet = true },
                    onNavigateToCheckout = {},
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.brand_wordmark)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.nav_back)).assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.nav_wallet)).performClick()
        assertTrue(navigatedWallet)
    }

    @Test
    fun subScreenModeDisplaysBackButtonTitleAndUnfinishedBanners() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var navigatedBack = false
        var navigatedWallet = false
        var navigatedCheckout = false

        composeRule.setContent {
            KinetixTheme {
                AppRootTopBar(
                    isTopLevelTab = false,
                    subScreenTitle = "Checkout",
                    canNavigateBack = true,
                    showUnfinishedTopUpBanner = true,
                    showUnfinishedCheckoutBanner = true,
                    onNavigateBack = { navigatedBack = true },
                    onNavigateToWallet = { navigatedWallet = true },
                    onNavigateToCheckout = { navigatedCheckout = true },
                )
            }
        }

        composeRule.onNodeWithText("Checkout").assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.wallet_unfinished_root_banner))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.checkout_unfinished_root_banner))
            .assertIsDisplayed()

        composeRule.onNodeWithContentDescription(context.getString(R.string.nav_back)).performClick()
        assertTrue(navigatedBack)

        val reviewButtons = composeRule.onAllNodesWithText(
            context.getString(R.string.wallet_unfinished_root_action),
        )
        reviewButtons.assertCountEquals(2)
        reviewButtons[0].performClick()
        assertTrue(navigatedWallet)

        reviewButtons[1].performClick()
        assertTrue(navigatedCheckout)
    }
}
