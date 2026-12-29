package com.kinetix.shop.fakes

import com.kinetix.shop.dto.call.GetCallResponseDto
import com.kinetix.shop.dto.call.ListCallsResponseDto
import com.kinetix.shop.dto.call.MintIceServersRequestDto
import com.kinetix.shop.dto.call.MintIceServersResponseDto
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
    var mintIceServersResponder: (String, MintIceServersRequestDto) -> Response<MintIceServersResponseDto> =
        { _, _ -> throw AssertionError("Unexpected mintIceServers call") }
    var getCallResponder: (String, String) -> Response<GetCallResponseDto> =
        { _, _ -> throw AssertionError("Unexpected getCall call") }
    var listCallsResponder: (String, String, String?, Int?) -> Response<ListCallsResponseDto> =
        { _, _, _, _ -> Response.success(ListCallsResponseDto()) }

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

    override suspend fun mintIceServers(
        authorization: String,
        request: MintIceServersRequestDto,
    ): Response<MintIceServersResponseDto> {
        return mintIceServersResponder(authorization, request)
    }

    override suspend fun getCall(
        authorization: String,
        callId: String,
    ): Response<GetCallResponseDto> {
        return getCallResponder(authorization, callId)
    }

    override suspend fun listCalls(
        authorization: String,
        conversationId: String,
        before: String?,
        limit: Int?,
    ): Response<ListCallsResponseDto> {
        return listCallsResponder(authorization, conversationId, before, limit)
    }
}
