package com.kinetix.shop.fakes

import com.kinetix.shop.dto.review.CreateDriverRatingRequestDto
import com.kinetix.shop.dto.review.CreateProductReviewRequestDto
import com.kinetix.shop.dto.review.CreatedDriverRatingResponseDto
import com.kinetix.shop.dto.review.CreatedProductReviewResponseDto
import com.kinetix.shop.dto.review.MerchantReviewsResponseDto
import com.kinetix.shop.dto.review.MyOrderReviewsResponseDto
import com.kinetix.shop.dto.review.ProductReviewsResponseDto
import com.kinetix.shop.services.remote.ReviewApiService
import retrofit2.Response

class FakeReviewApiService : ReviewApiService {
    var listProductReviewsHandler: (String, Int) -> Response<ProductReviewsResponseDto> = { _, _ ->
        throw UnsupportedOperationException("listProductReviewsHandler not configured")
    }
    var listMerchantReviewsHandler: (String, Int) -> Response<MerchantReviewsResponseDto> = { _, _ ->
        throw UnsupportedOperationException("listMerchantReviewsHandler not configured")
    }
    var getMyOrderReviewsHandler: (String, String) -> Response<MyOrderReviewsResponseDto> = { _, orderId ->
        Response.success(MyOrderReviewsResponseDto(orderId = orderId))
    }
    var createProductReviewHandler: (String, CreateProductReviewRequestDto) -> Response<CreatedProductReviewResponseDto> =
        { _, _ ->
            throw UnsupportedOperationException("createProductReviewHandler not configured")
        }
    var createDriverRatingHandler: (String, CreateDriverRatingRequestDto) -> Response<CreatedDriverRatingResponseDto> =
        { _, _ ->
            throw UnsupportedOperationException("createDriverRatingHandler not configured")
        }

    val submittedProductReviews = mutableListOf<CreateProductReviewRequestDto>()
    val submittedDriverRatings = mutableListOf<CreateDriverRatingRequestDto>()

    override suspend fun listProductReviews(
        productSku: String,
        page: Int,
    ): Response<ProductReviewsResponseDto> {
        return listProductReviewsHandler(productSku, page)
    }

    override suspend fun listMerchantReviews(
        merchantPrincipalId: String,
        page: Int,
    ): Response<MerchantReviewsResponseDto> {
        return listMerchantReviewsHandler(merchantPrincipalId, page)
    }

    override suspend fun getMyOrderReviews(
        bearerToken: String,
        orderId: String,
    ): Response<MyOrderReviewsResponseDto> {
        return getMyOrderReviewsHandler(bearerToken, orderId)
    }

    override suspend fun createProductReview(
        bearerToken: String,
        request: CreateProductReviewRequestDto,
    ): Response<CreatedProductReviewResponseDto> {
        submittedProductReviews.add(request)
        return createProductReviewHandler(bearerToken, request)
    }

    override suspend fun createDriverRating(
        bearerToken: String,
        request: CreateDriverRatingRequestDto,
    ): Response<CreatedDriverRatingResponseDto> {
        submittedDriverRatings.add(request)
        return createDriverRatingHandler(bearerToken, request)
    }
}
