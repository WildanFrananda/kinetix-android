package com.kinetix.shop.repositories.pricing

import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.dto.pricing.ApplyVoucherRequestDto
import com.kinetix.shop.dto.pricing.FlashSaleDto
import com.kinetix.shop.dto.pricing.VoucherResponseDto
import com.kinetix.shop.models.ids.CategorySlug
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.VoucherCode
import com.kinetix.shop.models.pricing.DiscountType
import com.kinetix.shop.models.pricing.FlashSale
import com.kinetix.shop.models.pricing.ProductPriceIndication
import com.kinetix.shop.models.pricing.PromotionDiscount
import com.kinetix.shop.models.pricing.VoucherTerms
import com.kinetix.shop.services.remote.PricingApiService
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull

@Singleton
class PricingRepositoryImpl @Inject constructor(
    private val apiService: PricingApiService,
    private val safeApiCaller: SafeApiCaller,
    private val json: Json,
) : PricingRepository {
    constructor(
        apiService: PricingApiService,
        safeApiCaller: SafeApiCaller,
    ) : this(
        apiService = apiService,
        safeApiCaller = safeApiCaller,
        json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        },
    )

    override suspend fun getFlashSale(
        sku: ProductSku,
    ): Result<FlashSale?> {
        return safeApiCaller.execute(
            call = {
                apiService.getFlashSale(
                    productSku = sku.value,
                )
            },
            transform = { element ->
                if (element is JsonNull) {
                    return@execute Ok(null)
                }

                val dto = try {
                    json.decodeFromJsonElement(
                        FlashSaleDto.serializer(),
                        element,
                    )
                } catch (_: SerializationException) {
                    return@execute Err(UnreadableAnswerFailure())
                }

                if (dto.flashPrice.toBigDecimalOrNull() == null) {
                    return@execute Err(UnreadableAnswerFailure())
                }

                Ok(
                    FlashSale(
                        id = dto.id,
                        title = dto.title,
                        productSku = ProductSku(dto.productId),
                        flashPrice = dto.flashPrice,
                        stockLimit = dto.stockLimit,
                        stockSold = dto.stockSold,
                        active = dto.active,
                        startTime = dto.startTime,
                        endTime = dto.endTime,
                        merchantPrincipalId = dto.merchantPrincipalId?.let { PrincipalId(it) },
                    )
                )
            },
        )
    }

    override suspend fun listActiveDiscounts(): Result<List<PromotionDiscount>> {
        return safeApiCaller.execute(
            call = {
                apiService.listDiscounts()
            },
            transform = { dtos ->
                val result = mutableListOf<PromotionDiscount>()
                for ((id, title, discountType, value, targetProductId, targetCategoryId, active, startTime, endTime, merchantPrincipalId) in dtos) {
                    if (value.toBigDecimalOrNull() == null) {
                        return@execute Err(UnreadableAnswerFailure())
                    }
                    val type = when {
                        discountType.equals("PERCENTAGE", ignoreCase = true) -> DiscountType.PERCENTAGE
                        discountType.equals("FIXED", ignoreCase = true) -> DiscountType.FIXED
                        else -> DiscountType.UNKNOWN
                    }
                    result.add(
                        PromotionDiscount(
                            id = id,
                            title = title,
                            discountType = type,
                            value = value,
                            targetProductSku = targetProductId?.let { ProductSku(it) },
                            targetCategorySlug = targetCategoryId?.let { CategorySlug(it) },
                            active = active,
                            startTime = startTime,
                            endTime = endTime,
                            merchantPrincipalId = merchantPrincipalId?.let { PrincipalId(it) },
                        )
                    )
                }
                Ok(result)
            },
        )
    }

    override suspend fun computePriceIndication(
        sku: ProductSku,
        categorySlug: CategorySlug,
        merchantPrincipalId: PrincipalId,
        catalogPrice: String,
        currency: String,
    ): Result<ProductPriceIndication> {
        val baseDecimal = catalogPrice.toBigDecimalOrNull()
            ?: return Err(UnreadableAnswerFailure())

        val flashSale = when (val flashResult = getFlashSale(sku)) {
            is Ok -> flashResult.value
            is Err -> null
        }

        if (flashSale != null && flashSale.active && flashSale.remainingQuota > 0) {
            val flashDecimal = flashSale.flashPrice.toBigDecimalOrNull()
            if (flashDecimal != null && flashDecimal < baseDecimal) {
                return Ok(
                    ProductPriceIndication(
                        catalogPrice = catalogPrice,
                        effectivePrice = flashDecimal.toPlainString(),
                        currency = currency,
                        appliedFlashSale = flashSale,
                        appliedDiscount = null,
                        applicableDiscounts = persistentListOf(),
                    )
                )
            }
        }

        val discounts = when (val discountResult = listActiveDiscounts()) {
            is Ok -> discountResult.value
            is Err -> emptyList()
        }

        val matchingDiscounts = discounts.filter { discount ->
            val targetMatches =
                discount.targetProductSku == sku ||
                    discount.targetCategorySlug == categorySlug ||
                    (discount.targetProductSku == null && discount.targetCategorySlug == null)
            val merchantMatches =
                discount.merchantPrincipalId == null ||
                    discount.merchantPrincipalId == merchantPrincipalId
            discount.active && targetMatches && merchantMatches
        }

        var bestDecimal = baseDecimal
        var bestDiscount: PromotionDiscount? = null
        for (discount in matchingDiscounts) {
            val discountVal = discount.value.toBigDecimalOrNull() ?: continue
            val discountedDecimal = when (discount.discountType) {
                DiscountType.PERCENTAGE -> {
                    val reduction = baseDecimal
                        .multiply(discountVal)
                        .divide(BigDecimal("100"), 2, RoundingMode.HALF_UP)
                    (baseDecimal - reduction).max(BigDecimal.ZERO)
                }
                DiscountType.FIXED -> {
                    (baseDecimal - discountVal).max(BigDecimal.ZERO)
                }
                DiscountType.UNKNOWN -> continue
            }
            if (discountedDecimal < bestDecimal) {
                bestDecimal = discountedDecimal
                bestDiscount = discount
            }
        }

        return Ok(
            ProductPriceIndication(
                catalogPrice = catalogPrice,
                effectivePrice = bestDecimal.toPlainString(),
                currency = currency,
                appliedFlashSale = null,
                appliedDiscount = bestDiscount,
                applicableDiscounts = matchingDiscounts.toImmutableList(),
            )
        )
    }

    override suspend fun getVoucherTerms(
        code: VoucherCode,
    ): Result<VoucherTerms> {
        return safeApiCaller.execute(
            call = {
                apiService.getVoucher(
                    code = code.value,
                )
            },
            transform = { dto ->
                Ok(mapVoucherToDomain(dto))
            },
        )
    }

    override suspend fun previewVoucher(
        code: VoucherCode,
        cartSubtotal: BigDecimal,
        merchantPrincipalId: PrincipalId?,
    ): Result<VoucherTerms?> {
        return safeApiCaller.execute(
            call = {
                apiService.applyVoucherPreview(
                    request = ApplyVoucherRequestDto(
                        code = code.value,
                        cartSubtotal = cartSubtotal.toPlainString(),
                        merchantPrincipalId = merchantPrincipalId?.value,
                    )
                )
            },
            transform = { element ->
                if (element is JsonNull) {
                    return@execute Ok(null)
                }

                val dto = try {
                    json.decodeFromJsonElement(
                        VoucherResponseDto.serializer(),
                        element,
                    )
                } catch (_: SerializationException) {
                    return@execute Err(UnreadableAnswerFailure())
                }

                Ok(mapVoucherToDomain(dto))
            },
        )
    }

    private fun mapVoucherToDomain(
        dto: VoucherResponseDto,
    ): VoucherTerms {
        val type = when {
            dto.discountType.equals("PERCENTAGE", ignoreCase = true) -> DiscountType.PERCENTAGE
            dto.discountType.equals("FIXED", ignoreCase = true) -> DiscountType.FIXED
            else -> DiscountType.UNKNOWN
        }
        return VoucherTerms(
            code = VoucherCode(dto.code),
            title = dto.title,
            discountType = type,
            value = dto.value.toBigDecimal(),
            minSpend = dto.minSpend.toBigDecimal(),
            maxDiscount = dto.maxDiscount?.toBigDecimal(),
            expiresAt = dto.expiresAt,
            merchantPrincipalId = dto.merchantPrincipalId?.let { PrincipalId(it) },
        )
    }
}
