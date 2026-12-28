package com.kinetix.shop.services.realtime

import com.kinetix.shop.core.concurrency.WebSocketOkHttpClient
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.RequestCorrelationRecorder
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

@Singleton
class OkHttpWebSocketTransport @Inject constructor(
    @WebSocketOkHttpClient private val okHttpClient: OkHttpClient,
    private val apiErrorParser: ApiErrorParser,
    private val correlationRecorder: RequestCorrelationRecorder,
) : WebSocketTransport {
    override fun connect(
        url: String,
        accessToken: String,
        requestId: String,
        listener: WebSocketTransportListener,
    ): WebSocketConnectionHandle {
        correlationRecorder.recordRequest(
            method = "GET",
            routeTemplate = ROUTE_TEMPLATE,
            requestId = requestId,
        )

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .header("X-Request-Id", requestId)
            .header("Accept", "application/json")
            .build()

        var createdHandle: WebSocketConnectionHandle? = null
        val socket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(
                    webSocket: WebSocket,
                    response: Response,
                ) {
                    val handle = createdHandle ?: wrapSocket(webSocket)
                    listener.onOpen(handle)
                }

                override fun onMessage(
                    webSocket: WebSocket,
                    text: String,
                ) {
                    listener.onMessage(text)
                }

                override fun onClosing(
                    webSocket: WebSocket,
                    code: Int,
                    reason: String,
                ) {
                    listener.onClosing(code, reason)
                }

                override fun onClosed(
                    webSocket: WebSocket,
                    code: Int,
                    reason: String,
                ) {
                    listener.onClosed(code, reason)
                }

                override fun onFailure(
                    webSocket: WebSocket,
                    t: Throwable,
                    response: Response?,
                ) {
                    val statusCode = response?.code
                    val rawBody = try {
                        response?.body?.string()
                    } catch (_: Exception) {
                        null
                    }
                    val parsed = apiErrorParser.parse(rawBody)
                    val code = apiErrorParser.extractErrorCode(parsed)
                    val retryAfterHeader = response?.header("Retry-After")?.trim()?.toIntOrNull()
                    val resolvedRequestId = parsed?.requestId?.takeIf { it.isNotBlank() }
                        ?: parsed?.traceId?.takeIf { it.isNotBlank() }
                        ?: response?.header("X-Request-Id")?.takeIf { it.isNotBlank() }
                        ?: requestId
                    listener.onFailure(
                        WebSocketHandshakeFailure(
                            httpStatus = statusCode,
                            errorCode = code,
                            retryAfterSeconds = parsed?.retryAfterSeconds ?: retryAfterHeader,
                            requestId = resolvedRequestId,
                            isTransportError = statusCode == null,
                        )
                    )
                }
            },
        )
        val handle = wrapSocket(socket)
        createdHandle = handle
        return handle
    }

    private fun wrapSocket(
        socket: WebSocket,
    ): WebSocketConnectionHandle {
        return object : WebSocketConnectionHandle {
            override fun sendText(
                text: String,
            ): Boolean {
                return socket.send(text)
            }

            override fun close(
                code: Int,
                reason: String,
            ) {
                socket.close(code, reason)
            }

            override fun cancel() {
                socket.cancel()
            }
        }
    }

    companion object {
        private const val ROUTE_TEMPLATE = "/ws/v1/events"
    }
}
