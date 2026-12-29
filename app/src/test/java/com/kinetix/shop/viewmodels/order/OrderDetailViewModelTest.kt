package com.kinetix.shop.viewmodels.order

import androidx.lifecycle.SavedStateHandle
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.fakes.FakeOrderRepository
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.state.order.OrderDetailErrorUiState
import com.kinetix.shop.state.order.OrderDetailLoadedUiState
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrderDetailViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private val sampleOrder = PlacedOrder(
        id = OrderId("0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f"),
        orderNumber = OrderNumber("ORD-20261022-7F3A9C1B"),
        customerPrincipalId = PrincipalId("buyer-1"),
        merchantPrincipalId = PrincipalId("merchant-1"),
        driverPrincipalId = null,
        status = OrderStatus.PAID,
        subtotal = BigDecimal("202000"),
        discountAmount = BigDecimal("20200"),
        appliedVoucher = "HEMAT10",
        finalTotal = BigDecimal("193800"),
        shippingAddress = "Jl. Contoh Raya No. 12",
        shippingServiceTier = "KINETIX_REGULAR",
        baseShippingFee = BigDecimal("12000"),
        shippingDiscount = BigDecimal.ZERO,
        finalShippingFee = BigDecimal("12000"),
        distanceKm = 7.42,
        shippingQuoteBasis = "DISTANCE_QUOTED",
        createdAt = "2026-10-22T03:15:07Z",
        items = persistentListOf(),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadsOrderFromSavedStateHandleAndPreservesLoadedOrderWhenRefreshFails() = runTest(testDispatcher) {
        val repo = FakeOrderRepository()
        var attempts = 0
        repo.getOrderHandler = {
            attempts += 1
            if (attempts == 1) Ok(sampleOrder) else Err(UnavailableFailure("HTTP_503", null))
        }

        val viewModel = OrderDetailViewModel(
            orderRepository = repo,
            savedStateHandle = SavedStateHandle(mapOf("orderId" to sampleOrder.id.value)),
        )
        advanceUntilIdle()

        val loaded = viewModel.uiState.value as OrderDetailLoadedUiState
        assertEquals(sampleOrder.orderNumber, loaded.order.orderNumber)
        assertNull(loaded.actionFailure)
        assertEquals(listOf(sampleOrder.id), repo.getOrderCalls)

        viewModel.refresh()
        advanceUntilIdle()

        val afterFailedRefresh = viewModel.uiState.value as OrderDetailLoadedUiState
        assertEquals(sampleOrder.orderNumber, afterFailedRefresh.order.orderNumber)
        assertFalse(afterFailedRefresh.isRefreshing)
        assertEquals(UnavailableFailure("HTTP_503", null), afterFailedRefresh.actionFailure)
    }

    @Test
    fun emitsNotFoundWhenOrderIdRouteArgumentIsMissing() = runTest(testDispatcher) {
        val repo = FakeOrderRepository()
        val viewModel = OrderDetailViewModel(
            orderRepository = repo,
            savedStateHandle = SavedStateHandle(),
        )
        advanceUntilIdle()

        val error = viewModel.uiState.value as OrderDetailErrorUiState
        assertEquals(NotFoundFailure("ORDER_NOT_FOUND"), error.failure)
        assertEquals(0, repo.getOrderCalls.size)
    }
}
