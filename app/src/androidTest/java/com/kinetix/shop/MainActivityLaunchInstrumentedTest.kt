package com.kinetix.shop

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityLaunchInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchesMainActivityWithHiltGraphAndNavigatesBetweenHomeAndSearchTabs() {
        val homeLabel = composeRule.activity.getString(R.string.nav_home)
        val searchLabel = composeRule.activity.getString(R.string.nav_search)
        val searchHint = composeRule.activity.getString(R.string.search_field_label)

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText(homeLabel).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(homeLabel).assertIsDisplayed()
        composeRule.onNodeWithText(searchLabel).assertIsDisplayed()

        composeRule.onNodeWithText(searchLabel).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(searchHint).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(searchHint).assertIsDisplayed()

        composeRule.onNodeWithText(homeLabel).performClick()
        composeRule.onNodeWithText(homeLabel).assertIsDisplayed()
    }
}
