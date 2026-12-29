package com.kinetix.shop.viewmodels.order

import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.fakes.FakeOrderRepository
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.order.OrderPage
import com.kinetix.shop.state.order.OrdersLoadedUiState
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private fun order(
        id: String,
        orderNumber: String,
        status: OrderStatus = OrderStatus.PAID,
    ): PlacedOrder {
        return PlacedOrder(
            id = OrderId(id),
            orderNumber = OrderNumber(orderNumber),
            customerPrincipalId = PrincipalId("buyer-1"),
            merchantPrincipalId = PrincipalId("merchant-1"),
            driverPrincipalId = null,
            status = status,
            subtotal = BigDecimal("100000"),
            discountAmount = BigDecimal.ZERO,
            appliedVoucher = null,
            finalTotal = BigDecimal("112000"),
            shippingAddress = "Jl. Contoh Raya No. 12",
            shippingServiceTier = "KINETIX_REGULAR",
            baseShippingFee = BigDecimal("12000"),
            shippingDiscount = BigDecimal.ZERO,
            finalShippingFee = BigDecimal("12000"),
            distanceKm = 5.0,
            shippingQuoteBasis = "DISTANCE_QUOTED",
            createdAt = "2026-10-22T03:15:07Z",
            items = persistentListOf(),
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
    fun deduplicatesOverlappingIdsAcrossPagesAndRefreshesPageOneForNewOrders() = runTest(testDispatcher) {
        val repo = FakeOrderRepository()
        val ord1 = order("id-1", "ORD-1")
        val ord2 = order("id-2", "ORD-2")
        val ord3 = order("id-3", "ORD-3")
        val ordNew = order("id-0", "ORD-0")
        var pageOneReads = 0

        repo.listMyOrdersHandler = { _, page, _ ->
            when (page) {
                1 -> {
                    pageOneReads += 1
                    val items = if (pageOneReads == 1) persistentListOf(ord1, ord2) else persistentListOf(ordNew, ord1)
                    Ok(OrderPage(items = items, page = 1, pageSize = 2, totalCount = 3))
                }

                2 -> Ok(
                    OrderPage(
                        items = persistentListOf(ord2, ord3),
                        page = 2,
                        pageSize = 2,
                        totalCount = 4,
                    )
                )

                else -> Err(UnavailableFailure("UNEXPECTED", null))
            }
        }

        val viewModel = OrdersViewModel(orderRepository = repo)
        advanceUntilIdle()

        val initial = viewModel.uiState.value as OrdersLoadedUiState
        assertEquals(listOf(OrderId("id-1"), OrderId("id-2")), initial.orders.map { it.id })
        assertTrue(initial.hasMore)

        viewModel.loadNextPage()
        advanceUntilIdle()

        val afterPageTwo = viewModel.uiState.value as OrdersLoadedUiState
        assertEquals(
            listOf(OrderId("id-1"), OrderId("id-2"), OrderId("id-3")),
            afterPageTwo.orders.map { it.id },
        )
        assertFalse(afterPageTwo.hasMore)
        assertFalse(afterPageTwo.isLoadingMore)

        viewModel.refresh()
        advanceUntilIdle()

        val afterRefresh = viewModel.uiState.value as OrdersLoadedUiState
        assertEquals(
            listOf(OrderId("id-0"), OrderId("id-1")),
            afterRefresh.orders.map { it.id },
        )
        assertEquals(1, afterRefresh.currentPage)
    }

    @Test
    fun filtersByStatusAndPreservesExistingOrdersWhenPaginationFails() = runTest(testDispatcher) {
        val repo = FakeOrderRepository()
        val delivered = order("id-del-1", "ORD-DEL-1", OrderStatus.DELIVERED)
        repo.listMyOrdersHandler = { status, page, _ ->
            if (status == OrderStatus.DELIVERED && page == 1) {
                Ok(OrderPage(items = persistentListOf(delivered), page = 1, pageSize = 1, totalCount = 2))
            } else if (status == OrderStatus.DELIVERED && page == 2) {
                Err(UnavailableFailure("HTTP_503", null))
            } else {
                Ok(OrderPage(items = persistentListOf(), page = 1, pageSize = 10, totalCount = 0))
            }
        }

        val viewModel = OrdersViewModel(orderRepository = repo)
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value as OrdersLoadedUiState).orders.isEmpty())

        viewModel.selectStatus(OrderStatus.DELIVERED)
        advanceUntilIdle()
        val filtered = viewModel.uiState.value as OrdersLoadedUiState
        assertEquals(OrderStatus.DELIVERED, filtered.selectedStatus)
        assertEquals(1, filtered.orders.size)
        assertNull(filtered.actionFailure)

        viewModel.loadNextPage()
        advanceUntilIdle()
        val afterFail = viewModel.uiState.value as OrdersLoadedUiState
        assertEquals(1, afterFail.orders.size)
        assertEquals(UnavailableFailure("HTTP_503", null), afterFail.actionFailure)
    }
}
