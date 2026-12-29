package com.kinetix.shop.repositories.call

import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.dto.call.CallRecordDto
import com.kinetix.shop.dto.call.GetCallResponseDto
import com.kinetix.shop.dto.call.IceCandidateDto
import com.kinetix.shop.dto.call.IceServerConfigDto
import com.kinetix.shop.dto.call.IceServerDto
import com.kinetix.shop.dto.call.ListCallsResponseDto
import com.kinetix.shop.dto.call.MintIceServersResponseDto
import com.kinetix.shop.fakes.FakeChatMqttClient
import com.kinetix.shop.fakes.FakeCommunicationApiService
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceTransportPolicy
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.services.call.CommunicationCallProtoCodec
import com.kinetix.shop.services.call.VoiceCallValidator
import com.kinetix.shop.services.chat.CommunicationErrorClassifier
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class VoiceCallRepositoryImplTest {
    private val json = CoreModule.provideJson()
    private val errorParser = ApiErrorParser(json)
    private val safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser))
    private val errorClassifier = CommunicationErrorClassifier(errorParser)
    private val mapper = VoiceCallMapper()
    private val codec = CommunicationCallProtoCodec()
    private val validator = VoiceCallValidator()

    private fun signedInSession(): StoredSession {
        return StoredSession(
            accessToken = "jwt-buyer",
            refreshToken = "ref-buyer",
            expiresAtEpochSeconds = 2_000_000_000L,
            accountId = AccountId(1L),
            principalId = PrincipalId("buyer-1"),
            email = "buyer@kinetix.test",
            role = "customer",
        )
    }

    private fun createRepository(
        api: FakeCommunicationApiService,
        mqtt: FakeChatMqttClient,
    ): VoiceCallRepositoryImpl {
        return VoiceCallRepositoryImpl(
            communicationApiService = api,
            chatMqttClient = mqtt,
            callProtoCodec = codec,
            callValidator = validator,
            sessionExecutionGateway = FakeSessionRepository(signedInSession()),
            safeApiCaller = safeApiCaller,
            errorClassifier = errorClassifier,
            mapper = mapper,
        )
    }

    @Test
    fun mintsIceServersGetsCallSnapshotAndListsCallHistory() = runTest {
        val api = FakeCommunicationApiService()
        val mqtt = FakeChatMqttClient()
        api.mintIceServersResponder = { auth, req ->
            assertEquals("Bearer jwt-buyer", auth)
            assertEquals("conv-1", req.conversationId)
            Response.success(
                MintIceServersResponseDto(
                    ice = IceServerConfigDto(
                        iceServers = listOf(
                            IceServerDto(
                                urls = listOf("turns:turn.wildanfrananda.my.id:443?transport=tcp"),
                                username = "1797936900:buyer-1",
                                credential = "hmac-cred",
                            )
                        ),
                        transportPolicy = "ICE_TRANSPORT_POLICY_RELAY",
                        expiresAtMs = JsonPrimitive("1797936900000"),
                        ttlSeconds = 900,
                    )
                )
            )
        }
        api.getCallResponder = { _, callId ->
            Response.success(
                GetCallResponseDto(
                    call = CallRecordDto(
                        id = callId,
                        conversationId = "conv-1",
                        orderNumber = "ORD-2026-0419",
                        caller = "courier-1",
                        callee = "buyer-1",
                        state = "CALL_STATE_RINGING",
                        startedAtMs = JsonPrimitive("1797936000000"),
                    ),
                    sdpOffer = "v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n",
                    pendingIceCandidates = listOf(
                        IceCandidateDto("candidate:1 1 udp 1 1.2.3.4 9 typ relay", "0", 0)
                    ),
                    ringExpiresAtMs = JsonPrimitive("1797936040000"),
                )
            )
        }
        api.listCallsResponder = { _, _, _, _ ->
            Response.success(
                ListCallsResponseDto(
                    calls = listOf(
                        CallRecordDto(
                            id = "call-old",
                            conversationId = "conv-1",
                            orderNumber = "ORD-2026-0419",
                            caller = "buyer-1",
                            callee = "merchant-1",
                            state = "CALL_STATE_ENDED",
                            endReason = "CALL_END_REASON_HANGUP",
                            startedAtMs = JsonPrimitive("1797935000000"),
                            durationSeconds = 94,
                        )
                    ),
                    nextBefore = "call-old",
                )
            )
        }

        val repo = createRepository(api, mqtt)
        val ice = repo.mintIceServers(ConversationId("conv-1")) as Ok
        assertEquals(VoiceCallIceTransportPolicy.RELAY, ice.value.transportPolicy)
        assertEquals(900, ice.value.ttlSeconds)

        val snap = repo.getCall(CallId("call-1")) as Ok
        assertEquals(VoiceCallState.RINGING, snap.value.call.state)
        assertEquals(1, snap.value.pendingIceCandidates.size)
        assertEquals(1_797_936_040_000L, snap.value.ringExpiresAtEpochMillis)

        val history = repo.listCalls(ConversationId("conv-1"), null, 20) as Ok
        assertEquals(1, history.value.calls.size)
        assertEquals(94, history.value.calls.single().durationSeconds)
        assertEquals(VoiceCallEndReason.HANGUP, history.value.calls.single().endReason)
        assertEquals(CallId("call-old"), history.value.nextBefore)
    }

    @Test
    fun mapsCommunicationVoiceCallHttpErrorsAndValidatesOutgoingCommands() = runTest {
        val api = FakeCommunicationApiService()
        val mqtt = FakeChatMqttClient()
        val repo = createRepository(api, mqtt)

        api.mintIceServersResponder = { _, _ ->
            Response.error(
                403,
                """{"error":"call_not_permitted"}""".toResponseBody("application/json".toMediaType()),
            )
        }
        val forbidden = repo.mintIceServers(ConversationId("conv-1")) as Err
        assertEquals(ForbiddenFailure("CHAT_CALL_NOT_PERMITTED"), forbidden.failure)

        api.getCallResponder = { _, _ ->
            Response.error(
                404,
                """{"error":"call_not_found"}""".toResponseBody("application/json".toMediaType()),
            )
        }
        val notFound = repo.getCall(CallId("call-missing")) as Err
        assertEquals(NotFoundFailure("VOICE_CALL_NOT_FOUND"), notFound.failure)

        api.mintIceServersResponder = { _, _ ->
            Response.error(
                409,
                """{"error":"callee_busy"}""".toResponseBody("application/json".toMediaType()),
            )
        }
        val busy = repo.mintIceServers(ConversationId("conv-1")) as Err
        assertEquals(ConflictFailure("VOICE_CALL_CALLEE_BUSY"), busy.failure)

        val badSdp = repo.startCall(
            clientReqId = "req-1",
            clientCallId = "cc-1",
            conversationId = ConversationId("conv-1"),
            callerSessionId = "sess-1",
            sdpOffer = "v=0\r\nm=audio 9\r\nm=video 9\r\n",
        ) as Err
        assertEquals(ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_SDP), badSdp.failure)
        assertTrue(mqtt.sentCallCommands.isEmpty())

        val okStart = repo.startCall(
            clientReqId = "req-2",
            clientCallId = "cc-2",
            conversationId = ConversationId("conv-1"),
            callerSessionId = "sess-1",
            sdpOffer = "v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n",
        )
        assertTrue(okStart is Ok)
        assertEquals(1, mqtt.sentCallCommands.size)
        assertEquals("req-2", mqtt.sentCallCommands.single().second)

        val badIce = repo.sendIceCandidate(
            clientReqId = "req-3",
            callId = CallId("call-1"),
            sessionId = "sess-1",
            candidate = VoiceCallIceCandidate("", "0", 0),
        ) as Err
        assertEquals(ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_ICE), badIce.failure)
    }
}
