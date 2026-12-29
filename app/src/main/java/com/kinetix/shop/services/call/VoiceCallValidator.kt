package com.kinetix.shop.services.call

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceCallValidator @Inject constructor() {
    fun validateAudioOnlySdp(
        rawSdp: String,
    ): Result<String> {
        val trimmed = rawSdp.trim()
        if (trimmed.isEmpty()) {
            return Err(ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_SDP))
        }
        val bytes = trimmed.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > NetworkPolicy.COMMUNICATION_MAX_SDP_BYTES || !isValidSdpChars(bytes)) {
            return Err(ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_SDP))
        }

        var hasVersion = false
        var hasAudio = false
        val lines = trimmed.split('\n')
        for (rawLine in lines) {
            val line = rawLine.removeSuffix("\r")
            if (line == "v=0") {
                hasVersion = true
            }
            val lower = line.lowercase()
            if (lower.startsWith("m=audio ")) {
                hasAudio = true
            }
            if (lower == "m=video" || lower.startsWith("m=video ") || lower.startsWith("m=video\t")) {
                return Err(ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_SDP))
            }
        }
        if (!hasVersion || !hasAudio) {
            return Err(ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_SDP))
        }
        return Ok(trimmed)
    }

    fun validateIceCandidate(
        candidate: VoiceCallIceCandidate,
    ): Result<VoiceCallIceCandidate> {
        val cleanedCandidate = candidate.candidate.trim()
        val cleanedMid = candidate.sdpMid.trim()
        val candidateBytes = cleanedCandidate.toByteArray(StandardCharsets.UTF_8)
        val midBytes = cleanedMid.toByteArray(StandardCharsets.UTF_8)
        if (cleanedCandidate.isEmpty() ||
            candidateBytes.size > NetworkPolicy.COMMUNICATION_MAX_ICE_CANDIDATE_BYTES ||
            !isPrintableAscii(candidateBytes)
        ) {
            return Err(ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_ICE))
        }
        if (midBytes.size > NetworkPolicy.COMMUNICATION_MAX_SDP_MID_BYTES ||
            !isPrintableAscii(midBytes)
        ) {
            return Err(ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_ICE))
        }
        if (candidate.sdpMlineIndex < 0 ||
            candidate.sdpMlineIndex > NetworkPolicy.COMMUNICATION_MAX_SDP_MLINE_INDEX
        ) {
            return Err(ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_ICE))
        }
        return Ok(
            VoiceCallIceCandidate(
                candidate = cleanedCandidate,
                sdpMid = cleanedMid,
                sdpMlineIndex = candidate.sdpMlineIndex,
            )
        )
    }

    private fun isValidSdpChars(
        bytes: ByteArray,
    ): Boolean {
        return bytes.all { byte ->
            val unsigned = byte.toInt() and 0xFF
            unsigned == 0x09 || unsigned == 0x0A || unsigned == 0x0D ||
                (unsigned >= 0x20 && unsigned != 0x7F)
        }
    }

    private fun isPrintableAscii(
        bytes: ByteArray,
    ): Boolean {
        return bytes.all { byte ->
            val unsigned = byte.toInt() and 0xFF
            unsigned >= 0x20 && unsigned != 0x7F
        }
    }
}
