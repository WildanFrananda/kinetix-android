package com.kinetix.shop.services.notification

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.kinetix.shop.core.concurrency.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

@Singleton
class FirebaseFcmTokenProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : FcmTokenProvider {
    override fun isPushConfigured(): Boolean {
        return FirebaseApp.getApps(context).isNotEmpty()
    }

    @Suppress("DEPRECATION")
    override suspend fun fetchCurrentToken(): String? {
        if (!isPushConfigured()) {
            return null
        }
        return withContext(ioDispatcher) {
            try {
                FirebaseMessaging.getInstance().token.await().trim().takeIf { it.isNotEmpty() }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                null
            }
        }
    }

    @Suppress("DEPRECATION")
    override suspend fun refreshTokenAfterGone(): String? {
        if (!isPushConfigured()) {
            return null
        }
        return withContext(ioDispatcher) {
            try {
                val messaging = FirebaseMessaging.getInstance()
                messaging.deleteToken().await()
                messaging.token.await().trim().takeIf { it.isNotEmpty() }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                null
            }
        }
    }
}
