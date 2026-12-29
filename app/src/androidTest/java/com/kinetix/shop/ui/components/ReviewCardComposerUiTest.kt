package com.kinetix.shop.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.R
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.state.review.ReviewDraftState
import com.kinetix.shop.ui.theme.KinetixTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReviewCardComposerUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun selectingStarAndSubmittingTriggersCallbacks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var chosenRating: Int? = null
        var submitted = false

        composeRule.setContent {
            KinetixTheme {
                ReviewCardComposer(
                    title = "Mechanical Keyboard RGB TKL",
                    subtitle = "ELC-KB-RGB-TKL01",
                    submitButtonLabel = "Submit Product Review",
                    record = null,
                    draft = ReviewDraftState(
                        rating = 4,
                        comment = "Great keyboard",
                    ),
                    onSelectRating = { chosenRating = it },
                    onCommentChanged = {},
                    onSubmit = { submitted = true },
                )
            }
        }

        val fiveStarDescription = context.resources.getQuantityString(
            R.plurals.review_star_option_accessibility_format,
            5,
            5,
            NetworkPolicy.MAX_REVIEW_RATING,
        )
        composeRule.onNodeWithContentDescription(fiveStarDescription).performClick()
        assertEquals(5, chosenRating)

        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.review_comment_counter_format,
                    14,
                    NetworkPolicy.MAX_REVIEW_COMMENT_LENGTH,
                )
            )
            .assertIsDisplayed()

        composeRule.onNodeWithText("Submit Product Review").performClick()
        assertTrue(submitted)
    }

    @Test
    fun confirmedRecordRendersReceiptBadgeAndHidesSubmitAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val record = SubmittedReviewRecord(
            targetKey = "buyer-1:DRIVER:order-1",
            principalId = PrincipalId("buyer-1"),
            orderId = OrderId("019a0000-0000-7000-8000-000000000001"),
            targetType = ReviewTargetType.DRIVER_RATING,
            productSku = ProductSku("ELC-KB-RGB-TKL01"),
            reviewId = ReviewId("01a1be0c-6f2d-7c3a-9b1e-4d5f6a7b9f56"),
            rating = 5,
            comment = "Arrived on time",
            syncStatus = ReviewSyncStatus.CONFIRMED,
            lastErrorCode = null,
            createdAtEpochSeconds = 1_700_000_000L,
            updatedAtEpochSeconds = 1_700_000_000L,
        )

        composeRule.setContent {
            KinetixTheme {
                ReviewCardComposer(
                    title = "Delivery Courier",
                    subtitle = null,
                    submitButtonLabel = "Submit Courier Rating",
                    record = record,
                    draft = ReviewDraftState(rating = 5),
                    onSelectRating = {},
                    onCommentChanged = {},
                    onSubmit = {},
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.review_status_confirmed_badge))
            .assertIsDisplayed()
        composeRule.onNodeWithText("Arrived on time").assertIsDisplayed()
        composeRule.onNodeWithText("Submit Courier Rating").assertDoesNotExist()
    }
}
