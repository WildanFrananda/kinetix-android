package com.kinetix.shop.viewmodels.tracking

import androidx.lifecycle.SavedStateHandle
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.fakes.FakeClock
import com.kinetix.shop.fakes.FakeFeatureFlagProvider
import com.kinetix.shop.fakes.FakeOrderRepository
import com.kinetix.shop.fakes.FakeTrackingRepository
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.tracking.CourierLocationUpdate
import com.kinetix.shop.models.tracking.OrderDeliveryMilestone
import com.kinetix.shop.models.tracking.OrderStatusUpdateEvent
import com.kinetix.shop.models.tracking.TrackingConnectionStatus
import com.kinetix.shop.services.realtime.TrackingStreamState
import com.kinetix.shop.state.tracking.LiveTrackingActiveUiState
import com.kinetix.shop.state.tracking.LiveTrackingDisabledUiState
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class LiveTrackingViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val orderId = OrderId("019a0000-0000-7000-8000-000000000101")
    private val orderNumber = OrderNumber("ORD-2026-4812")

    private fun orderWithStatus(
        status: OrderStatus,
    ): PlacedOrder {
        return PlacedOrder(
            id = orderId,
            orderNumber = orderNumber,
            customerPrincipalId = PrincipalId("buyer-1"),
            merchantPrincipalId = PrincipalId("merchant-1"),
            driverPrincipalId = null,
            status = status,
            subtotal = BigDecimal("202000"),
            discountAmount = BigDecimal.ZERO,
            appliedVoucher = null,
            finalTotal = BigDecimal("214000"),
            shippingAddress = "Jl. Contoh Raya No. 12, Menteng",
            shippingServiceTier = "KINETIX_REGULAR",
            baseShippingFee = BigDecimal("12000"),
            shippingDiscount = BigDecimal.ZERO,
            finalShippingFee = BigDecimal("12000"),
            distanceKm = 7.42,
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
    fun opensSocketOnlyWhenStartedAndTrackableClosesOnStopAndReadsRestFirstOnReturn() =
        runTest(testDispatcher) {
            val orderRepo = FakeOrderRepository()
            orderRepo.getOrderHandler = { Ok(orderWithStatus(OrderStatus.PROCESSING_FULFILLMENT)) }
            val trackingRepo = FakeTrackingRepository()
            val flags = FakeFeatureFlagProvider(liveTrackingEnabled = true)
            val clock = FakeClock(1_700_000_000L)

            val viewModel = LiveTrackingViewModel(
                orderRepository = orderRepo,
                trackingRepository = trackingRepo,
                featureFlagProvider = flags,
                clock = clock,
                savedStateHandle = SavedStateHandle(mapOf("orderId" to orderId.value)),
            )
            runCurrent()

            assertEquals(0, orderRepo.getOrderCalls.size)
            assertEquals(0, trackingRepo.activeObservationCount)

            viewModel.onScreenStarted()
            runCurrent()

            assertEquals(1, orderRepo.getOrderCalls.size)
            assertEquals(1, trackingRepo.activeObservationCount)

            trackingRepo.emitState(
                orderId = orderId,
                state = TrackingStreamState(
                    connectionStatus = TrackingConnectionStatus.SUBSCRIBED_WAITING_POSITION,
                    orderNumber = orderNumber,
                    latestLocation = null,
                    trailPoints = emptyList(),
                    lastPositionReceivedEpochMillis = null,
                    lastFrameReceivedEpochMillis = clock.nowEpochMillis(),
                    failure = null,
                ),
            )
            runCurrent()

            val waiting = viewModel.uiState.value as LiveTrackingActiveUiState
            assertEquals(TrackingConnectionStatus.SUBSCRIBED_WAITING_POSITION, waiting.connectionStatus)
            assertNull(waiting.latestLocation)

            viewModel.onScreenStopped()
            runCurrent()
            assertEquals(0, trackingRepo.activeObservationCount)
            assertEquals(
                TrackingConnectionStatus.DISCONNECTED,
                (viewModel.uiState.value as LiveTrackingActiveUiState).connectionStatus,
            )

            orderRepo.getOrderHandler = { Ok(orderWithStatus(OrderStatus.DELIVERED)) }
            viewModel.onScreenStarted()
            runCurrent()

            assertEquals(2, orderRepo.getOrderCalls.size)
            assertEquals(0, trackingRepo.activeObservationCount)
            val completed = viewModel.uiState.value as LiveTrackingActiveUiState
            assertEquals(OrderStatus.DELIVERED, completed.order.status)
            assertEquals(TrackingConnectionStatus.SUSPENDED_ORDER_INACTIVE, completed.connectionStatus)
        }

    @Test
    fun pollsOrderStatusAfterPositionSilenceAndClosesSocketWhenStatusChanges() =
        runTest(testDispatcher) {
            var currentOrderStatus = OrderStatus.PROCESSING_FULFILLMENT
            val orderRepo = FakeOrderRepository()
            orderRepo.getOrderHandler = { Ok(orderWithStatus(currentOrderStatus)) }
            val trackingRepo = FakeTrackingRepository()
            val flags = FakeFeatureFlagProvider(liveTrackingEnabled = true)
            val clock = FakeClock(1_700_000_000L)

            val viewModel = LiveTrackingViewModel(
                orderRepository = orderRepo,
                trackingRepository = trackingRepo,
                featureFlagProvider = flags,
                clock = clock,
                savedStateHandle = SavedStateHandle(mapOf("orderId" to orderId.value)),
            )

            viewModel.onScreenStarted()
            runCurrent()
            assertEquals(1, orderRepo.getOrderCalls.size)
            assertEquals(1, trackingRepo.activeObservationCount)

            val location = CourierLocationUpdate(
                eventId = "evt-1",
                orderNumber = orderNumber,
                driverId = 17L,
                latitude = -6.1781,
                longitude = 106.8235,
                bearingDeg = 87.5,
                speedKmh = 21.6,
                recordedAt = "2026-11-16T03:19:59Z",
                recordedAtEpochMillis = clock.nowEpochMillis(),
            )
            trackingRepo.emitState(
                orderId = orderId,
                state = TrackingStreamState(
                    connectionStatus = TrackingConnectionStatus.TRACKING_LIVE,
                    orderNumber = orderNumber,
                    latestLocation = location,
                    trailPoints = listOf(location),
                    lastPositionReceivedEpochMillis = clock.nowEpochMillis(),
                    lastFrameReceivedEpochMillis = clock.nowEpochMillis(),
                    failure = null,
                ),
            )
            runCurrent()

            val live = viewModel.uiState.value as LiveTrackingActiveUiState
            assertEquals(TrackingConnectionStatus.TRACKING_LIVE, live.connectionStatus)
            assertNotNull(live.latestLocation)

            currentOrderStatus = OrderStatus.DELIVERED
            advanceTimeBy(NetworkPolicy.TRACKING_SILENCE_RECONCILE_MILLIS.milliseconds)
            runCurrent()

            assertEquals(2, orderRepo.getOrderCalls.size)
            assertEquals(0, trackingRepo.activeObservationCount)
            val closed = viewModel.uiState.value as LiveTrackingActiveUiState
            assertEquals(OrderStatus.DELIVERED, closed.order.status)
            assertEquals(TrackingConnectionStatus.SUSPENDED_ORDER_INACTIVE, closed.connectionStatus)
        }

    @Test
    fun pollsOrderStatusOnLongIntervalEvenWithoutPositionsAndClosesSocketOnCancel() =
        runTest(testDispatcher) {
            var currentOrderStatus = OrderStatus.PAID
            val orderRepo = FakeOrderRepository()
            orderRepo.getOrderHandler = { Ok(orderWithStatus(currentOrderStatus)) }
            val trackingRepo = FakeTrackingRepository()
            val flags = FakeFeatureFlagProvider(liveTrackingEnabled = true)
            val clock = FakeClock(1_700_000_000L)

            val viewModel = LiveTrackingViewModel(
                orderRepository = orderRepo,
                trackingRepository = trackingRepo,
                featureFlagProvider = flags,
                clock = clock,
                savedStateHandle = SavedStateHandle(mapOf("orderId" to orderId.value)),
            )

            viewModel.onScreenStarted()
            runCurrent()
            assertEquals(1, trackingRepo.activeObservationCount)

            currentOrderStatus = OrderStatus.CANCELLED
            advanceTimeBy(NetworkPolicy.TRACKING_ORDER_POLL_INTERVAL_MILLIS.milliseconds)
            runCurrent()

            assertEquals(2, orderRepo.getOrderCalls.size)
            assertEquals(0, trackingRepo.activeObservationCount)
            val cancelled = viewModel.uiState.value as LiveTrackingActiveUiState
            assertEquals(OrderStatus.CANCELLED, cancelled.order.status)
            assertEquals(TrackingConnectionStatus.SUSPENDED_ORDER_INACTIVE, cancelled.connectionStatus)
        }

    @Test
    fun rendersDisabledStateWithoutOpeningSocketWhenLiveTrackingFlagIsOff() =
        runTest(testDispatcher) {
            val orderRepo = FakeOrderRepository()
            val trackingRepo = FakeTrackingRepository()
            val flags = FakeFeatureFlagProvider(liveTrackingEnabled = false)
            val clock = FakeClock(1_700_000_000L)

            val viewModel = LiveTrackingViewModel(
                orderRepository = orderRepo,
                trackingRepository = trackingRepo,
                featureFlagProvider = flags,
                clock = clock,
                savedStateHandle = SavedStateHandle(mapOf("orderId" to orderId.value)),
            )

            viewModel.onScreenStarted()
            runCurrent()

            assertEquals(LiveTrackingDisabledUiState, viewModel.uiState.value)
            assertEquals(0, orderRepo.getOrderCalls.size)
            assertEquals(0, trackingRepo.totalObservationCount)
        }

    @Test
    fun recordsOrderStatusMilestonesAndReconcilesImmediatelyWhenDelivered() =
        runTest(testDispatcher) {
            var currentOrderStatus = OrderStatus.PROCESSING_FULFILLMENT
            val orderRepo = FakeOrderRepository().apply {
                getOrderHandler = { Ok(orderWithStatus(currentOrderStatus)) }
            }
            val trackingRepo = FakeTrackingRepository()
            val flags = FakeFeatureFlagProvider(liveTrackingEnabled = true)
            val clock = FakeClock(1_700_000_000L)

            val viewModel = LiveTrackingViewModel(
                orderRepository = orderRepo,
                trackingRepository = trackingRepo,
                featureFlagProvider = flags,
                clock = clock,
                savedStateHandle = SavedStateHandle(mapOf("orderId" to orderId.value)),
            )

            viewModel.onScreenStarted()
            runCurrent()
            assertEquals(1, orderRepo.getOrderCalls.size)

            val pickedUpEvent = OrderStatusUpdateEvent(
                eventId = "ev-1",
                orderNumber = orderNumber,
                awbNumber = "KNX-100",
                milestone = OrderDeliveryMilestone.PICKED_UP,
                courierPrincipalId = PrincipalId("courier-1"),
                assignedAt = "2026-12-28T00:00:00Z",
                deliveredAt = null,
                occurredAt = "2026-12-28T00:05:00Z",
                sequence = 2L,
            )
            trackingRepo.emitState(
                orderId = orderId,
                state = TrackingStreamState(
                    connectionStatus = TrackingConnectionStatus.SUBSCRIBED_WAITING_POSITION,
                    orderNumber = orderNumber,
                    latestLocation = null,
                    trailPoints = emptyList(),
                    lastPositionReceivedEpochMillis = null,
                    lastFrameReceivedEpochMillis = 1_700_000_010_000L,
                    failure = null,
                    latestStatusUpdate = pickedUpEvent,
                )
            )
            runCurrent()

            val afterPickedUp = viewModel.uiState.value as LiveTrackingActiveUiState
            assertEquals(OrderDeliveryMilestone.PICKED_UP, afterPickedUp.latestMilestone?.milestone)
            assertEquals(1, orderRepo.getOrderCalls.size)

            currentOrderStatus = OrderStatus.DELIVERED
            val deliveredEvent = pickedUpEvent.copy(
                eventId = "ev-2",
                milestone = OrderDeliveryMilestone.DELIVERED,
                deliveredAt = "2026-12-28T00:25:00Z",
                sequence = 3L,
            )
            trackingRepo.emitState(
                orderId = orderId,
                state = TrackingStreamState(
                    connectionStatus = TrackingConnectionStatus.SUBSCRIBED_WAITING_POSITION,
                    orderNumber = orderNumber,
                    latestLocation = null,
                    trailPoints = emptyList(),
                    lastPositionReceivedEpochMillis = null,
                    lastFrameReceivedEpochMillis = 1_700_000_020_000L,
                    failure = null,
                    latestStatusUpdate = deliveredEvent,
                )
            )
            runCurrent()

            assertEquals(2, orderRepo.getOrderCalls.size)
            assertEquals(0, trackingRepo.activeObservationCount)
            val afterDelivered = viewModel.uiState.value as LiveTrackingActiveUiState
            assertEquals(OrderStatus.DELIVERED, afterDelivered.order.status)
            assertEquals(TrackingConnectionStatus.SUSPENDED_ORDER_INACTIVE, afterDelivered.connectionStatus)
        }
}
