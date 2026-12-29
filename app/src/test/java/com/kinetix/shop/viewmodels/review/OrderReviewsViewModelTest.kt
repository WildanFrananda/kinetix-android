package com.kinetix.shop.viewmodels.review

import androidx.lifecycle.SavedStateHandle
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.fakes.FakeOrderRepository
import com.kinetix.shop.fakes.FakeReviewRepository
import com.kinetix.shop.models.checkout.OrderItem
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.review.ReviewSubmissionConfirmed
import com.kinetix.shop.models.review.ReviewSubmissionQueued
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.state.review.OrderReviewsLoadedUiState
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrderReviewsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val orderId = OrderId("8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a")
    private val skuOne = ProductSku("KOPI-1")
    private val skuTwo = ProductSku("GULA-2")

    private fun order(
        status: OrderStatus = OrderStatus.DELIVERED,
        driverPrincipalId: PrincipalId? = PrincipalId("driver-1"),
    ): PlacedOrder {
        return PlacedOrder(
            id = orderId,
            orderNumber = OrderNumber("ORD-2026-4812"),
            customerPrincipalId = PrincipalId("buyer-1"),
            merchantPrincipalId = PrincipalId("merchant-1"),
            driverPrincipalId = driverPrincipalId,
            status = status,
            subtotal = BigDecimal("117000"),
            discountAmount = BigDecimal.ZERO,
            appliedVoucher = null,
            finalTotal = BigDecimal("129000"),
            shippingAddress = "Jl. Contoh No. 12",
            shippingServiceTier = "KINETIX_REGULAR",
            baseShippingFee = BigDecimal("12000"),
            shippingDiscount = BigDecimal.ZERO,
            finalShippingFee = BigDecimal("12000"),
            distanceKm = 5.0,
            shippingQuoteBasis = "DISTANCE_QUOTED",
            createdAt = "2026-10-22T03:15:07Z",
            items = persistentListOf(
                OrderItem(
                    id = "line-1",
                    productId = skuOne,
                    productTitle = "Kopi Arabika Gayo",
                    unitPrice = BigDecimal("85000"),
                    quantity = 1,
                    lineSubtotal = BigDecimal("85000"),
                ),
                OrderItem(
                    id = "line-2",
                    productId = skuTwo,
                    productTitle = "Gula Aren Cair",
                    unitPrice = BigDecimal("32000"),
                    quantity = 1,
                    lineSubtotal = BigDecimal("32000"),
                ),
            ),
        )
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun submitsConfirmedProductReviewQueuedDriverRatingPreservesDraftOnErrorAndFlushesOnRefresh() =
        runTest(testDispatcher) {
            val orderRepo = FakeOrderRepository().apply {
                getOrderHandler = { Ok(order()) }
            }
            val confirmedProductRecord = SubmittedReviewRecord(
                targetKey = "buyer-1:PRODUCT:${orderId.value}:KOPI-1",
                principalId = PrincipalId("buyer-1"),
                orderId = orderId,
                targetType = ReviewTargetType.PRODUCT_REVIEW,
                productSku = skuOne,
                reviewId = ReviewId("019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d"),
                rating = 5,
                comment = "Great coffee",
                syncStatus = ReviewSyncStatus.CONFIRMED,
                lastErrorCode = null,
                createdAtEpochSeconds = 1_700_000_000L,
                updatedAtEpochSeconds = 1_700_000_000L,
            )
            val queuedDriverRecord = SubmittedReviewRecord(
                targetKey = "buyer-1:DRIVER:${orderId.value}",
                principalId = PrincipalId("buyer-1"),
                orderId = orderId,
                targetType = ReviewTargetType.DRIVER_RATING,
                productSku = null,
                reviewId = null,
                rating = 4,
                comment = "Fast courier",
                syncStatus = ReviewSyncStatus.QUEUED,
                lastErrorCode = null,
                createdAtEpochSeconds = 1_700_000_010L,
                updatedAtEpochSeconds = 1_700_000_010L,
            )
            val reviewRepo = FakeReviewRepository().apply {
                submitProductReviewHandler = { input ->
                    if (input.productSku == skuOne) {
                        Ok(ReviewSubmissionConfirmed(confirmedProductRecord))
                    } else {
                        Err(ValidationFailure("VALIDATION_FAILED"))
                    }
                }
                submitDriverRatingHandler = {
                    Ok(ReviewSubmissionQueued(queuedDriverRecord))
                }
            }

            val viewModel = OrderReviewsViewModel(
                orderRepository = orderRepo,
                reviewRepository = reviewRepo,
                savedStateHandle = SavedStateHandle(mapOf("orderId" to orderId.value)),
            )
            advanceUntilIdle()

            viewModel.onProductRatingSelected(skuOne, 5)
            viewModel.onProductCommentChanged(skuOne, "Great\u0000 coffee")
            viewModel.submitProductReview(skuOne)
            advanceUntilIdle()

            val afterProductOne = viewModel.uiState.value as OrderReviewsLoadedUiState
            assertEquals(
                ReviewSyncStatus.CONFIRMED,
                afterProductOne.productRecordsBySku[skuOne]?.syncStatus,
            )
            assertEquals("Great coffee", reviewRepo.submittedProductInputs.first().comment)

            viewModel.onProductRatingSelected(skuTwo, 3)
            viewModel.onProductCommentChanged(skuTwo, "Keep this draft")
            viewModel.submitProductReview(skuTwo)
            advanceUntilIdle()

            val afterProductTwoError = viewModel.uiState.value as OrderReviewsLoadedUiState
            assertEquals("Keep this draft", afterProductTwoError.productDraftsBySku[skuTwo]?.comment)
            assertEquals(ValidationFailure("VALIDATION_FAILED"), afterProductTwoError.productDraftsBySku[skuTwo]?.error)

            viewModel.onDriverRatingSelected(4)
            viewModel.onDriverCommentChanged("Fast courier")
            viewModel.submitDriverRating()
            advanceUntilIdle()

            val afterDriverQueued = viewModel.uiState.value as OrderReviewsLoadedUiState
            assertEquals(ReviewSyncStatus.QUEUED, afterDriverQueued.driverRecord?.syncStatus)
            assertNull(afterDriverQueued.driverRecord?.reviewId)

            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(1, reviewRepo.syncCalls)
        }

    @Test
    fun blocksSubmissionWhenOrderIsNotDeliveredOrHasNoDriver() = runTest(testDispatcher) {
        val orderRepo = FakeOrderRepository().apply {
            getOrderHandler = { Ok(order(status = OrderStatus.PAID, driverPrincipalId = null)) }
        }
        val reviewRepo = FakeReviewRepository()
        val viewModel = OrderReviewsViewModel(
            orderRepository = orderRepo,
            reviewRepository = reviewRepo,
            savedStateHandle = SavedStateHandle(mapOf("orderId" to orderId.value)),
        )
        advanceUntilIdle()

        viewModel.onProductRatingSelected(skuOne, 5)
        viewModel.submitProductReview(skuOne)
        viewModel.onDriverRatingSelected(5)
        viewModel.submitDriverRating()
        advanceUntilIdle()

        assertEquals(0, reviewRepo.submittedProductInputs.size)
        assertEquals(0, reviewRepo.submittedDriverInputs.size)
    }
}
