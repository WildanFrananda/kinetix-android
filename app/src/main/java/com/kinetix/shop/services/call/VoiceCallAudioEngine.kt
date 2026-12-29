package com.kinetix.shop.services.call

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceConfig

interface VoiceCallAudioEngine {
    suspend fun createOffer(
        iceConfig: VoiceCallIceConfig,
        listener: VoiceCallAudioEngineListener,
    ): Result<String>

    suspend fun acceptOfferAndCreateAnswer(
        iceConfig: VoiceCallIceConfig,
        remoteSdpOffer: String,
        pendingRemoteCandidates: List<VoiceCallIceCandidate>,
        listener: VoiceCallAudioEngineListener,
    ): Result<String>

    suspend fun applyRemoteAnswer(
        remoteSdpAnswer: String,
    ): Result<Unit>

    suspend fun addRemoteIceCandidate(
        candidate: VoiceCallIceCandidate,
    )

    fun setMuted(
        muted: Boolean,
    )

    fun setSpeakerphoneEnabled(
        enabled: Boolean,
    )

    fun close()
}
