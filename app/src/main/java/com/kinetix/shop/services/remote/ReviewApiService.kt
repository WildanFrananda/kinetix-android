package com.kinetix.shop.services.remote

import com.kinetix.shop.dto.review.CreateDriverRatingRequestDto
import com.kinetix.shop.dto.review.CreateProductReviewRequestDto
import com.kinetix.shop.dto.review.CreatedDriverRatingResponseDto
import com.kinetix.shop.dto.review.CreatedProductReviewResponseDto
import com.kinetix.shop.dto.review.MerchantReviewsResponseDto
import com.kinetix.shop.dto.review.MyOrderReviewsResponseDto
import com.kinetix.shop.dto.review.ProductReviewsResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ReviewApiService {
    @GET("api/v1/reviews/products/{productId}")
    suspend fun listProductReviews(
        @Path("productId") productSku: String,
        @Query("page") page: Int = 1,
    ): Response<ProductReviewsResponseDto>

    @GET("api/v1/reviews/merchants/{merchantPrincipalId}")
    suspend fun listMerchantReviews(
        @Path("merchantPrincipalId") merchantPrincipalId: String,
        @Query("page") page: Int = 1,
    ): Response<MerchantReviewsResponseDto>

    @GET("api/v1/reviews/orders/{orderId}/mine")
    suspend fun getMyOrderReviews(
        @Header("Authorization") bearerToken: String,
        @Path("orderId") orderId: String,
    ): Response<MyOrderReviewsResponseDto>

    @POST("api/v1/reviews/products")
    suspend fun createProductReview(
        @Header("Authorization") bearerToken: String,
        @Body request: CreateProductReviewRequestDto,
    ): Response<CreatedProductReviewResponseDto>

    @POST("api/v1/reviews/drivers")
    suspend fun createDriverRating(
        @Header("Authorization") bearerToken: String,
        @Body request: CreateDriverRatingRequestDto,
    ): Response<CreatedDriverRatingResponseDto>
}
