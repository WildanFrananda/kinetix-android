package com.kinetix.shop.repositories.order

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.dto.order.OrderPageResponseDto
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.order.OrderPage
import com.kinetix.shop.repositories.auth.SessionRepository
import com.kinetix.shop.services.remote.OrderApiService
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList

@Singleton
class OrderRepositoryImpl @Inject constructor(
    private val apiService: OrderApiService,
    private val safeApiCaller: SafeApiCaller,
    private val sessionRepository: SessionRepository,
) : OrderRepository {
    override suspend fun listMyOrders(
        status: OrderStatus?,
        page: Int,
        pageSize: Int,
    ): Result<OrderPage> {
        val boundedPage = page.coerceIn(1, NetworkPolicy.MAX_ORDERS_PAGE)
        val boundedPageSize = pageSize.coerceIn(1, NetworkPolicy.MAX_PAGE_SIZE)
        val statusWire = status?.takeIf { it != OrderStatus.UNKNOWN }?.wireName

        return sessionRepository.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    apiService.listMyOrders(
                        bearerToken = "Bearer ${session.accessToken}",
                        status = statusWire,
                        page = boundedPage,
                        pageSize = boundedPageSize,
                    )
                },
                transform = { dto ->
                    mapOrderPage(dto)
                },
            )
        }
    }

    override suspend fun getOrder(
        orderId: OrderId,
    ): Result<PlacedOrder> {
        return sessionRepository.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    apiService.getOrder(
                        bearerToken = "Bearer ${session.accessToken}",
                        orderId = orderId.value,
                    )
                },
                transform = { dto ->
                    OrderMapper.toPlacedOrder(dto)
                },
            )
        }
    }

    private fun mapOrderPage(
        dto: OrderPageResponseDto,
    ): Result<OrderPage> {
        val mappedOrders = mutableListOf<PlacedOrder>()
        for (itemDto in dto.items) {
            when (val mapped = OrderMapper.toPlacedOrder(itemDto)) {
                is Ok -> mappedOrders.add(mapped.value)
                is Err -> return mapped
            }
        }

        return Ok(
            OrderPage(
                items = mappedOrders.toImmutableList(),
                page = dto.page,
                pageSize = dto.pageSize,
                totalCount = dto.totalCount,
            )
        )
    }
}
