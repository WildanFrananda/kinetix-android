package com.kinetix.shop.dto

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.kinetix.shop.core.network.ApiErrorResponseDto
import com.kinetix.shop.core.serialization.BigDecimalSerializer
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.dto.auth.CurrentSessionResponseDto
import com.kinetix.shop.dto.auth.LoginResponseDto
import com.kinetix.shop.dto.auth.SessionTokensResponseDto
import com.kinetix.shop.dto.auth.TwoFactorSetupResponseDto
import com.kinetix.shop.dto.auth.TwoFactorStatusResponseDto
import com.kinetix.shop.dto.call.GetCallResponseDto
import com.kinetix.shop.dto.call.ListCallsResponseDto
import com.kinetix.shop.dto.call.MintIceServersRequestDto
import com.kinetix.shop.dto.call.MintIceServersResponseDto
import com.kinetix.shop.dto.cart.CartResponseDto
import com.kinetix.shop.dto.checkout.CheckoutQuoteRequestDto
import com.kinetix.shop.dto.checkout.CheckoutQuoteResponseDto
import com.kinetix.shop.dto.checkout.CheckoutRequestDto
import com.kinetix.shop.dto.checkout.OrderResponseDto
import com.kinetix.shop.dto.checkout.WaitingRoomStatusDto
import com.kinetix.shop.dto.order.OrderPageResponseDto
import com.kinetix.shop.dto.catalog.CategoryDto
import com.kinetix.shop.dto.catalog.ProductDetailResponseDto
import com.kinetix.shop.dto.catalog.ProductListResponseDto
import com.kinetix.shop.dto.chat.ListConversationsResponseDto
import com.kinetix.shop.dto.chat.ListMessagesResponseDto
import com.kinetix.shop.dto.chat.OpenConversationRequestDto
import com.kinetix.shop.dto.chat.OpenConversationResponseDto
import com.kinetix.shop.dto.notary.EvidenceProofDocumentDto
import com.kinetix.shop.dto.notary.EvidenceProofsEnvelopeDto
import com.kinetix.shop.dto.notary.LiabilityProofDocumentDto
import com.kinetix.shop.dto.notary.LiabilityProofsEnvelopeDto
import com.kinetix.shop.dto.notification.ForgetDeviceRequestDto
import com.kinetix.shop.dto.notification.RegisterDeviceRequestDto
import com.kinetix.shop.dto.notification.RegisterDeviceResponseDto
import com.kinetix.shop.dto.notification.VerifyDeviceRequestDto
import com.kinetix.shop.dto.pricing.DiscountDto
import com.kinetix.shop.dto.pricing.FlashSaleDto
import com.kinetix.shop.dto.pricing.VoucherResponseDto
import com.kinetix.shop.dto.profile.UserProfileResponseDto
import com.kinetix.shop.dto.review.CreateDriverRatingRequestDto
import com.kinetix.shop.dto.review.CreateProductReviewRequestDto
import com.kinetix.shop.dto.review.CreatedDriverRatingResponseDto
import com.kinetix.shop.dto.review.CreatedProductReviewResponseDto
import com.kinetix.shop.dto.review.MerchantReviewsResponseDto
import com.kinetix.shop.dto.review.MyOrderReviewsResponseDto
import com.kinetix.shop.dto.review.ProductReviewsResponseDto
import com.kinetix.shop.dto.search.SearchProductsResponseDto
import com.kinetix.shop.dto.search.SearchSuggestionsResponseDto
import com.kinetix.shop.dto.tracking.CourierLocationPayloadDto
import com.kinetix.shop.dto.tracking.EventSocketInboundEnvelopeDto
import com.kinetix.shop.dto.tracking.EventSocketPingCommandDto
import com.kinetix.shop.dto.tracking.EventSocketSubscribeAckDataDto
import com.kinetix.shop.dto.tracking.EventSocketSubscribeCommandDto
import com.kinetix.shop.dto.tracking.EventSocketSubscribeDataDto
import com.kinetix.shop.dto.tracking.OrderStatusUpdatedPayloadDto
import com.kinetix.shop.dto.wallet.TopUpHistoryResponseDto
import com.kinetix.shop.dto.wallet.TopUpPolicyResponseDto
import com.kinetix.shop.dto.wallet.TopUpRequestDto
import com.kinetix.shop.dto.wallet.TopUpResponseDto
import com.kinetix.shop.dto.wallet.WalletBalanceResponseDto
import java.lang.reflect.Type
import java.math.BigDecimal
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit

class DtoContractDecodeTest {
    private val json = CoreModule.provideJson()
    private val converterFactory = json.asConverterFactory("application/json; charset=UTF-8".toMediaType())
    private val retrofit = Retrofit.Builder()
        .baseUrl("https://api.kinetix.invalid/")
        .addConverterFactory(converterFactory)
        .build()

    private inline fun <reified T> decodeViaRetrofit(
        rawJson: String,
    ): T {
        val type: Type = T::class.java
        val converter = converterFactory.responseBodyConverter(type, emptyArray(), retrofit)
            ?: error("Missing converter for $type")
        @Suppress("UNCHECKED_CAST")
        return converter.convert(rawJson.toResponseBody("application/json".toMediaType())) as T
    }

    @Test
    fun decodesAuthAndProfileDtosThroughRetrofitConverter() {
        val tokens = decodeViaRetrofit<SessionTokensResponseDto>(
            """{"accessToken":"acc-1","refreshToken":"ref-1","expiresIn":900,"tokenType":"Bearer","user":{"id":12,"email":"buyer@kinetix.test","role":"customer","principalId":"11111111-2222-4333-8444-555555555555"}}"""
        )
        assertEquals("customer", tokens.user.role)
        assertEquals(12L, tokens.user.id)

        val loginMfa = decodeViaRetrofit<LoginResponseDto>(
            """{"mfaRequired":true,"challengeToken":"chal-1","expiresIn":300,"passkeys":false}"""
        )
        assertEquals(true, loginMfa.mfaRequired)
        assertNull(loginMfa.accessToken)

        val me = decodeViaRetrofit<CurrentSessionResponseDto>(
            """{"principalId":"11111111-2222-4333-8444-555555555555","userId":12,"email":"buyer@kinetix.test","role":"customer","expiresAt":"2026-11-22T12:00:00Z"}"""
        )
        assertEquals("customer", me.role)

        val setup = decodeViaRetrofit<TwoFactorSetupResponseDto>(
            """{"qrCodeUrl":"otpauth://totp/Kinetix:buyer@kinetix.test?secret=ABC","twoFactorSecret":"ABC","enabled":false}"""
        )
        assertEquals(false, setup.enabled)

        val status = decodeViaRetrofit<TwoFactorStatusResponseDto>(
            """{"enabled":true}"""
        )
        assertEquals(true, status.enabled)

        val profileWithNulls = decodeViaRetrofit<UserProfileResponseDto>(
            """{"id":5,"userId":12,"fullName":"Budi","phoneNumber":"+62812345678","streetAddress":"Jl. Sudirman 1","city":"Jakarta","postalCode":"10220","avatarUrl":null,"latitude":null,"longitude":null}"""
        )
        assertNull(profileWithNulls.avatarUrl)
        assertNull(profileWithNulls.geocodedAt)
    }

