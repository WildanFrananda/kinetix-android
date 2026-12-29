package com.kinetix.shop.services.call

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCallValidatorTest {
    private val validator = VoiceCallValidator()

    @Test
    fun acceptsValidAudioOnlySdpAndRejectsVideoOrMalformedSdp() {
        val audioOnlySdp = "v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\na=rtpmap:111 opus/48000/2\r\n"
        val okResult = validator.validateAudioOnlySdp(audioOnlySdp)
        assertTrue(okResult is Ok)

        val videoSdp = "$audioOnlySdp\r\nm=video 9 UDP/TLS/RTP/SAVPF 96\r\n"
        val videoResult = validator.validateAudioOnlySdp(videoSdp) as Err
        assertEquals(
            ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_SDP),
            videoResult.failure,
        )

        val missingVersion = "m=audio 9 UDP/TLS/RTP/SAVPF 111\r\n"
        assertTrue(validator.validateAudioOnlySdp(missingVersion) is Err)

        val missingAudio = "v=0\r\ns=-\r\nt=0 0\r\n"
        assertTrue(validator.validateAudioOnlySdp(missingAudio) is Err)

        val oversized = audioOnlySdp + "a=" + "x".repeat(NetworkPolicy.COMMUNICATION_MAX_SDP_BYTES)
        assertTrue(validator.validateAudioOnlySdp(oversized) is Err)

        val controlChar = "v=0\r\nm=audio 9\u0000\r\n"
        assertTrue(validator.validateAudioOnlySdp(controlChar) is Err)
    }

    @Test
    fun validatesIceCandidateFieldLengthsAndMlineBounds() {
        val valid = validator.validateIceCandidate(
            VoiceCallIceCandidate(
                candidate = "  candidate:1 1 udp 16777295 10.0.0.2 5000 typ relay  ",
                sdpMid = "0",
                sdpMlineIndex = 0,
            )
        ) as Ok
        assertEquals("candidate:1 1 udp 16777295 10.0.0.2 5000 typ relay", valid.value.candidate)

        val blankResult = validator.validateIceCandidate(
            VoiceCallIceCandidate("   ", "0", 0)
        ) as Err
        assertEquals(
            ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_ICE),
            blankResult.failure,
        )

        assertTrue(
            validator.validateIceCandidate(
                VoiceCallIceCandidate("candidate:1", "0", -1)
            ) is Err
        )
        assertTrue(
            validator.validateIceCandidate(
                VoiceCallIceCandidate("candidate:1", "0", 17)
            ) is Err
        )
        assertTrue(
            validator.validateIceCandidate(
                VoiceCallIceCandidate("x".repeat(NetworkPolicy.COMMUNICATION_MAX_ICE_CANDIDATE_BYTES + 1), "0", 0)
            ) is Err
        )
    }
}
