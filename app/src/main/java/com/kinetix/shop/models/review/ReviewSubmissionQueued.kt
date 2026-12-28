package com.kinetix.shop.models.review

data class ReviewSubmissionQueued(
    val record: SubmittedReviewRecord,
) : ReviewSubmissionOutcome