    @Test
    fun decodesCatalogAndPricingDtosIncludingPlatformNullsAndJsonNull() {
        val category = decodeViaRetrofit<CategoryDto>(
            """{"id":1,"name":"Audio","slug":"audio"}"""
        )
        assertEquals("audio", category.slug)

        val productList = decodeViaRetrofit<ProductListResponseDto>(
            """{"count":1,"page":1,"page_size":10,"results":[{"id":9,"sku":"SKU-9","title":"Headphones","category":"Audio","category_slug":"audio","price":"89000.00","currency":"IDR","image_url":"","merchant_principal_id":"m-1","weight_grams":null,"available_stock":null,"is_in_stock":null,"stock_status":"unknown"}]}"""
        )
        val summary = productList.results.single()
        assertNull(summary.availableStock)
        assertNull(summary.isInStock)
        assertEquals("unknown", summary.stockStatus)

        val detail = decodeViaRetrofit<ProductDetailResponseDto>(
            """{"id":9,"sku":"SKU-9","title":"Headphones","description":"Studio monitor","category":"Audio","category_slug":"audio","price":"89000.00","currency":"IDR","image_url":"https://img.kinetix.invalid/9.png","merchant_principal_id":"m-1","warehouse_stock":{"sku":"SKU-9","bin_location":null,"available_quantity":null,"reserved_quantity":null,"stock_status":"unknown"}}"""
        )
        assertNull(detail.warehouseStock.binLocation)
        assertEquals("unknown", detail.warehouseStock.stockStatus)

        val nullFlashSale = decodeViaRetrofit<JsonElement>("null")
        assertTrue(nullFlashSale is JsonNull)

        val platformFlashSale = decodeViaRetrofit<FlashSaleDto>(
            """{"id":"fs-1","title":"11.11 Flash","product_id":"SKU-9","flash_price":"75000.00","stock_limit":100,"stock_sold":15,"active":true,"start_time":"2026-11-11T00:00:00Z","end_time":"2026-11-11T23:59:59Z","merchant_principal_id":null}"""
        )
        assertNull(platformFlashSale.merchantPrincipalId)

        val platformDiscount = decodeViaRetrofit<DiscountDto>(
            """{"id":"d-1","title":"Platform 10%","discount_type":"PERCENTAGE","value":"10.00","active":true,"start_time":"2026-11-01T00:00:00Z","end_time":"2026-11-30T00:00:00Z"}"""
        )
        assertNull(platformDiscount.targetProductId)
        assertNull(platformDiscount.merchantPrincipalId)
    }

    @Test
    fun decodesSearchAndReviewDtosWithAbsentFacetsAndNullMerchantId() {
        val suggestions = decodeViaRetrofit<SearchSuggestionsResponseDto>(
            """{"suggestions":["headphones","headset"]}"""
        )
        assertEquals(2, suggestions.suggestions.size)

        val searchWithoutFacets = decodeViaRetrofit<SearchProductsResponseDto>(
            """{"total":1,"hits":[{"id":"SKU-9","merchant_id":"m-1","title":"Headphones","price_minor":8900000,"currency":"IDR"}],"index":{"indexed_through_ms":null,"age_seconds":null,"stale":true}}"""
        )
        assertNull(searchWithoutFacets.facets)
        assertEquals(8900000L, searchWithoutFacets.hits.single().priceMinor)
        assertTrue(searchWithoutFacets.hits.single().categories.isEmpty())

        val productReviews = decodeViaRetrofit<ProductReviewsResponseDto>(
            """{"product_id":"SKU-9","average_rating":4.5,"total_reviews":1,"data":[{"id":"rev-1","product_id":"SKU-9","rating":5,"comment":null,"created_at":"2026-11-10T10:00:00Z","merchant_principal_id":null}],"current_page":1,"last_page":1}"""
        )
        assertNull(productReviews.data.single().merchantPrincipalId)
        assertNull(productReviews.data.single().comment)

        val merchantReviews = decodeViaRetrofit<MerchantReviewsResponseDto>(
            """{"merchant_principal_id":"m-1","average_rating":5.0,"total_reviews":1,"data":[{"id":"rev-1","product_id":"SKU-9","rating":5,"comment":"Great","created_at":"2026-11-10T10:00:00Z","merchant_principal_id":"m-1"}],"current_page":1,"last_page":1}"""
        )
        assertEquals("m-1", merchantReviews.merchantPrincipalId)
    }

