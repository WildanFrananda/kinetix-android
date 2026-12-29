package com.kinetix.shop.services.notification

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kinetix.shop.core.config.AppConfigCheckResult
import com.kinetix.shop.core.config.AppConfigValid
import com.kinetix.shop.models.outbox.OutboxFlushOutcome
import dagger.Lazy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class DeviceVerificationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val configCheckResult: AppConfigCheckResult,
    private val pushDeviceCoordinator: Lazy<PushDeviceCoordinator>,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        if (configCheckResult !is AppConfigValid) {
            return Result.failure()
        }

        return when (pushDeviceCoordinator.get().flushPendingVerificationChallenge()) {
            OutboxFlushOutcome.COMPLETED -> Result.success()
            OutboxFlushOutcome.RETRY_LATER -> Result.retry()
        }
    }
}
