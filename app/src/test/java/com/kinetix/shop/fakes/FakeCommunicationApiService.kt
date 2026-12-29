package com.kinetix.shop.fakes

import com.kinetix.shop.dto.chat.ListConversationsResponseDto
import com.kinetix.shop.dto.chat.ListMessagesResponseDto
import com.kinetix.shop.dto.chat.OpenConversationRequestDto
import com.kinetix.shop.dto.chat.OpenConversationResponseDto
import com.kinetix.shop.services.remote.CommunicationApiService
import retrofit2.Response

class FakeCommunicationApiService : CommunicationApiService {
    var openConversationResponder: (String, OpenConversationRequestDto) -> Response<OpenConversationResponseDto> =
        { _, _ -> throw AssertionError("Unexpected openConversation call") }
    var listConversationsResponder: (String, Int?) -> Response<ListConversationsResponseDto> =
        { _, _ -> Response.success(ListConversationsResponseDto()) }
    var listMessagesResponder: (String, String, String?, Int?) -> Response<ListMessagesResponseDto> =
        { _, _, _, _ -> Response.success(ListMessagesResponseDto()) }

    val openRequests = mutableListOf<OpenConversationRequestDto>()
    val listConversationLimits = mutableListOf<Int?>()
    val listMessagesCalls = mutableListOf<Triple<String, String?, Int?>>()

    override suspend fun openConversation(
        authorization: String,
        request: OpenConversationRequestDto,
    ): Response<OpenConversationResponseDto> {
        openRequests.add(request)
        return openConversationResponder(authorization, request)
    }

    override suspend fun listConversations(
        authorization: String,
        limit: Int?,
    ): Response<ListConversationsResponseDto> {
        listConversationLimits.add(limit)
        return listConversationsResponder(authorization, limit)
    }

    override suspend fun listMessages(
        authorization: String,
        conversationId: String,
        before: String?,
        limit: Int?,
    ): Response<ListMessagesResponseDto> {
        listMessagesCalls.add(Triple(conversationId, before, limit))
        return listMessagesResponder(authorization, conversationId, before, limit)
    }
}
