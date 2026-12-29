package com.kinetix.shop.viewmodels.chat

import androidx.lifecycle.SavedStateHandle
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.TimeoutFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.fakes.FakeChatRepository
import com.kinetix.shop.fakes.FakeClock
import com.kinetix.shop.fakes.FakeRequestIdGenerator
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.chat.ChatCounterpartRole
import com.kinetix.shop.models.chat.ChatMessage
import com.kinetix.shop.models.chat.ChatMessagePage
import com.kinetix.shop.models.chat.ChatOutgoingStatus
import com.kinetix.shop.models.chat.ChatReadReceiptEvent
import com.kinetix.shop.models.chat.ChatReadState
import com.kinetix.shop.models.chat.ChatRealtimeReceiptEvent
import com.kinetix.shop.models.chat.ChatSendMessageReply
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.services.chat.ChatInputValidator
import com.kinetix.shop.services.chat.CommunicationErrorClassifier
import com.kinetix.shop.state.chat.ChatThreadLoadedUiState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatThreadViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val errorClassifier = CommunicationErrorClassifier(ApiErrorParser(CoreModule.provideJson()))

    private fun buyerSession(): StoredSession {
        return StoredSession(
            accessToken = "jwt",
            refreshToken = "ref",
            expiresAtEpochSeconds = 1_700_000_900L,
            accountId = AccountId(5L),
            principalId = PrincipalId("buyer-1"),
            email = "buyer@kinetix.test",
        )
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun opensOrderConversationLoadsMessagesMarksReadPrependsEarlierAndRetriesWithSameClientMsgId() = runTest(testDispatcher) {
        val repo = FakeChatRepository()
        val msg2 = ChatMessage(
            id = MessageId("msg-2"),
            conversationId = ConversationId("conv-1"),
            sender = PrincipalId("merchant-1"),
            body = "Pesanan sedang dikemas",
            sentAtEpochMillis = 1_797_936_002_000L,
            clientMsgId = "m-2",
        )
        val msg1 = ChatMessage(
            id = MessageId("msg-1"),
            conversationId = ConversationId("conv-1"),
            sender = PrincipalId("buyer-1"),
            body = "Halo kak",
            sentAtEpochMillis = 1_797_936_001_000L,
            clientMsgId = "b-1",
        )
        repo.listMessagesResponder = { _, before, _ ->
            if (before == null) {
                Ok(ChatMessagePage(persistentListOf(msg2), MessageId("msg-2")))
            } else {
                Ok(ChatMessagePage(persistentListOf(msg1), null))
            }
        }

        val idGen = FakeRequestIdGenerator().apply {
            queuedIds.addLast("read-req-1")
            queuedIds.addLast("stable-client-msg-id")
        }

        val viewModel = ChatThreadViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "conversationId" to "",
                    "counterpartPrincipalId" to "merchant-1",
                    "orderNumber" to "ORD-2026-0419",
                    "counterpartRole" to "SELLER",
                )
            ),
            chatRepository = repo,
            sessionExecutionGateway = FakeSessionRepository(buyerSession()),
            inputValidator = ChatInputValidator(),
            errorClassifier = errorClassifier,
            requestIdGenerator = idGen,
            clock = FakeClock(1_797_936_010L),
        )
        viewModel.onScreenStarted()
        advanceUntilIdle()

        assertEquals(1, repo.openedCalls.size)
        assertEquals(PrincipalId("merchant-1") to OrderNumber("ORD-2026-0419"), repo.openedCalls.first())
        assertEquals(1, repo.markReadCalls.size)
        assertEquals(MessageId("msg-2"), repo.markReadCalls.first().second)

        val initial = viewModel.uiState.value as ChatThreadLoadedUiState
        assertEquals(ChatCounterpartRole.SELLER, initial.counterpartRole)
        assertEquals(1, initial.items.size)

        viewModel.loadEarlierMessages()
        advanceUntilIdle()
        val afterPrepend = viewModel.uiState.value as ChatThreadLoadedUiState
        assertEquals(2, afterPrepend.items.size)
        assertEquals(MessageId("msg-1"), afterPrepend.items[0].serverMessageId)
        assertEquals(MessageId("msg-2"), afterPrepend.items[1].serverMessageId)
        assertNull(afterPrepend.nextBefore)

        viewModel.onDraftChanged("   ")
        viewModel.sendDraftMessage()
        assertEquals(
            ClientValidationFailure(ClientValidationReason.CHAT_MESSAGE_EMPTY),
            (viewModel.uiState.value as ChatThreadLoadedUiState).validationFailure,
        )

        var attempts = 0
        repo.sendMessageResponder = { convId, body, clientMsgId ->
            attempts += 1
            if (attempts == 1) {
                Err(TimeoutFailure)
            } else {
                Ok(
                    ChatSendMessageReply(
                        correlationId = clientMsgId,
                        status = ChatCommandStatus.ACCEPTED,
                        message = ChatMessage(
                            id = MessageId("msg-3"),
                            conversationId = convId,
                            sender = PrincipalId("buyer-1"),
                            body = body,
                            sentAtEpochMillis = 1_797_936_015_000L,
                            clientMsgId = clientMsgId,
                        ),
                        errorCode = null,
                        duplicate = false,
                        deliveredLive = true,
                    )
                )
            }
        }

        viewModel.onDraftChanged("Mohon tambahkan bubble wrap")
        viewModel.sendDraftMessage()
        advanceUntilIdle()

        val failedState = viewModel.uiState.value as ChatThreadLoadedUiState
        assertEquals(ChatOutgoingStatus.FAILED, failedState.items.last().outgoingStatus)
        assertEquals("stable-client-msg-id", failedState.items.last().clientMsgId)

        viewModel.retryFailedMessage("stable-client-msg-id")
        advanceUntilIdle()

        assertEquals(2, repo.sentCalls.size)
        assertEquals("stable-client-msg-id", repo.sentCalls[0].third)
        assertEquals("stable-client-msg-id", repo.sentCalls[1].third)

        val sentState = viewModel.uiState.value as ChatThreadLoadedUiState
        assertEquals(ChatOutgoingStatus.SENT, sentState.items.last().outgoingStatus)
        assertEquals(MessageId("msg-3"), sentState.items.last().serverMessageId)

        repo.eventFlow.emit(
            ChatRealtimeReceiptEvent(
                ChatReadReceiptEvent(
                    readState = ChatReadState(
                        conversationId = ConversationId("conv-1"),
                        reader = PrincipalId("merchant-1"),
                        lastReadMessageId = MessageId("msg-3"),
                        updatedAtEpochMillis = 1_797_936_020_000L,
                    ),
                    readerUnreadCount = null,
                )
            )
        )
        advanceUntilIdle()

        val readState = viewModel.uiState.value as ChatThreadLoadedUiState
        assertEquals(ChatOutgoingStatus.READ, readState.items.last().outgoingStatus)

        viewModel.onScreenStopped()
        advanceUntilIdle()
    }
}
