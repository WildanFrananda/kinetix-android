package com.kinetix.shop.services.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import com.kinetix.shop.core.concurrency.IoDispatcher
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceConfig
import com.kinetix.shop.models.call.VoiceCallIceTransportPolicy
import com.kinetix.shop.models.call.VoiceCallMediaState
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

@Singleton
class WebRtcVoiceCallAudioEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : VoiceCallAudioEngine {
    private val engineMutex = Mutex()
    private val factoryInitialized = AtomicBoolean(false)

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var previousAudioMode: Int? = null
    private var activeListener: VoiceCallAudioEngineListener? = null
    private var isMutedState: Boolean = false

    override suspend fun createOffer(
        iceConfig: VoiceCallIceConfig,
        listener: VoiceCallAudioEngineListener,
    ): Result<String> = withContext(ioDispatcher) {
        engineMutex.withLock {
            closeLocked()
            activeListener = listener
            listener.onMediaStateChanged(VoiceCallMediaState.INITIALIZING)
            val pc = openPeerConnectionLocked(iceConfig, listener)
                ?: return@withLock Err(UnavailableFailure("VOICE_CALL_MEDIA_INIT_FAILED", null))

            val offerDesc = createSdpAsync(
                isOffer = true,
                peerConnection = pc,
            ) ?: return@withLock Err(UnavailableFailure("VOICE_CALL_SDP_FAILED", null))

            val localSet = setLocalDescriptionAsync(pc, offerDesc)
            if (!localSet) {
                closeLocked()
                return@withLock Err(UnavailableFailure("VOICE_CALL_SDP_FAILED", null))
            }

            listener.onMediaStateChanged(VoiceCallMediaState.CONNECTING)
            Ok(offerDesc.description)
        }
    }

