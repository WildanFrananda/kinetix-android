package com.kinetix.shop.services.realtime

import com.kinetix.shop.dto.tracking.CourierLocationPayloadDto
import com.kinetix.shop.dto.tracking.EventSocketInboundEnvelopeDto
import com.kinetix.shop.dto.tracking.EventSocketPingCommandDto
import com.kinetix.shop.dto.tracking.EventSocketSubscribeAckDataDto
import com.kinetix.shop.dto.tracking.EventSocketSubscribeCommandDto
import com.kinetix.shop.dto.tracking.EventSocketSubscribeDataDto
import com.kinetix.shop.dto.tracking.OrderStatusUpdatedPayloadDto
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.tracking.CourierLocationUpdate
import com.kinetix.shop.models.tracking.OrderDeliveryMilestone
import com.kinetix.shop.models.tracking.OrderStatusUpdateEvent
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement

@Singleton
class EventSocketFrameParser @Inject constructor(
    private val json: Json,
) {
    fun encodeSubscribe(
        requestId: String,
        orderId: OrderId,
    ): String {
        return json.encodeToString(
            EventSocketSubscribeCommandDto.serializer(),
            EventSocketSubscribeCommandDto(
                event = "subscription.subscribe",
                requestId = requestId,
                schemaVersion = SCHEMA_VERSION,
                data = EventSocketSubscribeDataDto(
                    orderId = orderId.value,
                ),
            ),
        )
    }

    fun encodeUnsubscribe(
        requestId: String,
        orderId: OrderId,
    ): String {
        return json.encodeToString(
            EventSocketSubscribeCommandDto.serializer(),
            EventSocketSubscribeCommandDto(
                event = "subscription.unsubscribe",
                requestId = requestId,
                schemaVersion = SCHEMA_VERSION,
                data = EventSocketSubscribeDataDto(
                    orderId = orderId.value,
                ),
            ),
        )
    }

    fun encodePing(
        requestId: String,
    ): String {
        return json.encodeToString(
            EventSocketPingCommandDto.serializer(),
            EventSocketPingCommandDto(
                event = "system.ping",
                requestId = requestId,
                schemaVersion = SCHEMA_VERSION,
            ),
        )
    }

    fun parseInbound(
        rawText: String,
    ): EventSocketParsedFrame? {
        if (rawText.isBlank()) {
            return null
        }

        val envelope = try {
            json.decodeFromString(
                EventSocketInboundEnvelopeDto.serializer(),
                rawText,
            )
        } catch (_: Exception) {
            return null
        }

        return when (envelope.event) {
            "system.pong" -> EventSocketPongFrame(
                requestId = envelope.requestId?.takeIf { it.isNotBlank() },
            )

            "command.ack" -> parseAckFrame(envelope)

            "command.error" -> parseErrorFrame(envelope)

            "courier.location.updated" -> parseLocationFrame(envelope)

            "order.status.updated" -> parseOrderStatusFrame(envelope)

            else -> EventSocketUnknownFrame(
                event = envelope.event,
            )
        }
    }

    private fun parseAckFrame(
        envelope: EventSocketInboundEnvelopeDto,
    ): EventSocketAckFrame? {
        val rawData = envelope.data ?: return EventSocketAckFrame(
            requestId = envelope.requestId?.takeIf { it.isNotBlank() },
            subscribed = false,
            unsubscribed = false,
            orderId = null,
            orderNumber = null,
        )

        val ackData = try {
            json.decodeFromJsonElement<EventSocketSubscribeAckDataDto>(rawData)
        } catch (_: Exception) {
            return null
        }

        return EventSocketAckFrame(
            requestId = envelope.requestId?.takeIf { it.isNotBlank() },
            subscribed = ackData.subscribed == true,
            unsubscribed = ackData.unsubscribed == true,
            orderId = ackData.orderId?.takeIf { it.isNotBlank() }?.let { OrderId(it) },
            orderNumber = ackData.orderNumber?.takeIf { it.isNotBlank() }?.let { OrderNumber(it) },
        )
    }

    private fun parseErrorFrame(
        envelope: EventSocketInboundEnvelopeDto,
    ): EventSocketErrorFrame? {
        val detail = envelope.error ?: return null
        val normalizedCode = detail.code.trim()
        if (normalizedCode.isEmpty()) {
            return null
        }

        return EventSocketErrorFrame(
            requestId = envelope.requestId?.takeIf { it.isNotBlank() },
            code = normalizedCode,
            reason = detail.reason?.takeIf { it.isNotBlank() },
            retryable = detail.retryable,
        )
    }

    private fun parseLocationFrame(
        envelope: EventSocketInboundEnvelopeDto,
    ): EventSocketLocationFrame? {
        val rawOrderNumber = envelope.orderId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val rawData = envelope.data ?: return null

        val payload = try {
            json.decodeFromJsonElement<CourierLocationPayloadDto>(rawData)
        } catch (_: Exception) {
            return null
        }

        if (!payload.latitude.isFinite() || !payload.longitude.isFinite()) {
            return null
        }
        if (payload.latitude !in -90.0..90.0 || payload.longitude !in -180.0..180.0) {
            return null
        }

        val normalizedRecordedAt = payload.recordedAt.trim()
        if (normalizedRecordedAt.isEmpty()) {
            return null
        }

        val parsedEpochMillis = try {
            Instant.parse(normalizedRecordedAt).toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }

        val eventId = envelope.eventId?.trim()?.takeIf { it.isNotEmpty() }
            ?: "${rawOrderNumber}:${payload.driverId}:$normalizedRecordedAt"

        return EventSocketLocationFrame(
            location = CourierLocationUpdate(
                eventId = eventId,
                orderNumber = OrderNumber(rawOrderNumber),
                driverId = payload.driverId,
                latitude = payload.latitude,
                longitude = payload.longitude,
                bearingDeg = payload.bearingDeg?.takeIf { it.isFinite() },
                speedKmh = payload.speedKmh?.takeIf { it.isFinite() && it >= 0.0 },
                recordedAt = normalizedRecordedAt,
                recordedAtEpochMillis = parsedEpochMillis,
            ),
        )
    }

    private fun parseOrderStatusFrame(
        envelope: EventSocketInboundEnvelopeDto,
    ): EventSocketOrderStatusFrame? {
        val rawData = envelope.data ?: return null
        val payload = try {
            json.decodeFromJsonElement<OrderStatusUpdatedPayloadDto>(rawData)
        } catch (_: Exception) {
            return null
        }

        val rawOrderNumber = payload.orderNumber?.trim()?.takeIf { it.isNotEmpty() }
            ?: envelope.orderId?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null

        val milestone = OrderDeliveryMilestone.fromWire(payload.milestone ?: payload.status)
        val sequence = payload.eventSequence ?: envelope.sequence
        val occurredAt = envelope.occurredAt?.trim()?.takeIf { it.isNotEmpty() }
            ?: payload.deliveredAt?.trim()?.takeIf { it.isNotEmpty() }
            ?: payload.assignedAt?.trim()?.takeIf { it.isNotEmpty() }
        val eventId = envelope.eventId?.trim()?.takeIf { it.isNotEmpty() }
            ?: "${rawOrderNumber}:${milestone.name}:${sequence ?: occurredAt.orEmpty()}"

        return EventSocketOrderStatusFrame(
            statusUpdate = OrderStatusUpdateEvent(
                eventId = eventId,
                orderNumber = OrderNumber(rawOrderNumber),
                awbNumber = payload.awbNumber?.trim()?.takeIf { it.isNotEmpty() },
                milestone = milestone,
                courierPrincipalId = payload.courierPrincipalId?.trim()?.takeIf { it.isNotEmpty() }?.let { PrincipalId(it) },
                assignedAt = payload.assignedAt?.trim()?.takeIf { it.isNotEmpty() },
                deliveredAt = payload.deliveredAt?.trim()?.takeIf { it.isNotEmpty() },
                occurredAt = occurredAt,
                sequence = sequence,
            ),
        )
    }

    companion object {
        private const val SCHEMA_VERSION = 1
    }
}
