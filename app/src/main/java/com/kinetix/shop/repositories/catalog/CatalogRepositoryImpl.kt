package com.kinetix.shop.repositories.catalog

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.NetworkFailure
import com.kinetix.shop.core.failure.TimeoutFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.catalog.Category
import com.kinetix.shop.models.catalog.ProductDetail
import com.kinetix.shop.models.catalog.ProductPage
import com.kinetix.shop.models.catalog.ProductSummary
import com.kinetix.shop.models.catalog.StockStatus
import com.kinetix.shop.models.catalog.WarehouseStockInfo
import com.kinetix.shop.models.common.DataOrigin
import com.kinetix.shop.models.ids.CategorySlug
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.services.local.CatalogCacheStore
import com.kinetix.shop.services.remote.CatalogApiService
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException

@Singleton
class CatalogRepositoryImpl @Inject constructor(
    private val apiService: CatalogApiService,
    private val safeApiCaller: SafeApiCaller,
    private val catalogCacheStore: CatalogCacheStore,
) : CatalogRepository {
    override suspend fun listCategories(): Result<List<Category>> {
        val networkResult = safeApiCaller.execute(
            call = {
                apiService.listCategories()
            },
            transform = { dtos ->
                Ok(
                    dtos.map { dto ->
                        Category(
                            id = dto.id,
                            name = dto.name,
                            slug = CategorySlug(dto.slug),
                            dataOrigin = DataOrigin.LIVE,
                        )
                    }
                )
            },
        )
        return when (networkResult) {
            is Ok -> {
                safeCacheAction {
                    catalogCacheStore.saveCategories(networkResult.value)
                }
                networkResult
            }

            is Err -> {
                if (canFallbackToCache(networkResult.failure)) {
                    val cached = safeCacheRead {
                        catalogCacheStore.getCategories()
                    }
                    if (!cached.isNullOrEmpty()) {
                        return Ok(cached)
                    }
                }
                networkResult
            }
        }
    }

    override suspend fun listProducts(
        categorySlug: CategorySlug?,
        query: String?,
        page: Int,
        pageSize: Int,
    ): Result<ProductPage> {
        val networkResult = safeApiCaller.execute(
            call = {
                apiService.listProducts(
                    categorySlug = categorySlug?.value,
                    query = query,
                    page = page,
                    pageSize = pageSize,
                )
            },
            transform = { dto ->
                val items = mutableListOf<ProductSummary>()
                for (itemDto in dto.results) {
                    if (itemDto.price.toBigDecimalOrNull() == null) {
                        return@execute Err(
                            UnreadableAnswerFailure()
                        )
                    }
                    items.add(
                        ProductSummary(
                            id = itemDto.id,
                            sku = ProductSku(itemDto.sku),
                            title = itemDto.title,
                            categoryName = itemDto.category,
                            categorySlug = CategorySlug(itemDto.categorySlug),
                            price = itemDto.price,
                            currency = itemDto.currency,
                            imageUrl = itemDto.imageUrl,
                            merchantPrincipalId = PrincipalId(itemDto.merchantPrincipalId),
                            merchantStoreName = itemDto.merchantStoreName?.trim()?.takeIf { it.isNotEmpty() },
                            weightGrams = itemDto.weightGrams,
                            availableStock = itemDto.availableStock,
                            stockStatus = parseStockStatus(itemDto.stockStatus),
                            dataOrigin = DataOrigin.LIVE,
                        )
                    )
                }
                Ok(
                    ProductPage(
                        totalCount = dto.count,
                        page = dto.page,
                        pageSize = dto.pageSize,
                        items = items.toImmutableList(),
                        dataOrigin = DataOrigin.LIVE,
                    )
                )
            },
        )
        return when (networkResult) {
            is Ok -> {
                safeCacheAction {
                    catalogCacheStore.saveProductSummaries(networkResult.value.items)
                }
                networkResult
            }

            is Err -> {
                if (page == 1 && canFallbackToCache(networkResult.failure)) {
                    val cached = safeCacheRead {
                        catalogCacheStore.getProductSummaries(
                            categorySlug = categorySlug,
                            query = query,
                            limit = pageSize,
                        )
                    }
                    if (!cached.isNullOrEmpty()) {
                        val oldestTimestamp = cached.mapNotNull { it.cachedAtEpochSeconds }.minOrNull()
                        return Ok(
                            ProductPage(
                                totalCount = cached.size,
                                page = 1,
                                pageSize = pageSize,
                                items = cached.toImmutableList(),
                                dataOrigin = DataOrigin.CACHE,
                                cachedAtEpochSeconds = oldestTimestamp,
                            )
                        )
                    }
                }
                networkResult
            }
        }
    }

    override suspend fun getProductDetail(
        sku: ProductSku,
    ): Result<ProductDetail> {
        val networkResult = safeApiCaller.execute(
            call = {
                apiService.getProduct(
                    sku = sku.value,
                )
            },
            transform = { dto ->
                if (dto.price.toBigDecimalOrNull() == null) {
                    return@execute Err(
                        UnreadableAnswerFailure()
                    )
                }
                Ok(
                    ProductDetail(
                        id = dto.id,
                        sku = ProductSku(dto.sku),
                        title = dto.title,
                        description = dto.description,
                        categoryName = dto.category,
                        categorySlug = CategorySlug(dto.categorySlug),
                        price = dto.price,
                        currency = dto.currency,
                        imageUrl = dto.imageUrl,
                        merchantPrincipalId = PrincipalId(dto.merchantPrincipalId),
                        merchantStoreName = dto.merchantStoreName?.trim()?.takeIf { it.isNotEmpty() },
                        weightGrams = dto.weightGrams,
                        warehouseStock = WarehouseStockInfo(
                            sku = ProductSku(dto.warehouseStock.sku),
                            binLocation = dto.warehouseStock.binLocation,
                            availableQuantity = dto.warehouseStock.availableQuantity,
                            reservedQuantity = dto.warehouseStock.reservedQuantity,
                            status = parseStockStatus(dto.warehouseStock.stockStatus),
                        ),
                        dataOrigin = DataOrigin.LIVE,
                    )
                )
            },
        )
        return when (networkResult) {
            is Ok -> {
                safeCacheAction {
                    catalogCacheStore.saveProductDetail(networkResult.value)
                }
                networkResult
            }

            is Err -> {
                if (canFallbackToCache(networkResult.failure)) {
                    val cached = safeCacheRead {
                        catalogCacheStore.getProductDetail(sku)
                    }
                    if (cached != null) {
                        return Ok(cached)
                    }
                }
                networkResult
            }
        }
    }

    private suspend inline fun safeCacheAction(
        action: () -> Unit,
    ) {
        try {
            action()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
        }
    }

    private suspend inline fun <T> safeCacheRead(
        read: () -> T,
    ): T? {
        return try {
            read()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }
    }

    private fun canFallbackToCache(
        failure: Failure,
    ): Boolean {
        return when (failure) {
            is NetworkFailure,
            is TimeoutFailure,
            is UnavailableFailure -> true

            else -> false
        }
    }

    private fun parseStockStatus(
        raw: String,
    ): StockStatus {
        return when (raw.lowercase()) {
            "in_stock" -> StockStatus.IN_STOCK
            "out_of_stock" -> StockStatus.OUT_OF_STOCK
            else -> StockStatus.UNKNOWN
        }
    }
}
