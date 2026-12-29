package com.kinetix.shop.services.remote

import com.kinetix.shop.dto.chat.ListConversationsResponseDto
import com.kinetix.shop.dto.chat.ListMessagesResponseDto
import com.kinetix.shop.dto.chat.OpenConversationRequestDto
import com.kinetix.shop.dto.chat.OpenConversationResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface CommunicationApiService {
    @POST("api/v1/conversations")
    suspend fun openConversation(
        @Header("Authorization") authorization: String,
        @Body request: OpenConversationRequestDto,
    ): Response<OpenConversationResponseDto>

    @GET("api/v1/conversations")
    suspend fun listConversations(
        @Header("Authorization") authorization: String,
        @Query("limit") limit: Int? = null,
    ): Response<ListConversationsResponseDto>

    @GET("api/v1/conversations/{conversationId}/messages")
    suspend fun listMessages(
        @Header("Authorization") authorization: String,
        @Path("conversationId") conversationId: String,
        @Query("before") before: String? = null,
        @Query("limit") limit: Int? = null,
    ): Response<ListMessagesResponseDto>
}
