package com.kinetix.shop.services.chat

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.models.ids.PrincipalId

object ChatMqttTopics {
    fun outbox(
        principalId: PrincipalId,
        prefix: String = NetworkPolicy.COMMUNICATION_TOPIC_PREFIX,
    ): String {
        return "$prefix/principals/${principalId.value}/outbox"
    }

    fun read(
        principalId: PrincipalId,
        prefix: String = NetworkPolicy.COMMUNICATION_TOPIC_PREFIX,
    ): String {
        return "$prefix/principals/${principalId.value}/read"
    }

    fun messages(
        principalId: PrincipalId,
        prefix: String = NetworkPolicy.COMMUNICATION_TOPIC_PREFIX,
    ): String {
        return "$prefix/principals/${principalId.value}/messages"
    }

    fun receipts(
        principalId: PrincipalId,
        prefix: String = NetworkPolicy.COMMUNICATION_TOPIC_PREFIX,
    ): String {
        return "$prefix/principals/${principalId.value}/receipts"
    }

    fun replies(
        principalId: PrincipalId,
        prefix: String = NetworkPolicy.COMMUNICATION_TOPIC_PREFIX,
    ): String {
        return "$prefix/principals/${principalId.value}/replies"
    }
}
