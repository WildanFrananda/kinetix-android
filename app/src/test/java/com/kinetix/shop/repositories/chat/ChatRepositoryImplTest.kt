package com.kinetix.shop.repositories.chat

import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.dto.chat.ChatMessageDto
import com.kinetix.shop.dto.chat.ConversationSummaryDto
import com.kinetix.shop.dto.chat.ListConversationsResponseDto
import com.kinetix.shop.dto.chat.ListMessagesResponseDto
import com.kinetix.shop.dto.chat.OpenConversationResponseDto
import com.kinetix.shop.fakes.FakeChatMqttClient
import com.kinetix.shop.fakes.FakeCommunicationApiService
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.services.chat.CommunicationErrorClassifier
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class ChatRepositoryImplTest {
    private val json = CoreModule.provideJson()
    private val errorParser = ApiErrorParser(json)
    private val safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser))
    private val errorClassifier = CommunicationErrorClassifier(errorParser)
    private val mapper = ChatMapper()

    private fun signedInSession(): StoredSession {
        return StoredSession(
            accessToken = "jwt-buyer",
            refreshToken = "refresh-buyer",
            expiresAtEpochSeconds = 1_700_000_900L,
            accountId = AccountId(7L),
            principalId = PrincipalId("buyer-1"),
            email = "buyer@kinetix.test",
            role = "customer",
        )
    }

    @Test
    fun opensListsConversationsAndMessagesWithProtoJsonInt64Strings() = runTest {
        val api = FakeCommunicationApiService().apply {
            openConversationResponder = { auth, req ->
                assertEquals("Bearer jwt-buyer", auth)
                assertEquals("merchant-1", req.counterpart)
                assertEquals("ORD-2026-0419", req.orderNumber)
                Response.success(
                    OpenConversationResponseDto(
                        conversation = ConversationSummaryDto(
                            id = "conv-1",
                            counterpart = "merchant-1",
                            orderNumber = "ORD-2026-0419",
                            startedAtMs = JsonPrimitive("1797936000000"),
                            unreadCount = JsonPrimitive("2"),
                            lastReadMessageId = "msg-10",
                            counterpartOnline = true,
                        )
                    )
                )
            }
            listConversationsResponder = { _, limit ->
                assertEquals(100, limit)
                Response.success(
                    ListConversationsResponseDto(
                        conversations = listOf(
                            ConversationSummaryDto(
                                id = "conv-1",
                                counterpart = "merchant-1",
                                startedAtMs = JsonPrimitive("1797936000000"),
                                unreadCount = JsonPrimitive("0"),
                                counterpartOnline = false,
                            )
                        )
                    )
                )
            }
            listMessagesResponder = { _, convId, before, limit ->
                assertEquals("conv-1", convId)
                assertEquals("msg-10", before)
                assertEquals(20, limit)
                Response.success(
                    ListMessagesResponseDto(
                        messages = listOf(
                            ChatMessageDto(
                                id = "msg-9",
                                conversationId = "conv-1",
                                sender = "merchant-1",
                                body = "Sudah dikirim",
                                sentAtMs = JsonPrimitive("1797936005000"),
                                clientMsgId = "c-9",
                            )
                        ),
                        nextBefore = "msg-9",
                    )
                )
            }
        }
        val repo = ChatRepositoryImpl(
            communicationApiService = api,
            chatMqttClient = FakeChatMqttClient(),
            sessionExecutionGateway = FakeSessionRepository(signedInSession()),
            safeApiCaller = safeApiCaller,
            errorClassifier = errorClassifier,
            chatMapper = mapper,
        )

        val opened = repo.openConversation(
            counterpart = PrincipalId("merchant-1"),
            orderNumber = OrderNumber("ORD-2026-0419"),
        ) as Ok
        assertEquals(ConversationId("conv-1"), opened.value.id)
        assertEquals(2L, opened.value.unreadCount)
        assertTrue(opened.value.counterpartOnline)
        assertEquals(MessageId("msg-10"), opened.value.lastReadMessageId)

        val listed = repo.listConversations(limit = 999) as Ok
        assertEquals(1, listed.value.size)
        assertNull(listed.value.first().orderNumber)

        val page = repo.listMessages(
            conversationId = ConversationId("conv-1"),
            before = MessageId("msg-10"),
            limit = 20,
        ) as Ok
        assertEquals(1, page.value.messages.size)
        assertEquals(MessageId("msg-9"), page.value.nextBefore)
        assertEquals(1_797_936_005_000L, page.value.messages.first().sentAtEpochMillis)
    }

    @Test
    fun mapsDocumentedCommunicationHttpErrorsAccurately() = runTest {
        val jsonMediaType = "application/json".toMediaType()
        val api = FakeCommunicationApiService()
        val repo = ChatRepositoryImpl(
            communicationApiService = api,
            chatMqttClient = FakeChatMqttClient(),
            sessionExecutionGateway = FakeSessionRepository(signedInSession()),
            safeApiCaller = safeApiCaller,
            errorClassifier = errorClassifier,
            chatMapper = mapper,
        )

        api.openConversationResponder = { _, _ ->
            Response.error(400, """{"error":"conversation_with_self"}""".toResponseBody(jsonMediaType))
        }
        val selfErr = repo.openConversation(PrincipalId("buyer-1")) as Err
        assertEquals(ValidationFailure("CHAT_CONVERSATION_WITH_SELF"), selfErr.failure)

        api.openConversationResponder = { _, _ ->
            Response.error(404, """{"error":"unknown_principal"}""".toResponseBody(jsonMediaType))
        }
        val unknownErr = repo.openConversation(PrincipalId("ghost")) as Err
        assertEquals(NotFoundFailure("CHAT_UNKNOWN_PRINCIPAL"), unknownErr.failure)

        api.listMessagesResponder = { _, _, _, _ ->
            Response.error(404, """{"error":"conversation_not_found"}""".toResponseBody(jsonMediaType))
        }
        val missingConvErr = repo.listMessages(ConversationId("nope")) as Err
        assertEquals(NotFoundFailure("CHAT_CONVERSATION_NOT_FOUND"), missingConvErr.failure)

        api.listConversationsResponder = { _, _ ->
            Response.error(503, """{"error":"dependency_unavailable"}""".toResponseBody(jsonMediaType))
        }
        val unavailableErr = repo.listConversations() as Err
        assertEquals(UnavailableFailure("CHAT_DEPENDENCY_UNAVAILABLE", null), unavailableErr.failure)
    }
}
