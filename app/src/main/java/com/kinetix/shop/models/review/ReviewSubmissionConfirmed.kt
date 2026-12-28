package com.kinetix.shop.models.review

data class ReviewSubmissionConfirmed(
    val record: SubmittedReviewRecord,
    val alreadySubmitted: Boolean = false,
) : ReviewSubmissionOutcome
