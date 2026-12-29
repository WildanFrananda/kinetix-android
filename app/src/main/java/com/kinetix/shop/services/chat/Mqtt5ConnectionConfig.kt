package com.kinetix.shop.services.chat

data class Mqtt5ConnectionConfig(
    val host: String,
    val port: Int,
    val clientId: String,
    val username: String,
    val password: ByteArray,
    val keepAliveSeconds: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Mqtt5ConnectionConfig) return false
        return host == other.host &&
            port == other.port &&
            clientId == other.clientId &&
            username == other.username &&
            password.contentEquals(other.password) &&
            keepAliveSeconds == other.keepAliveSeconds
    }

    override fun hashCode(): Int {
        var result = host.hashCode()
        result = 31 * result + port
        result = 31 * result + clientId.hashCode()
        result = 31 * result + username.hashCode()
        result = 31 * result + password.contentHashCode()
        result = 31 * result + keepAliveSeconds
        return result
    }
}
