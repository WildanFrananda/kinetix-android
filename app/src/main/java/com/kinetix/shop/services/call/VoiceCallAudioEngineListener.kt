package com.kinetix.shop.services.call

import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallMediaState

interface VoiceCallAudioEngineListener {
    fun onLocalIceCandidate(
        candidate: VoiceCallIceCandidate,
    )

    fun onMediaStateChanged(
        state: VoiceCallMediaState,
    )
}
