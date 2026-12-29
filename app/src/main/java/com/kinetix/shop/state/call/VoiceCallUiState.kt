package com.kinetix.shop.state.call

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallIceTransportPolicy
import com.kinetix.shop.models.call.VoiceCallMediaState
import com.kinetix.shop.models.call.VoiceCallRecord
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatCounterpartRole
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

data class VoiceCallUiState(
    val phase: VoiceCallPhase = VoiceCallPhase.PREPARING,
    val conversationId: ConversationId? = null,
    val callId: CallId? = null,
    val counterpartPrincipalId: PrincipalId = PrincipalId(""),
    val counterpartRole: ChatCounterpartRole = ChatCounterpartRole.PARTICIPANT,
    val orderNumber: OrderNumber? = null,
    val isIncoming: Boolean = false,
    val connectionStatus: ChatConnectionStatus = ChatConnectionStatus.DISCONNECTED,
    val mediaState: VoiceCallMediaState = VoiceCallMediaState.IDLE,
    val transportPolicy: VoiceCallIceTransportPolicy = VoiceCallIceTransportPolicy.RELAY,
    val callState: VoiceCallState = VoiceCallState.UNSPECIFIED,
    val endReason: VoiceCallEndReason = VoiceCallEndReason.UNSPECIFIED,
    val elapsedSeconds: Int = 0,
    val remainingRingSeconds: Int = 40,
    val isMuted: Boolean = false,
    val isSpeakerEnabled: Boolean = false,
    val isMicrophonePermissionGranted: Boolean = false,
    val shouldShowPermissionRationale: Boolean = false,
    val isPermissionPermanentlyDenied: Boolean = false,
    val answeredElsewhere: Boolean = false,
    val recentCalls: ImmutableList<VoiceCallRecord> = persistentListOf(),
    val failure: Failure? = null,
)
