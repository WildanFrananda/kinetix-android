package com.kinetix.shop.viewmodels.chat

import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.fakes.FakeChatRepository
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatConversation
import com.kinetix.shop.models.chat.ChatMessage
import com.kinetix.shop.models.chat.ChatReadReceiptEvent
import com.kinetix.shop.models.chat.ChatReadState
import com.kinetix.shop.models.chat.ChatRealtimeMessageEvent
import com.kinetix.shop.models.chat.ChatRealtimeReceiptEvent
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.state.chat.ChatInboxLoadedUiState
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatInboxViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadsInboxUpdatesUnreadFromLiveEventsAndReleasesConnectionOnStop() = runTest(testDispatcher) {
        val conv1 = ChatConversation(
            id = ConversationId("conv-1"),
            counterpart = PrincipalId("merchant-1"),
            orderNumber = OrderNumber("ORD-1"),
            startedAtEpochMillis = 1_797_936_000_000L,
            unreadCount = 0L,
            lastReadMessageId = null,
            counterpartOnline = false,
        )
        val conv2 = ChatConversation(
            id = ConversationId("conv-2"),
            counterpart = PrincipalId("courier-1"),
            orderNumber = OrderNumber("ORD-2"),
            startedAtEpochMillis = 1_797_936_100_000L,
            unreadCount = 1L,
            lastReadMessageId = null,
            counterpartOnline = true,
        )
        val repo = FakeChatRepository().apply {
            listConversationsResponder = { Ok(persistentListOf(conv1, conv2)) }
        }
        val sessionRepo = FakeSessionRepository(
            StoredSession(
                accessToken = "jwt",
                refreshToken = "ref",
                expiresAtEpochSeconds = 1_700_000_900L,
                accountId = AccountId(1L),
                principalId = PrincipalId("buyer-1"),
                email = "buyer@kinetix.test",
            )
        )

        val viewModel = ChatInboxViewModel(
            chatRepository = repo,
            sessionExecutionGateway = sessionRepo,
        )
        advanceUntilIdle()

        val initial = viewModel.uiState.value as ChatInboxLoadedUiState
        assertEquals(2, initial.conversations.size)

        viewModel.onScreenStarted()
        advanceUntilIdle()
        assertEquals(1, repo.activeAcquisitions)
        assertEquals(ChatConnectionStatus.LIVE, (viewModel.uiState.value as ChatInboxLoadedUiState).connectionStatus)

        repo.eventFlow.emit(
            ChatRealtimeMessageEvent(
                ChatMessage(
                    id = MessageId("msg-88"),
                    conversationId = ConversationId("conv-2"),
                    sender = PrincipalId("courier-1"),
                    body = "Saya di depan gerbang",
                    sentAtEpochMillis = 1_797_936_200_000L,
                    clientMsgId = "c-88",
                )
            )
        )
        advanceUntilIdle()

        val afterMessage = viewModel.uiState.value as ChatInboxLoadedUiState
        assertEquals(ConversationId("conv-2"), afterMessage.conversations.first().id)
        assertEquals(2L, afterMessage.conversations.first().unreadCount)

        repo.eventFlow.emit(
            ChatRealtimeReceiptEvent(
                ChatReadReceiptEvent(
                    readState = ChatReadState(
                        conversationId = ConversationId("conv-2"),
                        reader = PrincipalId("buyer-1"),
                        lastReadMessageId = MessageId("msg-88"),
                        updatedAtEpochMillis = 1_797_936_210_000L,
                    ),
                    readerUnreadCount = 0L,
                )
            )
        )
        advanceUntilIdle()

        val afterReceipt = viewModel.uiState.value as ChatInboxLoadedUiState
        assertEquals(0L, afterReceipt.conversations.first().unreadCount)
        assertTrue(afterReceipt.conversations.first().lastReadMessageId == MessageId("msg-88"))

        viewModel.onScreenStopped()
        advanceUntilIdle()
        assertEquals(0, repo.activeAcquisitions)
    }
}
