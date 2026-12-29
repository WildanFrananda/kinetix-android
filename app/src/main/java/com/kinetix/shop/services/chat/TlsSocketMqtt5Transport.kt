package com.kinetix.shop.services.chat

import com.kinetix.shop.core.concurrency.ApplicationScope
import com.kinetix.shop.core.concurrency.IoDispatcher
import com.kinetix.shop.core.config.NetworkPolicy
import java.io.BufferedInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class TlsSocketMqtt5Transport @Inject constructor(
    private val packetCodec: Mqtt5PacketCodec,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : Mqtt5Transport {
    override fun connect(
        config: Mqtt5ConnectionConfig,
        listener: Mqtt5TransportListener,
    ): Mqtt5ConnectionHandle {
        val handle = ActiveTlsHandle(
            config = config,
            listener = listener,
        )
        handle.start()
        return handle
    }

    private fun isHostnameForSni(
        host: String,
    ): Boolean {
        val trimmed = host.trim()
        if (trimmed.isEmpty() || trimmed.contains(':')) {
            return false
        }
        val ipv4Pattern = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        return !ipv4Pattern.matches(trimmed)
    }

    private inner class ActiveTlsHandle(
        private val config: Mqtt5ConnectionConfig,
        private val listener: Mqtt5TransportListener,
    ) : Mqtt5ConnectionHandle {
        private val closed = AtomicBoolean(false)
        private val writeMutex = Mutex()

        @Volatile
        private var socket: SSLSocket? = null

        @Volatile
        private var outputStream: OutputStream? = null

        fun start() {
            applicationScope.launch(ioDispatcher) {
                var isTimeout = false
                var isError = false
                try {
                    val created = SSLSocketFactory.getDefault().createSocket() as SSLSocket
                    socket = created
                    val connectTimeoutMillis = (NetworkPolicy.CONNECT_TIMEOUT_SECONDS * 1_000L).toInt()
                    created.soTimeout = connectTimeoutMillis
                    val params = created.sslParameters
                    params.endpointIdentificationAlgorithm = "HTTPS"
                    if (isHostnameForSni(config.host)) {
                        params.serverNames = listOf(SNIHostName(config.host))
                    }
                    created.sslParameters = params
                    created.connect(
                        InetSocketAddress(config.host, config.port),
                        connectTimeoutMillis,
                    )
                    created.startHandshake()
                    created.soTimeout = 0

                    if (closed.get()) {
                        closeQuietly(created)
                        return@launch
                    }

                    val out = created.outputStream
                    outputStream = out
                    val connectBytes = packetCodec.encodeConnect(
                        clientId = config.clientId,
                        username = config.username,
                        password = config.password,
                        keepAliveSeconds = config.keepAliveSeconds,
                    )
                    writeMutex.withLock {
                        if (closed.get()) {
                            return@withLock
                        }
                        out.write(connectBytes)
                        out.flush()
                    }

                    val input = BufferedInputStream(created.inputStream)
                    while (!closed.get()) {
                        val packet = packetCodec.readPacket(input) ?: break
                        listener.onPacketReceived(packet)
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: SocketTimeoutException) {
                    isTimeout = true
                    isError = true
                } catch (_: IOException) {
                    if (!closed.get()) {
                        isError = true
                    }
                } catch (_: Exception) {
                    if (!closed.get()) {
                        isError = true
                    }
                } finally {
                    val wasAlreadyClosed = closed.getAndSet(true)
                    closeQuietly(socket)
                    socket = null
                    outputStream = null
                    if (!wasAlreadyClosed) {
                        listener.onClosed(
                            isTimeout = isTimeout,
                            isError = isError,
                        )
                    }
                }
            }
        }

        override suspend fun send(
            packetBytes: ByteArray,
        ): Boolean {
            return !closed.get() && withContext(ioDispatcher) {
                writeMutex.withLock {
                    if (closed.get()) {
                        return@withLock false
                    }
                    val out = outputStream ?: return@withLock false
                    try {
                        out.write(packetBytes)
                        out.flush()
                        true
                    } catch (_: IOException) {
                        false
                    }
                }
            }
        }

        override fun close(
            sendDisconnect: Boolean,
        ) {
            if (!closed.compareAndSet(false, true)) {
                return
            }
            val currentSocket = socket
            val currentOutput = outputStream
            applicationScope.launch(ioDispatcher) {
                if (sendDisconnect && currentOutput != null) {
                    writeMutex.withLock {
                        try {
                            currentOutput.write(packetCodec.encodeDisconnect())
                            currentOutput.flush()
                        } catch (_: Exception) {
                        }
                    }
                }
                closeQuietly(currentSocket)
            }
        }

        private fun closeQuietly(
            target: SSLSocket?,
        ) {
            try {
                target?.close()
            } catch (_: Exception) {
            }
        }
    }
}
