package com.kinetix.shop.services.realtime

import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.tracking.OrderDeliveryMilestone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventSocketFrameParserTest {
    private val json = CoreModule.provideJson()
    private val parser = EventSocketFrameParser(json)

    @Test
    fun encodesSubscribeUnsubscribeAndPingCommandsMatchingEdgeContract() {
        val orderId = OrderId("019a0000-0000-7000-8000-000000000101")
        assertEquals(
            """{"event":"subscription.subscribe","requestId":"req-sub-1","schemaVersion":1,"data":{"orderId":"019a0000-0000-7000-8000-000000000101"}}""",
            parser.encodeSubscribe("req-sub-1", orderId),
        )
        assertEquals(
            """{"event":"subscription.unsubscribe","requestId":"req-unsub-1","schemaVersion":1,"data":{"orderId":"019a0000-0000-7000-8000-000000000101"}}""",
            parser.encodeUnsubscribe("req-unsub-1", orderId),
        )
        assertEquals(
            """{"event":"system.ping","requestId":"req-ping-1","schemaVersion":1,"data":{}}""",
            parser.encodePing("req-ping-1"),
        )
    }

    @Test
    fun parsesPongAckErrorAndLocationFramesSafely() {
        val pong = parser.parseInbound(
            """{"event":"system.pong","eventId":"e1","requestId":"req-ping-1","schemaVersion":1,"occurredAt":"2026-11-16T03:18:00Z","sentAt":"2026-11-16T03:18:00Z","data":{}}"""
        ) as EventSocketPongFrame
        assertEquals("req-ping-1", pong.requestId)

        val ack = parser.parseInbound(
            """{"event":"command.ack","eventId":"e2","requestId":"req-sub-1","schemaVersion":1,"occurredAt":"2026-11-16T03:18:05Z","sentAt":"2026-11-16T03:18:05Z","data":{"subscribed":true,"orderId":"019a0000-0000-7000-8000-000000000101","orderNumber":"ORD-2026-4812"}}"""
        ) as EventSocketAckFrame
        assertTrue(ack.subscribed)
        assertFalse(ack.unsubscribed)
        assertEquals(OrderId("019a0000-0000-7000-8000-000000000101"), ack.orderId)
        assertEquals(OrderNumber("ORD-2026-4812"), ack.orderNumber)

        val error = parser.parseInbound(
            """{"event":"command.error","requestId":"req-sub-1","schemaVersion":1,"occurredAt":"2026-11-16T02:40:00Z","error":{"code":"UPSTREAM_UNAVAILABLE","reason":"upstream_unavailable","message":"Upstream service is temporarily unavailable.","retryable":true}}"""
        ) as EventSocketErrorFrame
        assertEquals("UPSTREAM_UNAVAILABLE", error.code)
        assertTrue(error.retryable)

        val locationFrame = parser.parseInbound(
            """{"event":"courier.location.updated","eventId":"019a0000-0000-7000-8000-000000000010","schemaVersion":1,"orderId":"ORD-2026-4812","sequence":null,"occurredAt":"2026-11-16T03:20:00Z","data":{"driverId":17,"latitude":-6.1781,"longitude":106.8235,"bearingDeg":null,"speedKmh":null,"recordedAt":"2026-11-16T03:19:59.500000Z"}}"""
        ) as EventSocketLocationFrame
        assertEquals("019a0000-0000-7000-8000-000000000010", locationFrame.location.eventId)
        assertEquals(OrderNumber("ORD-2026-4812"), locationFrame.location.orderNumber)
        assertNull(locationFrame.location.bearingDeg)
        assertNull(locationFrame.location.speedKmh)
        assertNotNull(locationFrame.location.recordedAtEpochMillis)
    }

    @Test
    fun rejectsMalformedJsonAndOutOfRangeCoordinates() {
        assertNull(parser.parseInbound("{bad json"))
        assertNull(
            parser.parseInbound(
                """{"event":"courier.location.updated","eventId":"e9","schemaVersion":1,"orderId":"ORD-2026-4812","data":{"driverId":17,"latitude":95.0,"longitude":106.8235,"recordedAt":"2026-11-16T03:19:59Z"}}"""
            )
        )
    }

    @Test
    fun parsesOrderStatusUpdatedMilestoneFrames() {
        val statusFrame = parser.parseInbound(
            """{"event":"order.status.updated","eventId":"019a0000-0000-7000-8000-000000000099","schemaVersion":1,"orderId":"ORD-2026-4812","sequence":3,"occurredAt":"2026-12-28T00:00:00Z","data":{"orderNumber":"ORD-2026-4812","awbNumber":"KNX-9988","status":"picked_up","milestone":"PICKED_UP","courierPrincipalId":"11111111-2222-4333-8444-555555555555","assignedAt":"2026-12-28T00:00:00Z","deliveredAt":null,"eventSequence":3}}"""
        ) as EventSocketOrderStatusFrame

        assertEquals("019a0000-0000-7000-8000-000000000099", statusFrame.statusUpdate.eventId)
        assertEquals(OrderNumber("ORD-2026-4812"), statusFrame.statusUpdate.orderNumber)
        assertEquals("KNX-9988", statusFrame.statusUpdate.awbNumber)
        assertEquals(OrderDeliveryMilestone.PICKED_UP, statusFrame.statusUpdate.milestone)
        assertEquals(PrincipalId("11111111-2222-4333-8444-555555555555"), statusFrame.statusUpdate.courierPrincipalId)
        assertEquals(3L, statusFrame.statusUpdate.sequence)
    }
}
