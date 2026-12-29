package com.kinetix.shop.fakes

import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceConfig
import com.kinetix.shop.models.call.VoiceCallMediaState
import com.kinetix.shop.services.call.VoiceCallAudioEngine
import com.kinetix.shop.services.call.VoiceCallAudioEngineListener

class FakeVoiceCallAudioEngine : VoiceCallAudioEngine {
    var offerSdp: String = "v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n"
    var answerSdp: String = "v=0\r\no=- 2 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n"
    var createOfferResult: Result<String>? = null
    var createAnswerResult: Result<String>? = null
    var applyAnswerResult: Result<Unit> = Ok(Unit)

    var lastIceConfig: VoiceCallIceConfig? = null
    var lastRemoteOffer: String? = null
    var lastRemoteAnswer: String? = null
    var activeListener: VoiceCallAudioEngineListener? = null
    val addedRemoteCandidates = mutableListOf<VoiceCallIceCandidate>()
    var mutedState: Boolean = false
    var speakerEnabledState: Boolean = false
    var closeCalls: Int = 0

    override suspend fun createOffer(
        iceConfig: VoiceCallIceConfig,
        listener: VoiceCallAudioEngineListener,
    ): Result<String> {
        lastIceConfig = iceConfig
        activeListener = listener
        listener.onMediaStateChanged(VoiceCallMediaState.CONNECTING)
        return createOfferResult ?: Ok(offerSdp)
    }

    override suspend fun acceptOfferAndCreateAnswer(
        iceConfig: VoiceCallIceConfig,
        remoteSdpOffer: String,
        pendingRemoteCandidates: List<VoiceCallIceCandidate>,
        listener: VoiceCallAudioEngineListener,
    ): Result<String> {
        lastIceConfig = iceConfig
        lastRemoteOffer = remoteSdpOffer
        activeListener = listener
        addedRemoteCandidates.addAll(pendingRemoteCandidates)
        listener.onMediaStateChanged(VoiceCallMediaState.CONNECTED)
        return createAnswerResult ?: Ok(answerSdp)
    }

    override suspend fun applyRemoteAnswer(
        remoteSdpAnswer: String,
    ): Result<Unit> {
        lastRemoteAnswer = remoteSdpAnswer
        activeListener?.onMediaStateChanged(VoiceCallMediaState.CONNECTED)
        return applyAnswerResult
    }

    override suspend fun addRemoteIceCandidate(
        candidate: VoiceCallIceCandidate,
    ) {
        addedRemoteCandidates.add(candidate)
    }

    override fun setMuted(
        muted: Boolean,
    ) {
        mutedState = muted
    }

    override fun setSpeakerphoneEnabled(
        enabled: Boolean,
    ) {
        speakerEnabledState = enabled
    }

    override fun close() {
        closeCalls += 1
        activeListener?.onMediaStateChanged(VoiceCallMediaState.CLOSED)
        activeListener = null
    }
}
