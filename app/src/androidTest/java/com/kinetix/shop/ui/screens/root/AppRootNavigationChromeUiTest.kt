package com.kinetix.shop.ui.screens.root

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
class AppRootNavigationChromeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bottomBarDispatchesAllTopLevelTabSelections() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var homeSelected = false
        var searchSelected = false
        var cartSelected = false
        var profileSelected = false

        composeRule.setContent {
            KinetixTheme {
                AppRootNavigationChrome(
                    isRail = false,
                    isSignedIn = true,
                    isOnHome = true,
                    isOnSearch = false,
                    isOnCart = false,
                    isOnProfile = false,
                    onSelectHome = { homeSelected = true },
                    onSelectSearch = { searchSelected = true },
                    onSelectCart = { cartSelected = true },
                    onSelectProfile = { profileSelected = true },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.nav_home)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.nav_search)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.nav_cart)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.nav_profile)).performClick()

        assertTrue(homeSelected)
        assertTrue(searchSelected)
        assertTrue(cartSelected)
        assertTrue(profileSelected)
    }

    @Test
    fun navigationRailShowsSignInLabelWhenSignedOut() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var signInSelected = false

        composeRule.setContent {
            KinetixTheme {
                AppRootNavigationChrome(
                    isRail = true,
                    isSignedIn = false,
                    isOnHome = true,
                    isOnSearch = false,
                    isOnCart = false,
                    isOnProfile = false,
                    onSelectHome = {},
                    onSelectSearch = {},
                    onSelectCart = {},
                    onSelectProfile = { signInSelected = true },
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.nav_sign_in)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.nav_sign_in)).performClick()
        assertTrue(signInSelected)
    }
}