    override suspend fun acceptOfferAndCreateAnswer(
        iceConfig: VoiceCallIceConfig,
        remoteSdpOffer: String,
        pendingRemoteCandidates: List<VoiceCallIceCandidate>,
        listener: VoiceCallAudioEngineListener,
    ): Result<String> = withContext(ioDispatcher) {
        engineMutex.withLock {
            closeLocked()
            activeListener = listener
            listener.onMediaStateChanged(VoiceCallMediaState.INITIALIZING)
            val pc = openPeerConnectionLocked(iceConfig, listener)
                ?: return@withLock Err(UnavailableFailure("VOICE_CALL_MEDIA_INIT_FAILED", null))

            val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, remoteSdpOffer)
            if (!setRemoteDescriptionAsync(pc, remoteOffer)) {
                closeLocked()
                return@withLock Err(UnavailableFailure("VOICE_CALL_SDP_FAILED", null))
            }

            for (cand in pendingRemoteCandidates) {
                pc.addIceCandidate(
                    IceCandidate(cand.sdpMid, cand.sdpMlineIndex, cand.candidate),
                )
            }

            val answerDesc = createSdpAsync(
                isOffer = false,
                peerConnection = pc,
            ) ?: return@withLock Err(UnavailableFailure("VOICE_CALL_SDP_FAILED", null))

            if (!setLocalDescriptionAsync(pc, answerDesc)) {
                closeLocked()
                return@withLock Err(UnavailableFailure("VOICE_CALL_SDP_FAILED", null))
            }

            listener.onMediaStateChanged(VoiceCallMediaState.CONNECTING)
            Ok(answerDesc.description)
        }
    }

    override suspend fun applyRemoteAnswer(
        remoteSdpAnswer: String,
    ): Result<Unit> = withContext(ioDispatcher) {
        engineMutex.withLock {
            val pc = peerConnection
                ?: return@withLock Err(UnavailableFailure("VOICE_CALL_MEDIA_INIT_FAILED", null))
            val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, remoteSdpAnswer)
            if (!setRemoteDescriptionAsync(pc, remoteAnswer)) {
                return@withLock Err(UnavailableFailure("VOICE_CALL_SDP_FAILED", null))
            }
            Ok(Unit)
        }
    }

    override suspend fun addRemoteIceCandidate(
        candidate: VoiceCallIceCandidate,
    ) {
        withContext(ioDispatcher) {
            engineMutex.withLock {
                peerConnection?.addIceCandidate(
                    IceCandidate(
                        candidate.sdpMid,
                        candidate.sdpMlineIndex,
                        candidate.candidate,
                    ),
                )
            }
        }
    }

    override fun setMuted(
        muted: Boolean,
    ) {
        isMutedState = muted
        localAudioTrack?.setEnabled(!muted)
    }

    override fun setSpeakerphoneEnabled(
        enabled: Boolean,
    ) {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        applyAudioRouting(audioManager, enabled)
    }

    override fun close() {
        closeLocked()
    }

    private fun openPeerConnectionLocked(
        iceConfig: VoiceCallIceConfig,
        listener: VoiceCallAudioEngineListener,
    ): PeerConnection? {
        val factory = ensureFactoryLocked() ?: return null
        configureCommunicationAudioMode()

        val webrtcServers = iceConfig.iceServers.map { server ->
            PeerConnection.IceServer.builder(server.urls)
                .setUsername(server.username)
                .setPassword(server.credential)
                .createIceServer()
        }
        val rtcConfig = PeerConnection.RTCConfiguration(webrtcServers).apply {
            iceTransportsType = when (iceConfig.transportPolicy) {
                VoiceCallIceTransportPolicy.RELAY -> PeerConnection.IceTransportsType.RELAY
                VoiceCallIceTransportPolicy.ALL -> PeerConnection.IceTransportsType.ALL
            }
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                when (newState) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        listener.onMediaStateChanged(VoiceCallMediaState.CONNECTED)
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        listener.onMediaStateChanged(VoiceCallMediaState.RECONNECTING)
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        listener.onMediaStateChanged(VoiceCallMediaState.FAILED)
                    }
                    PeerConnection.IceConnectionState.CLOSED -> {
                        listener.onMediaStateChanged(VoiceCallMediaState.CLOSED)
                    }
                    else -> Unit
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}

            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                val valid = candidate ?: return
                val raw = valid.sdp.trim()
                if (raw.isEmpty()) {
                    return
                }
                listener.onLocalIceCandidate(
                    VoiceCallIceCandidate(
                        candidate = raw,
                        sdpMid = valid.sdpMid.orEmpty(),
                        sdpMlineIndex = valid.sdpMLineIndex,
                    ),
                )
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

            override fun onAddStream(stream: MediaStream?) {}

            override fun onRemoveStream(stream: MediaStream?) {}

            override fun onDataChannel(dataChannel: DataChannel?) {}

            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}

            override fun onTrack(transceiver: RtpTransceiver?) {}
        }

        val pc = factory.createPeerConnection(rtcConfig, observer) ?: return null
        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val createdSource = factory.createAudioSource(audioConstraints)
        val createdTrack = factory.createAudioTrack(LOCAL_AUDIO_TRACK_ID, createdSource)
        createdTrack.setEnabled(!isMutedState)
        pc.addTrack(createdTrack, listOf(LOCAL_MEDIA_STREAM_ID))

        peerConnection = pc
        audioSource = createdSource
        localAudioTrack = createdTrack
        return pc
    }

    private fun ensureFactoryLocked(): PeerConnectionFactory? {
        peerConnectionFactory?.let { existing ->
            return existing
        }
        return try {
            if (factoryInitialized.compareAndSet(false, true)) {
                val initOptions = PeerConnectionFactory.InitializationOptions
                    .builder(context)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(initOptions)
            }
            val adm = JavaAudioDeviceModule.builder(context)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            val factory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .createPeerConnectionFactory()
            adm.release()
            peerConnectionFactory = factory
            factory
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun createSdpAsync(
        isOffer: Boolean,
        peerConnection: PeerConnection,
    ): SessionDescription? {
        val deferred = CompletableDeferred<SessionDescription?>()
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        val observer = object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription?) {
                deferred.complete(description)
            }

            override fun onSetSuccess() {}

            override fun onCreateFailure(error: String?) {
                deferred.complete(null)
            }

            override fun onSetFailure(error: String?) {}
        }
        if (isOffer) {
            peerConnection.createOffer(observer, constraints)
        } else {
            peerConnection.createAnswer(observer, constraints)
        }
        return deferred.await()
    }

    private suspend fun setLocalDescriptionAsync(
        peerConnection: PeerConnection,
        description: SessionDescription,
    ): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        peerConnection.setLocalDescription(
            object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {}
                override fun onSetSuccess() {
                    deferred.complete(true)
                }

                override fun onCreateFailure(error: String?) {}
                override fun onSetFailure(error: String?) {
                    deferred.complete(false)
                }
            },
            description,
        )
        return deferred.await()
    }

    private suspend fun setRemoteDescriptionAsync(
        peerConnection: PeerConnection,
        description: SessionDescription,
    ): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        peerConnection.setRemoteDescription(
            object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {}
                override fun onSetSuccess() {
                    deferred.complete(true)
                }

                override fun onCreateFailure(error: String?) {}
                override fun onSetFailure(error: String?) {
                    deferred.complete(false)
                }
            },
            description,
        )
        return deferred.await()
    }

    private fun configureCommunicationAudioMode() {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        if (previousAudioMode == null) {
            previousAudioMode = audioManager.mode
        }
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        val focusAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(focusAttrs)
            .build()
        audioFocusRequest = request
        audioManager.requestAudioFocus(request)
        applyAudioRouting(audioManager, enabled = false)
    }

    private fun restoreAudioMode() {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            setLegacySpeakerphone(audioManager, false)
        }
        audioFocusRequest?.let { req ->
            audioManager.abandonAudioFocusRequest(req)
        }
        audioFocusRequest = null
        previousAudioMode?.let { mode ->
            audioManager.mode = mode
        }
        previousAudioMode = null
    }

    private fun applyAudioRouting(
        audioManager: AudioManager,
        enabled: Boolean,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val targetType = if (enabled) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            } else {
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            }
            val device = audioManager.availableCommunicationDevices.firstOrNull { info ->
                info.type == targetType
            }
            if (device != null) {
                audioManager.setCommunicationDevice(device)
            } else if (!enabled) {
                audioManager.clearCommunicationDevice()
            }
        } else {
            setLegacySpeakerphone(audioManager, enabled)
        }
    }

    @Suppress("DEPRECATION")
    private fun setLegacySpeakerphone(
        audioManager: AudioManager,
        enabled: Boolean,
    ) {
        audioManager.isSpeakerphoneOn = enabled
    }

    private fun closeLocked() {
        try {
            localAudioTrack?.dispose()
        } catch (_: Throwable) {
        }
        localAudioTrack = null
        try {
            audioSource?.dispose()
        } catch (_: Throwable) {
        }
        audioSource = null
        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Throwable) {
        }
        peerConnection = null
        isMutedState = false
        restoreAudioMode()
        activeListener?.onMediaStateChanged(VoiceCallMediaState.CLOSED)
        activeListener = null
    }

    private companion object {
        const val LOCAL_AUDIO_TRACK_ID = "kinetix-audio-0"
        const val LOCAL_MEDIA_STREAM_ID = "kinetix-stream"
    }
}
