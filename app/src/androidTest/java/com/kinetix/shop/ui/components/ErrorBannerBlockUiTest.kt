package com.kinetix.shop.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.R
import com.kinetix.shop.core.failure.NetworkFailure
import com.kinetix.shop.ui.theme.KinetixTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ErrorBannerBlockUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersLocalizedFailureAndInvokesRetryAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var retried = false

        composeRule.setContent {
            KinetixTheme {
                ErrorBannerBlock(
                    failure = NetworkFailure(),
                    onRetry = { retried = true },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.error_network)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.action_retry)).performClick()
        assertTrue(retried)
    }

    @Test
    fun hidesRetryButtonWhenCallbackIsNull() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        composeRule.setContent {
            KinetixTheme {
                ErrorBannerBlock(
                    failure = NetworkFailure(),
                    onRetry = null,
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.error_network)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.action_retry)).assertDoesNotExist()
    }
}
