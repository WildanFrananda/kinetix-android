package com.kinetix.shop.viewmodels.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.review.CreateDriverRatingInput
import com.kinetix.shop.models.review.CreateProductReviewInput
import com.kinetix.shop.models.review.ReviewSubmissionConfirmed
import com.kinetix.shop.models.review.ReviewSubmissionQueued
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.repositories.order.OrderRepository
import com.kinetix.shop.repositories.review.ReviewRepository
import com.kinetix.shop.state.review.OrderReviewsErrorUiState
import com.kinetix.shop.state.review.OrderReviewsLoadedUiState
import com.kinetix.shop.state.review.OrderReviewsLoadingUiState
import com.kinetix.shop.state.review.OrderReviewsUiState
import com.kinetix.shop.state.review.ReviewDraftState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class OrderReviewsViewModel @Inject constructor(
    private val orderRepository: OrderRepository,
    private val reviewRepository: ReviewRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val mutableState = MutableStateFlow<OrderReviewsUiState>(OrderReviewsLoadingUiState)
    val uiState: StateFlow<OrderReviewsUiState> = mutableState.asStateFlow()

    private val activeOrderId: OrderId? = savedStateHandle
        .get<String>("orderId")
        ?.takeIf { it.isNotBlank() }
        ?.let { OrderId(it) }

    private var loadJob: Job? = null
    private var stateGeneration: Long = 0L

    init {
        if (activeOrderId == null) {
            mutableState.value = OrderReviewsErrorUiState(
                failure = NotFoundFailure(code = "ORDER_NOT_FOUND"),
            )
        } else {
            startLoad(
                orderId = activeOrderId,
                showSkeleton = true,
                flushPendingFirst = false,
            )
        }
    }

    fun refresh() {
        val targetId = activeOrderId ?: return
        val showSkeleton = mutableState.value !is OrderReviewsLoadedUiState
        startLoad(
            orderId = targetId,
            showSkeleton = showSkeleton,
            flushPendingFirst = true,
        )
    }

    fun onProductRatingSelected(
        sku: ProductSku,
        rating: Int,
    ) {
        val loaded = mutableState.value as? OrderReviewsLoadedUiState ?: return
        val clamped = rating.coerceIn(NetworkPolicy.MIN_REVIEW_RATING, NetworkPolicy.MAX_REVIEW_RATING)
        val existingDraft = loaded.productDraftsBySku[sku] ?: ReviewDraftState()
        val updatedDrafts = loaded.productDraftsBySku.toMutableMap()
        updatedDrafts[sku] = existingDraft.copy(
            rating = clamped,
            error = null,
        )
        mutableState.value = loaded.copy(productDraftsBySku = updatedDrafts.toImmutableMap())
    }

    fun onProductCommentChanged(
        sku: ProductSku,
        comment: String,
    ) {
        val loaded = mutableState.value as? OrderReviewsLoadedUiState ?: return
        val sanitized = comment.replace("\u0000", "").take(NetworkPolicy.MAX_REVIEW_COMMENT_LENGTH)
        val existingDraft = loaded.productDraftsBySku[sku] ?: ReviewDraftState()
        val updatedDrafts = loaded.productDraftsBySku.toMutableMap()
        updatedDrafts[sku] = existingDraft.copy(
            comment = sanitized,
            error = null,
        )
        mutableState.value = loaded.copy(productDraftsBySku = updatedDrafts.toImmutableMap())
    }

    fun submitProductReview(
        sku: ProductSku,
    ) {
        val loaded = mutableState.value as? OrderReviewsLoadedUiState ?: return
        if (!isReviewEligible(loaded.order)) {
            return
        }
        val existingRecord = loaded.productRecordsBySku[sku]
        if (existingRecord != null &&
            (existingRecord.syncStatus == ReviewSyncStatus.CONFIRMED ||
                existingRecord.syncStatus == ReviewSyncStatus.QUEUED)
        ) {
            return
        }

        val draft = loaded.productDraftsBySku[sku] ?: ReviewDraftState()
        if (draft.isSubmitting) {
            return
        }

        val generation = stateGeneration
        replaceProductDraft(
            sku = sku,
            draft = draft.copy(
                isSubmitting = true,
                error = null,
            ),
        )

        viewModelScope.launch {
            val result = reviewRepository.submitProductReview(
                CreateProductReviewInput(
                    orderId = loaded.order.id,
                    productSku = sku,
                    rating = draft.rating,
                    comment = draft.comment,
                )
            )
            if (generation != stateGeneration) {
                return@launch
            }

            when (result) {
                is Ok -> {
                    val savedRecord = when (val outcome = result.value) {
                        is ReviewSubmissionConfirmed -> outcome.record
                        is ReviewSubmissionQueued -> outcome.record
                    }
                    val current = mutableState.value as? OrderReviewsLoadedUiState ?: return@launch
                    val updatedRecords = current.productRecordsBySku.toMutableMap()
                    updatedRecords[sku] = savedRecord
                    val updatedDrafts = current.productDraftsBySku.toMutableMap()
                    updatedDrafts[sku] = ReviewDraftState(
                        rating = savedRecord.rating,
                        comment = savedRecord.comment.orEmpty(),
                        isSubmitting = false,
                        error = null,
                    )
                    mutableState.value = current.copy(
                        productRecordsBySku = updatedRecords.toImmutableMap(),
                        productDraftsBySku = updatedDrafts.toImmutableMap(),
                    )
                }

                is Err -> {
                    val current = mutableState.value as? OrderReviewsLoadedUiState ?: return@launch
                    val latestDraft = current.productDraftsBySku[sku] ?: draft
                    replaceProductDraft(
                        sku = sku,
                        draft = latestDraft.copy(
                            isSubmitting = false,
                            error = result.failure,
                        ),
                    )
                }
            }
        }
    }

    fun onDriverRatingSelected(
        rating: Int,
    ) {
        val loaded = mutableState.value as? OrderReviewsLoadedUiState ?: return
        val clamped = rating.coerceIn(NetworkPolicy.MIN_REVIEW_RATING, NetworkPolicy.MAX_REVIEW_RATING)
        mutableState.value = loaded.copy(
            driverDraft = loaded.driverDraft.copy(
                rating = clamped,
                error = null,
            ),
        )
    }

    fun onDriverCommentChanged(
        comment: String,
    ) {
        val loaded = mutableState.value as? OrderReviewsLoadedUiState ?: return
        val sanitized = comment.replace("\u0000", "").take(NetworkPolicy.MAX_REVIEW_COMMENT_LENGTH)
        mutableState.value = loaded.copy(
            driverDraft = loaded.driverDraft.copy(
                comment = sanitized,
                error = null,
            ),
        )
    }

    fun submitDriverRating() {
        val loaded = mutableState.value as? OrderReviewsLoadedUiState ?: return
        if (!isReviewEligible(loaded.order) || loaded.order.driverPrincipalId == null) {
            return
        }
        val existingRecord = loaded.driverRecord
        if (existingRecord != null &&
            (existingRecord.syncStatus == ReviewSyncStatus.CONFIRMED ||
                existingRecord.syncStatus == ReviewSyncStatus.QUEUED)
        ) {
            return
        }

        val draft = loaded.driverDraft
        if (draft.isSubmitting) {
            return
        }

        val generation = stateGeneration
        mutableState.value = loaded.copy(
            driverDraft = draft.copy(
                isSubmitting = true,
                error = null,
            ),
        )

        viewModelScope.launch {
            val result = reviewRepository.submitDriverRating(
                CreateDriverRatingInput(
                    orderId = loaded.order.id,
                    rating = draft.rating,
                    comment = draft.comment,
                )
            )
            if (generation != stateGeneration) {
                return@launch
            }

            when (result) {
                is Ok -> {
                    val savedRecord = when (val outcome = result.value) {
                        is ReviewSubmissionConfirmed -> outcome.record
                        is ReviewSubmissionQueued -> outcome.record
                    }
                    val current = mutableState.value as? OrderReviewsLoadedUiState ?: return@launch
                    mutableState.value = current.copy(
                        driverRecord = savedRecord,
                        driverDraft = ReviewDraftState(
                            rating = savedRecord.rating,
                            comment = savedRecord.comment.orEmpty(),
                            isSubmitting = false,
                            error = null,
                        ),
                    )
                }

                is Err -> {
                    val current = mutableState.value as? OrderReviewsLoadedUiState ?: return@launch
                    mutableState.value = current.copy(
                        driverDraft = current.driverDraft.copy(
                            isSubmitting = false,
                            error = result.failure,
                        ),
                    )
                }
            }
        }
    }

    private fun startLoad(
        orderId: OrderId,
        showSkeleton: Boolean,
        flushPendingFirst: Boolean,
    ) {
        loadJob?.cancel()
        val generation = ++stateGeneration
        val existingLoaded = mutableState.value as? OrderReviewsLoadedUiState
        if (showSkeleton || existingLoaded == null) {
            mutableState.value = OrderReviewsLoadingUiState
        } else {
            mutableState.value = existingLoaded.copy(
                isRefreshing = true,
                actionFailure = null,
            )
        }

        loadJob = viewModelScope.launch {
            if (flushPendingFirst) {
                reviewRepository.syncPendingReviews()
                if (generation != stateGeneration) {
                    return@launch
                }
            }

            val orderResult = orderRepository.getOrder(orderId)
            if (generation != stateGeneration) {
                return@launch
            }

            when (orderResult) {
                is Ok -> {
                    val order = orderResult.value
                    val syncedRecordsResult = reviewRepository.syncMyOrderReviews(order.id)
                    if (generation != stateGeneration) {
                        return@launch
                    }

                    val localRecords = when (syncedRecordsResult) {
                        is Ok -> syncedRecordsResult.value
                        is Err -> emptyList()
                    }
                    val actionFailure = (syncedRecordsResult as? Err)?.failure
                    mutableState.value = buildLoadedState(
                        order = order,
                        localRecords = localRecords,
                        previousState = existingLoaded,
                        actionFailure = actionFailure,
                    )
                }

                is Err -> {
                    if (existingLoaded != null && !showSkeleton) {
                        mutableState.value = existingLoaded.copy(
                            isRefreshing = false,
                            actionFailure = orderResult.failure,
                        )
                    } else {
                        mutableState.value = OrderReviewsErrorUiState(
                            failure = orderResult.failure,
                        )
                    }
                }
            }
        }
    }

    private fun buildLoadedState(
        order: PlacedOrder,
        localRecords: List<SubmittedReviewRecord>,
        previousState: OrderReviewsLoadedUiState?,
        actionFailure: Failure?,
    ): OrderReviewsLoadedUiState {
        val distinctItems = order.items.distinctBy { it.productId }
        val productRecords = linkedMapOf<ProductSku, SubmittedReviewRecord>()
        var driverRecord: SubmittedReviewRecord? = null

        localRecords.forEach { record ->
            when (record.targetType) {
                ReviewTargetType.PRODUCT_REVIEW -> {
                    val sku = record.productSku
                    if (sku != null) {
                        productRecords[sku] = record
                    }
                }

                ReviewTargetType.DRIVER_RATING -> {
                    driverRecord = record
                }
            }
        }

        val productDrafts = linkedMapOf<ProductSku, ReviewDraftState>()
        distinctItems.forEach { item ->
            val sku = item.productId
            val record = productRecords[sku]
            val previousDraft = previousState?.productDraftsBySku?.get(sku)
            productDrafts[sku] = when {
                record != null && (record.syncStatus == ReviewSyncStatus.CONFIRMED ||
                    record.syncStatus == ReviewSyncStatus.QUEUED) -> {
                    ReviewDraftState(
                        rating = record.rating,
                        comment = record.comment.orEmpty(),
                    )
                }

                previousDraft != null -> previousDraft.copy(isSubmitting = false)

                record != null -> ReviewDraftState(
                    rating = record.rating,
                    comment = record.comment.orEmpty(),
                )

                else -> ReviewDraftState()
            }
        }

        val resolvedDriverDraft = when {
            driverRecord != null && (driverRecord.syncStatus == ReviewSyncStatus.CONFIRMED ||
                driverRecord.syncStatus == ReviewSyncStatus.QUEUED) -> {
                ReviewDraftState(
                    rating = driverRecord.rating,
                    comment = driverRecord.comment.orEmpty(),
                )
            }

            previousState != null -> previousState.driverDraft.copy(isSubmitting = false)

            driverRecord != null -> ReviewDraftState(
                rating = driverRecord.rating,
                comment = driverRecord.comment.orEmpty(),
            )

            else -> ReviewDraftState()
        }

        return OrderReviewsLoadedUiState(
            order = order,
            productItems = distinctItems.toImmutableList(),
            productRecordsBySku = productRecords.toImmutableMap(),
            productDraftsBySku = productDrafts.toImmutableMap(),
            driverRecord = driverRecord,
            driverDraft = resolvedDriverDraft,
            isRefreshing = false,
            actionFailure = actionFailure,
        )
    }

    private fun replaceProductDraft(
        sku: ProductSku,
        draft: ReviewDraftState,
    ) {
        val current = mutableState.value as? OrderReviewsLoadedUiState ?: return
        val updated = current.productDraftsBySku.toMutableMap()
        updated[sku] = draft
        mutableState.value = current.copy(productDraftsBySku = updated.toImmutableMap())
    }

    private fun isReviewEligible(
        order: PlacedOrder,
    ): Boolean {
        return order.status == OrderStatus.DELIVERED || order.status == OrderStatus.COMPLETED
    }
}