    @Test
    fun bigDecimalSerializerDecodesQuotedStringsAndUnquotedNumbersWithoutFloatPrecisionLoss() {
        val fromString = json.decodeFromString(BigDecimalSerializer, """"89000.00"""")
        val fromNumber = json.decodeFromString(BigDecimalSerializer, "202000.55")

        assertEquals(BigDecimal("89000.00"), fromString)
        assertEquals(BigDecimal("202000.55"), fromNumber)
        assertEquals(""""202000.55"""", json.encodeToString(BigDecimalSerializer, fromNumber))
    }

    @Test
    fun decodesCartAndVoucherDtosFromPublishedSamplesIncludingNullAndEmptyVariants() {
        val populatedCart = decodeViaRetrofit<CartResponseDto>(
            """{"customerPrincipalId":"4c2e8a71-5b3d-4f6e-9a1c-7d8e2f3b4a50","items":[{"productId":"KOPI-ARABIKA-250","productTitle":"Kopi Arabika Gayo 250 g","unitPrice":85000,"quantity":2,"categoryId":"kopi","merchantPrincipalId":"a3d5f7b9-2c4e-4a6b-8d0f-1e3a5c7b9d21","lineTotal":170000},{"productId":"GULA-AREN-500","productTitle":"Gula Aren Cair 500 ml","unitPrice":32000,"quantity":1,"categoryId":null,"merchantPrincipalId":null,"lineTotal":32000}],"appliedVoucherCode":"HEMAT10","subtotal":202000,"updatedAt":"2026-10-22T03:15:07.4829137Z"}"""
        )
        assertEquals(2, populatedCart.items.size)
        assertEquals("202000", populatedCart.subtotal.content)
        assertEquals("HEMAT10", populatedCart.appliedVoucherCode)
        assertNull(populatedCart.items[1].categoryId)
        assertNull(populatedCart.items[1].merchantPrincipalId)

        val emptyCart = decodeViaRetrofit<CartResponseDto>(
            """{"customerPrincipalId":"4c2e8a71-5b3d-4f6e-9a1c-7d8e2f3b4a50","items":[],"appliedVoucherCode":null,"subtotal":0,"updatedAt":"2026-10-22T03:15:07.4829137Z"}"""
        )
        assertTrue(emptyCart.items.isEmpty())
        assertNull(emptyCart.appliedVoucherCode)
        assertEquals("0", emptyCart.subtotal.content)

        val buyerVoucher = decodeViaRetrofit<VoucherResponseDto>(
            """{"code":"HARBOLNAS25","title":"Potongan Rp25.000 Harbolnas","discount_type":"FIXED","value":"25000.00","min_spend":"150000.00","max_discount":null,"expires_at":"2026-12-12T16:59:59Z","merchant_principal_id":null}"""
        )
        assertEquals("HARBOLNAS25", buyerVoucher.code)
        assertEquals("25000.00", buyerVoucher.value)
        assertNull(buyerVoucher.maxDiscount)
        assertNull(buyerVoucher.merchantPrincipalId)

        val ownerVoucher = decodeViaRetrofit<VoucherResponseDto>(
            """{"id":"c4d5e6f7-0a1b-4c2d-8e3f-5a6b7c8d9e0f","code":"HARBOLNAS25","title":"Potongan Rp25.000 Harbolnas","discount_type":"FIXED","value":"25000.00","min_spend":"150000.00","max_discount":null,"quota":500,"used_count":137,"active":true,"expires_at":"2026-12-12T16:59:59Z","created_at":"2026-10-22T03:15:00.482913Z","updated_at":"2026-11-02T05:21:44.067390Z","merchant_principal_id":"3f6c1a2e-9b4d-4e7a-8c5f-2d1e0b9a8c7d"}"""
        )
        assertEquals(500, ownerVoucher.quota)
        assertEquals(137, ownerVoucher.usedCount)
    }

    @Test
    fun decodesPaymentWalletAndTopUpDtosFromPublishedSamplesAndEncodesExactTopUpBody() {
        val walletFound = decodeViaRetrofit<WalletBalanceResponseDto>(
            """{"id":4821,"ownerPrincipalId":"0f8b6c1e-5a2d-4c3b-9e7f-1a2b3c4d5e6f","ownerType":"CUSTOMER","exists":true,"availableBalance":1650000.00,"heldOrPendingBalance":0.00,"currency":"IDR"}"""
        )
        assertEquals(4821L, walletFound.id)
        assertTrue(walletFound.exists)
        assertEquals(BigDecimal("1650000.00"), BigDecimal(walletFound.availableBalance.content))
        assertEquals("IDR", walletFound.currency)

        val walletNotYet = decodeViaRetrofit<WalletBalanceResponseDto>(
            """{"id":null,"ownerPrincipalId":"0f8b6c1e-5a2d-4c3b-9e7f-1a2b3c4d5e6f","ownerType":"CUSTOMER","exists":false,"availableBalance":0.00,"heldOrPendingBalance":0.00,"currency":"IDR"}"""
        )
        assertNull(walletNotYet.id)
        assertEquals(false, walletNotYet.exists)
        assertEquals(BigDecimal("0.00"), BigDecimal(walletNotYet.availableBalance.content))

        val policy = decodeViaRetrofit<TopUpPolicyResponseDto>(
            """{"currency":"IDR","maximumAmount":2000000.00,"maximumWalletBalance":2000000.00,"maximumPendingCount":1,"activePendingCount":0,"activePendingReferenceNumber":null,"methods":{"MIDTRANS_VA":{"minimumAmount":20000.00,"adminFeeType":"FLAT","adminFeeAmount":4500.00,"adminFeeBps":0,"expiryMinutes":120,"supportedBanks":["BCA","BNI","BRI","CIMB","PERMATA"]},"MIDTRANS_QRIS":{"minimumAmount":1000.00,"adminFeeType":"PERCENTAGE_BPS_CEIL","adminFeeAmount":0.00,"adminFeeBps":70,"expiryMinutes":15,"supportedBanks":[]}}}"""
        )
        assertEquals("IDR", policy.currency)
        assertEquals(1, policy.maximumPendingCount)
        assertNull(policy.activePendingReferenceNumber)
        assertEquals(BigDecimal("20000.00"), BigDecimal(policy.methods.getValue("MIDTRANS_VA").minimumAmount.content))
        assertEquals(BigDecimal("4500.00"), BigDecimal(policy.methods.getValue("MIDTRANS_VA").adminFeeAmount.content))
        assertEquals(70, policy.methods.getValue("MIDTRANS_QRIS").adminFeeBps)
        assertEquals(15, policy.methods.getValue("MIDTRANS_QRIS").expiryMinutes)

        val topUpCharged = decodeViaRetrofit<TopUpResponseDto>(
            """{"referenceNumber":"TOPUP-7c1e2f0a-3b4d-4e5f-9a8b-1c2d3e4f5a6b","status":"PENDING","amount":150000.00,"adminFee":4500.00,"totalAmount":154500.00,"paymentMethod":"MIDTRANS_VA","instructions":{"bank":"BCA","virtualAccountNumber":"70012845561937","qrCodeUrl":null,"expiresAt":"2026-10-23 12:15:00"}}"""
        )
        assertEquals("PENDING", topUpCharged.status)
        assertEquals(BigDecimal("4500.00"), BigDecimal(topUpCharged.adminFee.content))
        assertEquals(BigDecimal("154500.00"), BigDecimal(topUpCharged.totalAmount.content))
        assertEquals("BCA", topUpCharged.instructions?.bank)
        assertEquals("70012845561937", topUpCharged.instructions?.virtualAccountNumber)
        assertNull(topUpCharged.instructions?.qrCodeUrl)
        assertEquals("2026-10-23 12:15:00", topUpCharged.instructions?.expiresAt)

        val topUpReplayed = decodeViaRetrofit<TopUpResponseDto>(
            """{"referenceNumber":"TOPUP-7c1e2f0a-3b4d-4e5f-9a8b-1c2d3e4f5a6b","status":"SUCCESS","amount":150000.00,"adminFee":4500.00,"totalAmount":154500.00,"paymentMethod":"MIDTRANS_VA","instructions":null}"""
        )
        assertEquals("SUCCESS", topUpReplayed.status)
        assertNull(topUpReplayed.instructions)

        val topUpPendingQris = decodeViaRetrofit<TopUpResponseDto>(
            """{"referenceNumber":"TOPUP-3c1f9a2e-7b4d-4e8a-9f60-2d5b8c7a1e43","status":"PENDING","amount":250000.00,"adminFee":1750.00,"totalAmount":251750.00,"paymentMethod":"MIDTRANS_QRIS","instructions":{"bank":null,"virtualAccountNumber":null,"qrCodeUrl":"https://payments.example.com/v2/qris/2f4c6e8a-0b1d-4f3a-8c5e-7a9b1d3f5e60/qr-code","expiresAt":"2026-10-22 10:30:00"}}"""
        )
        assertEquals("MIDTRANS_QRIS", topUpPendingQris.paymentMethod)
        assertEquals(BigDecimal("1750.00"), BigDecimal(topUpPendingQris.adminFee.content))
        assertEquals(BigDecimal("251750.00"), BigDecimal(topUpPendingQris.totalAmount.content))
        assertNull(topUpPendingQris.instructions?.bank)
        assertEquals(
            "https://payments.example.com/v2/qris/2f4c6e8a-0b1d-4f3a-8c5e-7a9b1d3f5e60/qr-code",
            topUpPendingQris.instructions?.qrCodeUrl,
        )

        val topUpConcluded = decodeViaRetrofit<TopUpResponseDto>(
            """{"referenceNumber":"TOPUP-3c1f9a2e-7b4d-4e8a-9f60-2d5b8c7a1e43","status":"EXPIRED","amount":250000.00,"adminFee":1750.00,"totalAmount":251750.00,"paymentMethod":"MIDTRANS_QRIS","instructions":null}"""
        )
        assertEquals("EXPIRED", topUpConcluded.status)
        assertNull(topUpConcluded.instructions)

        val topUpCancelled = decodeViaRetrofit<TopUpResponseDto>(
            """{"referenceNumber":"TOPUP-7c1e2f0a-3b4d-4e5f-9a8b-1c2d3e4f5a6b","status":"CANCELLED","amount":150000.00,"adminFee":4500.00,"totalAmount":154500.00,"paymentMethod":"MIDTRANS_VA","instructions":null}"""
        )
        assertEquals("CANCELLED", topUpCancelled.status)
        assertNull(topUpCancelled.instructions)

        val vaEncoded = json.encodeToString(
            TopUpRequestDto.serializer(),
            TopUpRequestDto(amount = 150000L, paymentMethod = "MIDTRANS_VA", bank = "BCA"),
        )
        assertEquals("""{"amount":150000,"paymentMethod":"MIDTRANS_VA","bank":"BCA"}""", vaEncoded)

        val qrisEncoded = json.encodeToString(
            TopUpRequestDto.serializer(),
            TopUpRequestDto(amount = 250000L, paymentMethod = "MIDTRANS_QRIS", bank = null),
        )
        assertEquals("""{"amount":250000,"paymentMethod":"MIDTRANS_QRIS"}""", qrisEncoded)

        val placedOrder = decodeViaRetrofit<OrderResponseDto>(
            """{"id":"0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f","orderNumber":"ORD-20261022-7F3A9C1B","customerPrincipalId":"4c2e8a71-5b3d-4f6e-9a1c-7d8e2f3b4a50","merchantPrincipalId":"a3d5f7b9-2c4e-4a6b-8d0f-1e3a5c7b9d21","driverPrincipalId":null,"status":"PAID","subtotal":202000,"discountAmount":20200,"appliedVoucher":"HEMAT10","finalTotal":193800,"shippingAddress":"Jl. Contoh Raya No. 12, Menteng, Jakarta Pusat 10310","shippingServiceTier":"KINETIX_REGULAR","baseShippingFee":12000,"shippingDiscount":0,"finalShippingFee":12000,"distanceKm":7.42,"shippingQuoteBasis":"DISTANCE_QUOTED","createdAt":"2026-10-22T03:15:07.4829137Z","items":[{"id":"5e8a2c4f-7b1d-4e3a-9c6f-2d4b8e1a7c30","productId":"KOPI-ARABIKA-250","productTitle":"Kopi Arabika Gayo 250 g","unitPrice":85000,"quantity":2,"lineSubtotal":170000},{"id":"9c3e5a7b-1d2f-4b6e-8a0c-4e6a8c2e0b51","productId":"GULA-AREN-500","productTitle":"Gula Aren Cair 500 ml","unitPrice":32000,"quantity":1,"lineSubtotal":32000}]}"""
        )
        assertEquals("0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f", placedOrder.id)
        assertEquals("ORD-20261022-7F3A9C1B", placedOrder.orderNumber)
        assertNull(placedOrder.driverPrincipalId)
        assertEquals("PAID", placedOrder.status)
        assertEquals("HEMAT10", placedOrder.appliedVoucher)
        assertEquals(BigDecimal("193800"), BigDecimal(placedOrder.finalTotal.content))
        assertEquals(2, placedOrder.items.size)

        val deliveredOrder = decodeViaRetrofit<OrderResponseDto>(
            """{"id":"0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f","orderNumber":"ORD-20261022-7F3A9C1B","customerPrincipalId":"4c2e8a71-5b3d-4f6e-9a1c-7d8e2f3b4a50","merchantPrincipalId":"a3d5f7b9-2c4e-4a6b-8d0f-1e3a5c7b9d21","driverPrincipalId":"e7b1c3d5-9f2a-4b6c-8e0d-3a5c7e9b1d42","status":"DELIVERED","subtotal":202000,"discountAmount":0,"appliedVoucher":null,"finalTotal":214000,"shippingAddress":"Jl. Contoh Raya No. 12","shippingServiceTier":"KINETIX_REGULAR","baseShippingFee":12000,"shippingDiscount":0,"finalShippingFee":12000,"distanceKm":7.42,"shippingQuoteBasis":"DISTANCE_QUOTED","createdAt":"2026-10-22T03:15:07.482913Z","items":[]}"""
        )
        assertEquals("DELIVERED", deliveredOrder.status)
        assertEquals("e7b1c3d5-9f2a-4b6c-8e0d-3a5c7e9b1d42", deliveredOrder.driverPrincipalId)
        assertNull(deliveredOrder.appliedVoucher)

        val waitingRoom = decodeViaRetrofit<WaitingRoomStatusDto>(
            """{"active":true,"admitted":false,"position":12,"ahead":11,"totalQueued":45,"pollAfterSeconds":5,"expiresInSeconds":null}"""
        )
        assertTrue(waitingRoom.active)
        assertEquals(false, waitingRoom.admitted)
        assertEquals(12, waitingRoom.position)
        assertEquals(5, waitingRoom.pollAfterSeconds)

        val checkoutWithDefaultVoucher = json.encodeToString(
            CheckoutRequestDto.serializer(),
            CheckoutRequestDto(
                shippingAddress = "Jl. Contoh Raya No. 12",
                recipientName = "Siti Rahmawati",
                recipientPhone = "081200001234",
                shippingServiceTier = null,
                voucherCode = null,
            ),
        )
        assertEquals(
            """{"shippingAddress":"Jl. Contoh Raya No. 12","recipientName":"Siti Rahmawati","recipientPhone":"081200001234"}""",
            checkoutWithDefaultVoucher,
        )

        val checkoutWithExcludedVoucher = json.encodeToString(
            CheckoutRequestDto.serializer(),
            CheckoutRequestDto(
                shippingAddress = "Jl. Contoh Raya No. 12",
                recipientName = "Siti Rahmawati",
                recipientPhone = "081200001234",
                shippingServiceTier = "KINETIX_REGULAR",
                voucherCode = "",
            ),
        )
        assertEquals(
            """{"shippingAddress":"Jl. Contoh Raya No. 12","recipientName":"Siti Rahmawati","recipientPhone":"081200001234","shippingServiceTier":"KINETIX_REGULAR","voucherCode":""}""",
            checkoutWithExcludedVoucher,
        )

        val orderPage = decodeViaRetrofit<OrderPageResponseDto>(
            """{"items":[{"id":"0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f","orderNumber":"ORD-20261022-7F3A9C1B","customerPrincipalId":"4c2e8a71-5b3d-4f6e-9a1c-7d8e2f3b4a50","merchantPrincipalId":"a3d5f7b9-2c4e-4a6b-8d0f-1e3a5c7b9d21","driverPrincipalId":"e7b1c3d5-9f2a-4b6c-8e0d-3a5c7e9b1d42","status":"DELIVERED","subtotal":202000,"discountAmount":20200,"appliedVoucher":"HEMAT10","finalTotal":193800,"shippingAddress":"Jl. Contoh Raya No. 12","shippingServiceTier":"KINETIX_REGULAR","baseShippingFee":12000,"shippingDiscount":0,"finalShippingFee":12000,"distanceKm":7.42,"shippingQuoteBasis":"DISTANCE_QUOTED","createdAt":"2026-10-22T03:15:07.482913Z","items":[]}],"page":1,"pageSize":10,"totalCount":1}"""
        )
        assertEquals(1, orderPage.page)
        assertEquals(10, orderPage.pageSize)
        assertEquals(1, orderPage.totalCount)
        assertEquals(1, orderPage.items.size)
        assertEquals("DELIVERED", orderPage.items.single().status)
    }

    @Test
    fun decodesEdgeBuyerSocketDtosIncludingNullableVariantsThroughRetrofitConverter() {
        val pongEnvelope = decodeViaRetrofit<EventSocketInboundEnvelopeDto>(
            """{"event":"system.pong","eventId":"019a0000-0000-7000-8000-000000000007","requestId":"req-buyer-ping-1","schemaVersion":1,"occurredAt":"2026-11-16T03:18:00Z","sentAt":"2026-11-16T03:18:00Z","data":{}}"""
        )
        assertEquals("system.pong", pongEnvelope.event)
        assertEquals("req-buyer-ping-1", pongEnvelope.requestId)

        val subscribeAckEnvelope = decodeViaRetrofit<EventSocketInboundEnvelopeDto>(
            """{"event":"command.ack","eventId":"019a0000-0000-7000-8000-000000000008","requestId":"req-sub-1","schemaVersion":1,"occurredAt":"2026-11-16T03:18:05Z","sentAt":"2026-11-16T03:18:05Z","data":{"subscribed":true,"orderId":"019a0000-0000-7000-8000-000000000101","orderNumber":"ORD-2026-4812"}}"""
        )
        val subscribeAckData = json.decodeFromJsonElement<EventSocketSubscribeAckDataDto>(
            requireNotNull(subscribeAckEnvelope.data),
        )
        assertEquals(true, subscribeAckData.subscribed)
        assertNull(subscribeAckData.unsubscribed)
        assertEquals("019a0000-0000-7000-8000-000000000101", subscribeAckData.orderId)
        assertEquals("ORD-2026-4812", subscribeAckData.orderNumber)

        val unsubscribeAckEnvelope = decodeViaRetrofit<EventSocketInboundEnvelopeDto>(
            """{"event":"command.ack","eventId":"019a0000-0000-7000-8000-000000000009","requestId":"req-unsub-1","schemaVersion":1,"occurredAt":"2026-11-16T03:43:00Z","sentAt":"2026-11-16T03:43:00Z","data":{"unsubscribed":true,"orderId":"019a0000-0000-7000-8000-000000000101"}}"""
        )
        val unsubscribeAckData = json.decodeFromJsonElement<EventSocketSubscribeAckDataDto>(
            requireNotNull(unsubscribeAckEnvelope.data),
        )
        assertEquals(true, unsubscribeAckData.unsubscribed)
        assertNull(unsubscribeAckData.orderNumber)

        val retryableErrorEnvelope = decodeViaRetrofit<EventSocketInboundEnvelopeDto>(
            """{"event":"command.error","requestId":"req-sub-1","schemaVersion":1,"occurredAt":"2026-11-16T02:40:00Z","error":{"code":"UPSTREAM_UNAVAILABLE","reason":"upstream_unavailable","message":"Upstream service is temporarily unavailable.","retryable":true}}"""
        )
        assertEquals("UPSTREAM_UNAVAILABLE", retryableErrorEnvelope.error?.code)
        assertEquals(true, retryableErrorEnvelope.error?.retryable)
        assertNull(retryableErrorEnvelope.eventId)
        assertNull(retryableErrorEnvelope.sentAt)

        val locationEnvelope = decodeViaRetrofit<EventSocketInboundEnvelopeDto>(
            """{"event":"courier.location.updated","eventId":"019a0000-0000-7000-8000-000000000010","schemaVersion":1,"orderId":"ORD-2026-4812","sequence":null,"occurredAt":"2026-11-16T03:20:00Z","data":{"driverId":17,"latitude":-6.1781,"longitude":106.8235,"bearingDeg":87.5,"speedKmh":21.6,"recordedAt":"2026-11-16T03:19:59.500000Z"}}"""
        )
        val locationPayload = json.decodeFromJsonElement<CourierLocationPayloadDto>(
            requireNotNull(locationEnvelope.data),
        )
        assertEquals("ORD-2026-4812", locationEnvelope.orderId)
        assertNull(locationEnvelope.sequence)
        assertEquals(17L, locationPayload.driverId)
        assertEquals(-6.1781, locationPayload.latitude, 0.00001)
        assertEquals(106.8235, locationPayload.longitude, 0.00001)
        assertEquals(87.5, locationPayload.bearingDeg)
        assertEquals(21.6, locationPayload.speedKmh)

        val locationWithNullTelemetry = decodeViaRetrofit<CourierLocationPayloadDto>(
            """{"driverId":17,"latitude":-6.1781,"longitude":106.8235,"bearingDeg":null,"speedKmh":null,"recordedAt":"2026-11-16T03:20:05Z"}"""
        )
        assertNull(locationWithNullTelemetry.bearingDeg)
        assertNull(locationWithNullTelemetry.speedKmh)

        val subscribeEncoded = json.encodeToString(
            EventSocketSubscribeCommandDto.serializer(),
            EventSocketSubscribeCommandDto(
                event = "subscription.subscribe",
                requestId = "req-sub-1",
                schemaVersion = 1,
                data = EventSocketSubscribeDataDto(
                    orderId = "019a0000-0000-7000-8000-000000000101",
                ),
            ),
        )
        assertEquals(
            """{"event":"subscription.subscribe","requestId":"req-sub-1","schemaVersion":1,"data":{"orderId":"019a0000-0000-7000-8000-000000000101"}}""",
            subscribeEncoded,
        )

        val pingEncoded = json.encodeToString(
            EventSocketPingCommandDto.serializer(),
            EventSocketPingCommandDto(
                event = "system.ping",
                requestId = "req-ping-1",
                schemaVersion = 1,
            ),
        )
        assertEquals(
            """{"event":"system.ping","requestId":"req-ping-1","schemaVersion":1,"data":{}}""",
            pingEncoded,
        )
    }

    @Test
    fun decodesReviewWriteDtosAnd409ReviewIdFromPublishedSamplesThroughRetrofitConverter() {
        val createdProductReview = decodeViaRetrofit<CreatedProductReviewResponseDto>(
            """{"product_id":"KOPI-GAYO-250G","merchant_principal_id":"5b2e8c1d-7a4f-4e6b-8c9d-1f3a5b7c9e2d","rating":5,"comment":"Kopinya segar, kemasan rapi.","id":"019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d","updated_at":"2026-10-22T03:15:00.000000Z","created_at":"2026-10-22T03:15:00.000000Z"}"""
        )
        assertEquals("019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d", createdProductReview.id)
        assertEquals("KOPI-GAYO-250G", createdProductReview.productId)
        assertEquals(5, createdProductReview.rating)

        val createdProductReviewWithNulls = decodeViaRetrofit<CreatedProductReviewResponseDto>(
            """{"product_id":"KOPI-GAYO-250G","merchant_principal_id":null,"rating":4,"comment":null,"id":"019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9e","created_at":"2026-10-22T03:15:00.000000Z"}"""
        )
        assertNull(createdProductReviewWithNulls.merchantPrincipalId)
        assertNull(createdProductReviewWithNulls.comment)
        assertNull(createdProductReviewWithNulls.updatedAt)

        val createdDriverRating = decodeViaRetrofit<CreatedDriverRatingResponseDto>(
            """{"driver_principal_id":"a3c5e7f9-2b4d-4f6a-8c1e-3d5f7a9b1c2e","rating":4,"comment":"Kurir ramah dan tepat waktu.","id":"019a0b4f-0a1b-7c2d-8e3f-5a6b7c8d9e0f","updated_at":"2026-10-22T03:15:00.000000Z","created_at":"2026-10-22T03:15:00.000000Z"}"""
        )
        assertEquals("019a0b4f-0a1b-7c2d-8e3f-5a6b7c8d9e0f", createdDriverRating.id)
        assertEquals("a3c5e7f9-2b4d-4f6a-8c1e-3d5f7a9b1c2e", createdDriverRating.driverPrincipalId)
        assertEquals(4, createdDriverRating.rating)

        val conflict409 = decodeViaRetrofit<ApiErrorResponseDto>(
            """{"error":"REQUEST_REFUSED","message":"this product from this order has already been reviewed. Nothing was saved.","review_id":"019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d","traceId":"6f1c2b9e-3d4a-4f5e-8a7b-9c0d1e2f3a4b"}"""
        )
        assertEquals("REQUEST_REFUSED", conflict409.error)
        assertEquals("019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d", conflict409.reviewId)

        val productRequestWithoutComment = json.encodeToString(
            CreateProductReviewRequestDto.serializer(),
            CreateProductReviewRequestDto(
                orderId = "8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a",
                productId = "KOPI-GAYO-250G",
                rating = 5,
                comment = null,
            ),
        )
        assertEquals(
            """{"order_id":"8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a","product_id":"KOPI-GAYO-250G","rating":5}""",
            productRequestWithoutComment,
        )

        val driverRequestWithComment = json.encodeToString(
            CreateDriverRatingRequestDto.serializer(),
            CreateDriverRatingRequestDto(
                orderId = "8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a",
                rating = 4,
                comment = "Kurir ramah",
            ),
        )
        assertEquals(
            """{"order_id":"8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a","rating":4,"comment":"Kurir ramah"}""",
            driverRequestWithComment,
        )
    }

    @Test
    fun decodesB1ThroughB8EnhancementDtosThroughRetrofitConverter() {
        val quoteRequestJson = json.encodeToString(
            CheckoutQuoteRequestDto.serializer(),
            CheckoutQuoteRequestDto(
                shippingAddress = "Jl. Sudirman No. 10, Jakarta",
                shippingServiceTier = "KINETIX_REGULAR",
                voucherCode = "HEMAT20",
            ),
        )
        assertTrue(quoteRequestJson.contains("KINETIX_REGULAR"))

        val quote = decodeViaRetrofit<CheckoutQuoteResponseDto>(
            """{"merchantPrincipalId":"m-1","merchantStoreName":"Kopi Nusantara","subtotal":200000,"discountAmount":20000,"appliedVoucher":"HEMAT20","selectedServiceTier":"KINETIX_REGULAR","baseShippingFee":9000,"shippingDiscount":0,"finalShippingFee":9000,"finalTotal":189000,"distanceKm":4.5,"parcelWeightGrams":1000,"tiers":[{"serviceTier":"KINETIX_REGULAR","serviceName":"Kinetix Regular Freight","estimatedDeliveryTime":"1 - 3 Hari","distanceKm":4.5,"isAvailable":true,"unavailableReason":null,"baseShippingFee":9000,"estimatedFinalTotal":189000}]}"""
        )
        assertEquals("Kopi Nusantara", quote.merchantStoreName)
        assertEquals(BigDecimal("189000"), BigDecimal(quote.finalTotal.content))
        assertEquals(1, quote.tiers.size)
        assertTrue(quote.tiers.single().isAvailable)

        val meWith2fa = decodeViaRetrofit<CurrentSessionResponseDto>(
            """{"principalId":"p-1","userId":12,"email":"buyer@kinetix.test","role":"customer","expiresAt":"2026-12-28T12:00:00Z","isTwoFactorEnabled":true}"""
        )
        assertEquals(true, meWith2fa.isTwoFactorEnabled)

        val myReviews = decodeViaRetrofit<MyOrderReviewsResponseDto>(
            """{"order_id":"8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a","product_reviews":[{"id":"r-1","product_id":"SKU-1","merchant_principal_id":"m-1","rating":5,"comment":"Mantap","created_at":"2026-12-28T00:00:00Z","updated_at":"2026-12-28T00:00:00Z"}],"driver_rating":{"id":"d-1","driver_principal_id":"drv-1","rating":4,"comment":null,"created_at":"2026-12-28T00:00:00Z","updated_at":"2026-12-28T00:00:00Z"}}"""
        )
        assertEquals(1, myReviews.productReviews.size)
        assertEquals(4, myReviews.driverRating?.rating)

        val topUpHistory = decodeViaRetrofit<TopUpHistoryResponseDto>(
            """{"items":[{"referenceNumber":"TOPUP-1","status":"SUCCESS","amount":50000,"adminFee":4500,"totalAmount":54500,"paymentMethod":"MIDTRANS_VA","bank":"BCA","createdAt":"2026-12-28T00:00:00Z"}],"page":1,"pageSize":20,"totalCount":1}"""
        )
        assertEquals(1L, topUpHistory.totalCount)
        assertEquals("BCA", topUpHistory.items.single().bank)

        val statusPayload = decodeViaRetrofit<OrderStatusUpdatedPayloadDto>(
            """{"orderNumber":"ORD-1","awbNumber":"KNX-1","status":"picked_up","milestone":"PICKED_UP","courierPrincipalId":"drv-1","assignedAt":"2026-12-28T00:00:00Z","deliveredAt":null,"eventSequence":3}"""
        )
        assertEquals("PICKED_UP", statusPayload.milestone)
        assertEquals(3L, statusPayload.eventSequence)
    }

    @Test
    fun decodesNotaryLiabilityAndEvidenceProofDtosFromPublishedSamples() {
        val liabilityEnvelope = decodeViaRetrofit<LiabilityProofsEnvelopeDto>(
            """{"epoch":"190","asOf":"2026-10-22T00:00:00Z","digest":"0x2c07490320a82afe293e3576a8cca22b2cf977e216225260a25fe61101e50268","ledger":{"chainId":"84532","address":"0x1111111111111111111111111111111111111111"},"proofs":[{"format":"kinetix.notary.inclusion.v2","scheme":2,"chainId":"84532","ledger":"0x1111111111111111111111111111111111111111","epoch":"190","commitment":"0x428d2e2de626d9b0020271e5155f1c67ecaf791e3b4f93a97fc803d3589ee152","amount":"15000000","index":"5","siblings":[{"hash":"0x4cbf","sum":"0"}],"account":{"holder":"0f8b6c1e-5a2d-4c3b-9e7f-1a2b3c4d5e6f","kind":"customer_balance","salt":"0xc47d","secret":"0x5e5e"},"statement":{"court":"0x2222","signature":"0x5432"}}]}"""
        )
        assertEquals("190", liabilityEnvelope.epoch)
        assertEquals("84532", liabilityEnvelope.ledger.chainId)
        assertEquals(1, liabilityEnvelope.proofs.size)

        val liabilityDoc = json.decodeFromJsonElement<LiabilityProofDocumentDto>(
            liabilityEnvelope.proofs.single(),
        )
        assertEquals("kinetix.notary.inclusion.v2", liabilityDoc.format)
        assertEquals("15000000", liabilityDoc.amount)
        assertEquals("customer_balance", liabilityDoc.account?.kind)
        assertEquals("0x2222", liabilityDoc.statement?.court)

        val emptyLiabilityEnvelope = decodeViaRetrofit<LiabilityProofsEnvelopeDto>(
            """{"epoch":"190","asOf":"2026-10-22T00:00:00Z","digest":"0x2c07","ledger":{"chainId":"84532","address":"0x1111"},"proofs":[]}"""
        )
        assertTrue(emptyLiabilityEnvelope.proofs.isEmpty())

        val orderEvidenceEnvelope = decodeViaRetrofit<EvidenceProofsEnvelopeDto>(
            """{"proofs":[{"format":"kinetix.notary.evidence.v1","scheme":1,"chainId":"84532","registry":"0x4444444444444444444444444444444444444444","batch":{"stream":"delivery","number":"17","previousDigest":"0xb254","root":"0xe5a6","leafCount":"3","throughTransaction":"88231","throughSequence":"0","closedAt":"1792627200","digest":"0xffd5"},"record":{"transaction":"88214","sequence":"0","delivery":{"orderNumber":"ORD-20261021-3F9A1C7B","driverPrincipalId":"b4d1f6a2","photoSha256":"0x413d","signatureSha256":"0x9477","deliveredAt":"2026-10-21T09:42:07.305118Z"}},"salt":"0xbc8c","index":"1","siblings":["0x844f","0xecbc"]}],"pending":1}"""
        )
        assertEquals(1, orderEvidenceEnvelope.pending)
        val deliveryDoc = json.decodeFromJsonElement<EvidenceProofDocumentDto>(
            orderEvidenceEnvelope.proofs.single(),
        )
        assertEquals("delivery", deliveryDoc.batch.stream)
        assertEquals("ORD-20261021-3F9A1C7B", deliveryDoc.record.delivery?.orderNumber)

        val reviewEvidenceEnvelope = decodeViaRetrofit<EvidenceProofsEnvelopeDto>(
            """{"proofs":[{"format":"kinetix.notary.evidence.v1","scheme":1,"chainId":"84532","registry":"0x4444444444444444444444444444444444444444","batch":{"stream":"review","number":"9","previousDigest":"0xe2ed","root":"0xd5fa","leafCount":"5","throughTransaction":"730455","throughSequence":"12","closedAt":"1792627200","digest":"0xbd81"},"record":{"transaction":"730448","sequence":"10","review":{"reviewId":"5e8a2c4f-1b7d-4e9a-8c3f-2d6b9a0e1f47","kind":1,"orderId":"ORD-20261021-3F9A1C7B","subjectId":"1287","authorPrincipalId":"0f8b","merchantPrincipalId":"7c2e","rating":5,"commentSha256":"0x4a10","createdAt":"2026-10-21T12:03:55.420861Z"}},"salt":"0xa859","index":"2","siblings":["0x3b90"]}],"pending":0}"""
        )
        assertEquals(0, reviewEvidenceEnvelope.pending)
        val reviewDoc = json.decodeFromJsonElement<EvidenceProofDocumentDto>(
            reviewEvidenceEnvelope.proofs.single(),
        )
        assertEquals("review", reviewDoc.batch.stream)
        assertEquals(5, reviewDoc.record.review?.rating)
        assertEquals("5e8a2c4f-1b7d-4e9a-8c3f-2d6b9a0e1f47", reviewDoc.record.review?.reviewId)
    }

    @Test
    fun decodesAndEncodesNotificationDeviceDtosFromPublishedSamples() {
        val registerEncoded = json.encodeToString(
            RegisterDeviceRequestDto.serializer(),
            RegisterDeviceRequestDto(
                deviceToken = "f7Kq2mXr0Ts:APA91bG3example",
                platform = "ANDROID",
            ),
        )
        assertEquals(
            """{"device_token":"f7Kq2mXr0Ts:APA91bG3example","platform":"ANDROID"}""",
            registerEncoded,
        )

        val verifyEncoded = json.encodeToString(
            VerifyDeviceRequestDto.serializer(),
            VerifyDeviceRequestDto(
                deviceToken = "f7Kq2mXr0Ts:APA91bG3example",
                nonce = "Vq3tX8mK2pL7wR9cN4bY6hJ1sD5fG0aZ-eU_iO3kQ7w",
            ),
        )
        assertEquals(
            """{"device_token":"f7Kq2mXr0Ts:APA91bG3example","nonce":"Vq3tX8mK2pL7wR9cN4bY6hJ1sD5fG0aZ-eU_iO3kQ7w"}""",
            verifyEncoded,
        )

        val forgetEncoded = json.encodeToString(
            ForgetDeviceRequestDto.serializer(),
            ForgetDeviceRequestDto(
                deviceToken = "f7Kq2mXr0Ts:APA91bG3example",
            ),
        )
        assertEquals(
            """{"device_token":"f7Kq2mXr0Ts:APA91bG3example"}""",
            forgetEncoded,
        )

        val added200 = decodeViaRetrofit<RegisterDeviceResponseDto>(
            """{"registered":true,"already_registered":false}"""
        )
        assertTrue(added200.registered)
        assertEquals(false, added200.alreadyRegistered)
        assertNull(added200.state)
        assertNull(added200.expiresAt)

        val pending202 = decodeViaRetrofit<RegisterDeviceResponseDto>(
            """{"registered":false,"state":"DEVICE_VERIFICATION_PENDING","expires_at":"2026-10-22T03:25:00.481236Z"}"""
        )
        assertEquals(false, pending202.registered)
        assertEquals("DEVICE_VERIFICATION_PENDING", pending202.state)
        assertEquals("2026-10-22T03:25:00.481236Z", pending202.expiresAt)
        assertNull(pending202.alreadyRegistered)
    }

    @Test
    fun decodesCommunicationChatProtoJsonSamples() {
        val openRequestEncoded = json.encodeToString(
            OpenConversationRequestDto.serializer(),
            OpenConversationRequestDto(
                counterpart = "usr_01J9M4K2N7",
                orderNumber = "ORD-2026-0419",
            ),
        )
        assertEquals(
            """{"counterpart":"usr_01J9M4K2N7","orderNumber":"ORD-2026-0419"}""",
            openRequestEncoded,
        )

        val opened = decodeViaRetrofit<OpenConversationResponseDto>(
            """{"conversation":{"id":"conv-1","counterpart":"usr_01J9M4K2N7","orderNumber":"ORD-2026-0419","startedAtMs":"1797936000000","unreadCount":"0","counterpartOnline":true}}"""
        )
        assertEquals("conv-1", opened.conversation.id)
        assertEquals("1797936000000", opened.conversation.startedAtMs?.content)
        assertEquals("0", opened.conversation.unreadCount?.content)
        assertNull(opened.conversation.lastReadMessageId)
        assertTrue(opened.conversation.counterpartOnline)

        val listed = decodeViaRetrofit<ListConversationsResponseDto>(
            """{"conversations":[{"id":"conv-2","counterpart":"usr_01J9C0UR1R","startedAtMs":"1797936050000","unreadCount":"3","lastReadMessageId":"msg-10","counterpartOnline":false}]}"""
        )
        assertEquals(1, listed.conversations.size)
        assertNull(listed.conversations.first().orderNumber)
        assertEquals("msg-10", listed.conversations.first().lastReadMessageId)

        val messagesPage = decodeViaRetrofit<ListMessagesResponseDto>(
            """{"messages":[{"id":"msg-11","conversationId":"conv-2","sender":"usr_01J9C0UR1R","body":"Paket hampir sampai","sentAtMs":"1797936090000","clientMsgId":"cli-11"}],"nextBefore":"msg-11"}"""
        )
        assertEquals(1, messagesPage.messages.size)
        assertEquals("msg-11", messagesPage.nextBefore)
        assertEquals("1797936090000", messagesPage.messages.first().sentAtMs?.content)

        val emptyMessagesPage = decodeViaRetrofit<ListMessagesResponseDto>(
            """{"messages":[]}"""
        )
        assertTrue(emptyMessagesPage.messages.isEmpty())
        assertNull(emptyMessagesPage.nextBefore)
    }

    @Test
    fun decodesCommunicationVoiceCallProtoJsonSamples() {
        val mintReq = json.encodeToString(
            MintIceServersRequestDto.serializer(),
            MintIceServersRequestDto(
                conversationId = "019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d",
                callId = null,
            ),
        )
        assertEquals("""{"conversationId":"019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d"}""", mintReq)

        val iceResp = decodeViaRetrofit<MintIceServersResponseDto>(
            """{"ice":{"iceServers":[{"urls":["turns:turn.wildanfrananda.my.id:443?transport=tcp","turns:turn.wildanfrananda.my.id:5349?transport=tcp"],"username":"1797936900:buyer-1","credential":"hmac-pass"}],"transportPolicy":"ICE_TRANSPORT_POLICY_RELAY","expiresAtMs":"1797936900000","ttlSeconds":900}}"""
        )
        assertEquals("ICE_TRANSPORT_POLICY_RELAY", iceResp.ice.transportPolicy)
        assertEquals(2, iceResp.ice.iceServers.single().urls.size)
        assertEquals(900, iceResp.ice.ttlSeconds)

        val getCallRinging = decodeViaRetrofit<GetCallResponseDto>(
            """{"call":{"id":"call-1","conversationId":"conv-1","orderNumber":"ORD-2026-0419","caller":"usr-1","callee":"usr-2","state":"CALL_STATE_RINGING","endReason":"CALL_END_REASON_UNSPECIFIED","startedAtMs":"1797936000000","durationSeconds":0,"clientCallId":"cc-1"},"sdpOffer":"v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n","pendingIceCandidates":[{"candidate":"candidate:1 1 udp 1 1.2.3.4 9 typ relay","sdpMid":"0","sdpMlineIndex":0}],"ringExpiresAtMs":"1797936040000"}"""
        )
        assertEquals("CALL_STATE_RINGING", getCallRinging.call.state)
        assertEquals(1, getCallRinging.pendingIceCandidates.size)
        assertEquals("1797936040000", getCallRinging.ringExpiresAtMs?.content)

        val getCallSettled = decodeViaRetrofit<GetCallResponseDto>(
            """{"call":{"id":"call-2","conversationId":"conv-1","orderNumber":"ORD-2026-0419","caller":"usr-1","callee":"usr-2","state":"CALL_STATE_ENDED","endReason":"CALL_END_REASON_HANGUP","startedAtMs":"1797935000000","answeredAtMs":"1797935005000","endedAtMs":"1797935099000","durationSeconds":94}}"""
        )
        assertNull(getCallSettled.sdpOffer)
        assertTrue(getCallSettled.pendingIceCandidates.isEmpty())
        assertEquals(94, getCallSettled.call.durationSeconds)

        val listCalls = decodeViaRetrofit<ListCallsResponseDto>(
            """{"calls":[{"id":"call-2","conversationId":"conv-1","orderNumber":"ORD-2026-0419","caller":"usr-1","callee":"usr-2","state":"CALL_STATE_ENDED","endReason":"CALL_END_REASON_HANGUP","startedAtMs":"1797935000000","durationSeconds":94}],"nextBefore":"call-2"}"""
        )
        assertEquals(1, listCalls.calls.size)
        assertEquals("call-2", listCalls.nextBefore)
    }
}
