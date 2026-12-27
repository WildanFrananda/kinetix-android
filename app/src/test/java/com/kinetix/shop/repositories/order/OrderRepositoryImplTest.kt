package com.kinetix.shop.repositories.order

import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.dto.checkout.OrderItemResponseDto
import com.kinetix.shop.dto.checkout.OrderResponseDto
import com.kinetix.shop.dto.order.OrderPageResponseDto
import com.kinetix.shop.fakes.FakeOrderApiService
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class OrderRepositoryImplTest {
    private val safeApiCaller = SafeApiCaller(
        HttpFailureMapper(ApiErrorParser(CoreModule.provideJson()))
    )
    private val buyerSession = StoredSession(
        accessToken = "acc-buyer-1",
        refreshToken = "ref-buyer-1",
        expiresAtEpochSeconds = 2_000_000_000L,
        accountId = AccountId(10L),
        principalId = PrincipalId("buyer-1"),
        email = "buyer@kinetix.test",
        role = "customer",
    )

    private fun sampleOrderDto(
        id: String = "0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f",
        orderNumber: String = "ORD-20261022-7F3A9C1B",
        status: String = "DELIVERED",
        driverPrincipalId: String? = "courier-1",
    ): OrderResponseDto {
        return OrderResponseDto(
            id = id,
            orderNumber = orderNumber,
            customerPrincipalId = "buyer-1",
            merchantPrincipalId = "merchant-1",
            driverPrincipalId = driverPrincipalId,
            status = status,
            subtotal = JsonPrimitive(202000),
            discountAmount = JsonPrimitive(20200),
            appliedVoucher = "HEMAT10",
            finalTotal = JsonPrimitive(193800),
            shippingAddress = "Jl. Contoh Raya No. 12, Jakarta Pusat 10310",
            shippingServiceTier = "KINETIX_REGULAR",
            baseShippingFee = JsonPrimitive(12000),
            shippingDiscount = JsonPrimitive(0),
            finalShippingFee = JsonPrimitive(12000),
            distanceKm = 7.42,
            shippingQuoteBasis = "DISTANCE_QUOTED",
            createdAt = "2026-10-22T03:15:07.482913Z",
            items = listOf(
                OrderItemResponseDto(
                    id = "line-1",
                    productId = "KOPI-ARABIKA-250",
                    productTitle = "Kopi Arabika Gayo 250 g",
                    unitPrice = JsonPrimitive(85000),
                    quantity = 2,
                    lineSubtotal = JsonPrimitive(170000),
                )
            ),
        )
    }

    @Test
    fun listsOrdersWithClampedPagingStatusFilterAndNextPageBounds() = runTest {
        val api = FakeOrderApiService()
        var capturedStatus: String? = "unset"
        var capturedPage = -1
        var capturedPageSize = -1

        api.listMyOrdersHandler = { _, status, page, pageSize ->
            capturedStatus = status
            capturedPage = page
            capturedPageSize = pageSize
            Response.success(
                200,
                OrderPageResponseDto(
                    items = listOf(sampleOrderDto()),
                    page = page,
                    pageSize = pageSize,
                    totalCount = 25,
                ),
            )
        }

        val repository = OrderRepositoryImpl(
            apiService = api,
            safeApiCaller = safeApiCaller,
            sessionRepository = FakeSessionRepository(initialSession = buyerSession),
        )

        val pageResult = repository.listMyOrders(
            status = OrderStatus.DELIVERED,
            page = 0,
            pageSize = 200,
        ) as Ok
        assertEquals("DELIVERED", capturedStatus)
        assertEquals(1, capturedPage)
        assertEquals(100, capturedPageSize)
        assertEquals(1, pageResult.value.items.size)
        assertEquals(BigDecimal("193800"), pageResult.value.items.single().finalTotal)
        assertFalse(pageResult.value.hasNextPage)

        api.listMyOrdersHandler = { _, _, page, pageSize ->
            Response.success(
                200,
                OrderPageResponseDto(
                    items = listOf(sampleOrderDto()),
                    page = page,
                    pageSize = pageSize,
                    totalCount = 200_000,
                ),
            )
        }
        val cappedAtMaxPage = repository.listMyOrders(page = 15_000, pageSize = 10) as Ok
        assertEquals(10_000, cappedAtMaxPage.value.page)
        assertFalse(cappedAtMaxPage.value.hasNextPage)

        api.listMyOrdersHandler = { _, _, _, _ ->
            Response.error(
                400,
                """{"error":"STATUS_UNKNOWN","message":"'SENT' is not an order status"}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val badStatus = repository.listMyOrders(status = null, page = 1, pageSize = 10) as Err
        assertEquals(ValidationFailure(code = "STATUS_UNKNOWN"), badStatus.failure)
    }

    @Test
    fun readsOrderByUuidAndMapsOrderNotFound404() = runTest {
        val api = FakeOrderApiService()
        api.getOrderHandler = { _, orderId ->
            if (orderId == "0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f") {
                Response.success(200, sampleOrderDto(driverPrincipalId = null, status = "PAID"))
            } else {
                Response.error(
                    404,
                    """{"error":"ORDER_NOT_FOUND","message":"Order '$orderId' not found"}"""
                        .toResponseBody("application/json".toMediaType()),
                )
            }
        }

        val repository = OrderRepositoryImpl(
            apiService = api,
            safeApiCaller = safeApiCaller,
            sessionRepository = FakeSessionRepository(initialSession = buyerSession),
        )

        val found = repository.getOrder(OrderId("0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f")) as Ok
        assertEquals(OrderNumber("ORD-20261022-7F3A9C1B"), found.value.orderNumber)
        assertEquals(OrderStatus.PAID, found.value.status)
        assertNull(found.value.driverPrincipalId)

        val missing = repository.getOrder(OrderId("11111111-1111-4111-8111-111111111111")) as Err
        assertTrue(missing.failure is NotFoundFailure)
        assertEquals("ORDER_NOT_FOUND", (missing.failure as NotFoundFailure).code)
    }
}
