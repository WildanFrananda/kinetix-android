package com.kinetix.shop.di

import com.kinetix.shop.core.network.RequestIdGenerator
import com.kinetix.shop.core.network.UuidRequestIdGenerator
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.core.time.SystemClock
import com.kinetix.shop.repositories.auth.AuthRepository
import com.kinetix.shop.repositories.auth.AuthRepositoryImpl
import com.kinetix.shop.repositories.auth.SessionRepository
import com.kinetix.shop.repositories.auth.SessionRepositoryImpl
import com.kinetix.shop.repositories.auth.TwoFactorRepository
import com.kinetix.shop.repositories.auth.TwoFactorRepositoryImpl
import com.kinetix.shop.repositories.call.VoiceCallRepository
import com.kinetix.shop.repositories.call.VoiceCallRepositoryImpl
import com.kinetix.shop.repositories.cart.CartRepository
import com.kinetix.shop.repositories.cart.CartRepositoryImpl
import com.kinetix.shop.repositories.checkout.CheckoutRepository
import com.kinetix.shop.repositories.checkout.CheckoutRepositoryImpl
import com.kinetix.shop.repositories.catalog.CatalogRepository
import com.kinetix.shop.repositories.catalog.CatalogRepositoryImpl
import com.kinetix.shop.repositories.chat.ChatRepository
import com.kinetix.shop.repositories.chat.ChatRepositoryImpl
import com.kinetix.shop.repositories.notary.NotaryRepository
import com.kinetix.shop.repositories.notary.NotaryRepositoryImpl
import com.kinetix.shop.repositories.notification.PushNotificationRepository
import com.kinetix.shop.repositories.notification.PushNotificationRepositoryImpl
import com.kinetix.shop.repositories.order.OrderRepository
import com.kinetix.shop.repositories.order.OrderRepositoryImpl
import com.kinetix.shop.repositories.pricing.PricingRepository
import com.kinetix.shop.repositories.pricing.PricingRepositoryImpl
import com.kinetix.shop.repositories.profile.ProfileRepository
import com.kinetix.shop.repositories.profile.ProfileRepositoryImpl
import com.kinetix.shop.repositories.review.ReviewRepository
import com.kinetix.shop.repositories.review.ReviewRepositoryImpl
import com.kinetix.shop.repositories.search.SearchRepository
import com.kinetix.shop.repositories.search.SearchRepositoryImpl
import com.kinetix.shop.repositories.tracking.TrackingRepository
import com.kinetix.shop.repositories.tracking.TrackingRepositoryImpl
import com.kinetix.shop.repositories.wallet.WalletRepository
import com.kinetix.shop.repositories.wallet.WalletRepositoryImpl
import com.kinetix.shop.services.auth.InMemoryMfaChallengeStore
import com.kinetix.shop.services.auth.MfaChallengeStore
import com.kinetix.shop.services.call.VoiceCallAudioEngine
import com.kinetix.shop.services.call.WebRtcVoiceCallAudioEngine
import com.kinetix.shop.services.chat.ChatMqttClient
import com.kinetix.shop.services.chat.DefaultChatMqttClient
import com.kinetix.shop.services.chat.Mqtt5Transport
import com.kinetix.shop.services.chat.TlsSocketMqtt5Transport
import com.kinetix.shop.services.local.CatalogCacheStore
import com.kinetix.shop.services.local.OutboxStore
import com.kinetix.shop.services.local.PendingTransactionStore
import com.kinetix.shop.services.local.ProfileCacheStore
import com.kinetix.shop.services.local.RoomCatalogCacheStore
import com.kinetix.shop.services.local.RoomOutboxStore
import com.kinetix.shop.services.local.RoomPendingTransactionStore
import com.kinetix.shop.services.local.RoomProfileCacheStore
import com.kinetix.shop.services.local.RoomSubmittedReviewStore
import com.kinetix.shop.services.local.SubmittedReviewStore
import com.kinetix.shop.services.location.AddressGeocoder
import com.kinetix.shop.services.location.AndroidAddressGeocoder
import com.kinetix.shop.services.location.AndroidDeviceLocationProvider
import com.kinetix.shop.services.location.DeviceLocationProvider
import com.kinetix.shop.services.notary.AndroidProofDocumentExporter
import com.kinetix.shop.services.notary.ProofDocumentExporter
import com.kinetix.shop.services.notification.AndroidNotificationDisplayer
import com.kinetix.shop.services.notification.DefaultPushDeviceCoordinator
import com.kinetix.shop.services.notification.DefaultPushDeviceForgetter
import com.kinetix.shop.services.notification.DefaultPushMessageHandler
import com.kinetix.shop.services.notification.DeviceVerificationScheduler
import com.kinetix.shop.services.notification.FcmTokenProvider
import com.kinetix.shop.services.notification.FcmTokenStore
import com.kinetix.shop.services.notification.FirebaseFcmTokenProvider
import com.kinetix.shop.services.notification.NotificationDisplayer
import com.kinetix.shop.services.notification.PushDeviceCoordinator
import com.kinetix.shop.services.notification.PushDeviceForgetter
import com.kinetix.shop.services.notification.PushMessageHandler
import com.kinetix.shop.services.notification.SharedPreferencesFcmTokenStore
import com.kinetix.shop.services.notification.WorkManagerDeviceVerificationScheduler
import com.kinetix.shop.services.outbox.OutboxSyncScheduler
import com.kinetix.shop.services.outbox.WorkManagerOutboxSyncScheduler
import com.kinetix.shop.services.realtime.DefaultEdgeEventSocketClient
import com.kinetix.shop.services.realtime.EdgeEventSocketClient
import com.kinetix.shop.services.realtime.JitterSource
import com.kinetix.shop.services.realtime.OkHttpWebSocketTransport
import com.kinetix.shop.services.realtime.SystemJitterSource
import com.kinetix.shop.services.realtime.WebSocketTransport
import com.kinetix.shop.services.session.OkHttpRefreshWireExecutor
import com.kinetix.shop.services.session.RefreshWireExecutor
import com.kinetix.shop.services.session.RetrofitTokenRefreshTransport
import com.kinetix.shop.services.session.SessionExecutionGateway
import com.kinetix.shop.services.session.SessionRenewer
import com.kinetix.shop.services.session.SingleFlightSessionRenewer
import com.kinetix.shop.services.session.TokenRefreshTransport
import com.kinetix.shop.services.storage.KeyStoreSessionCipher
import com.kinetix.shop.services.storage.SessionCipher
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreBindingsModule {
    @Binds
    @Singleton
    abstract fun bindClock(
        impl: SystemClock,
    ): Clock

    @Binds
    @Singleton
    abstract fun bindRequestIdGenerator(
        impl: UuidRequestIdGenerator,
    ): RequestIdGenerator

    @Binds
    @Singleton
    abstract fun bindMfaChallengeStore(
        impl: InMemoryMfaChallengeStore,
    ): MfaChallengeStore

    @Binds
    @Singleton
    abstract fun bindFcmTokenStore(
        impl: SharedPreferencesFcmTokenStore,
    ): FcmTokenStore

    @Binds
    @Singleton
    abstract fun bindPushMessageHandler(
        impl: DefaultPushMessageHandler,
    ): PushMessageHandler

    @Binds
    @Singleton
    abstract fun bindCatalogCacheStore(
        impl: RoomCatalogCacheStore,
    ): CatalogCacheStore

    @Binds
    @Singleton
    abstract fun bindProfileCacheStore(
        impl: RoomProfileCacheStore,
    ): ProfileCacheStore

    @Binds
    @Singleton
    abstract fun bindOutboxStore(
        impl: RoomOutboxStore,
    ): OutboxStore

    @Binds
    @Singleton
    abstract fun bindPendingTransactionStore(
        impl: RoomPendingTransactionStore,
    ): PendingTransactionStore

    @Binds
    @Singleton
    abstract fun bindSubmittedReviewStore(
        impl: RoomSubmittedReviewStore,
    ): SubmittedReviewStore

    @Binds
    @Singleton
    abstract fun bindOutboxSyncScheduler(
        impl: WorkManagerOutboxSyncScheduler,
    ): OutboxSyncScheduler

    @Binds
    @Singleton
    abstract fun bindSessionCipher(
        impl: KeyStoreSessionCipher,
    ): SessionCipher

    @Binds
    @Singleton
    abstract fun bindRefreshWireExecutor(
        impl: OkHttpRefreshWireExecutor,
    ): RefreshWireExecutor

    @Binds
    @Singleton
    abstract fun bindTokenRefreshTransport(
        impl: RetrofitTokenRefreshTransport,
    ): TokenRefreshTransport

    @Binds
    @Singleton
    abstract fun bindSessionRenewer(
        impl: SingleFlightSessionRenewer,
    ): SessionRenewer

    @Binds
    @Singleton
    abstract fun bindSessionRepository(
        impl: SessionRepositoryImpl,
    ): SessionRepository

    @Binds
    @Singleton
    abstract fun bindSessionExecutionGateway(
        impl: SessionRepositoryImpl,
    ): SessionExecutionGateway

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        impl: AuthRepositoryImpl,
    ): AuthRepository

    @Binds
    @Singleton
    abstract fun bindTwoFactorRepository(
        impl: TwoFactorRepositoryImpl,
    ): TwoFactorRepository

    @Binds
    @Singleton
    abstract fun bindProfileRepository(
        impl: ProfileRepositoryImpl,
    ): ProfileRepository

    @Binds
    @Singleton
    abstract fun bindCartRepository(
        impl: CartRepositoryImpl,
    ): CartRepository

    @Binds
    @Singleton
    abstract fun bindCheckoutRepository(
        impl: CheckoutRepositoryImpl,
    ): CheckoutRepository

    @Binds
    @Singleton
    abstract fun bindOrderRepository(
        impl: OrderRepositoryImpl,
    ): OrderRepository

    @Binds
    @Singleton
    abstract fun bindCatalogRepository(
        impl: CatalogRepositoryImpl,
    ): CatalogRepository

    @Binds
    @Singleton
    abstract fun bindPricingRepository(
        impl: PricingRepositoryImpl,
    ): PricingRepository

    @Binds
    @Singleton
    abstract fun bindSearchRepository(
        impl: SearchRepositoryImpl,
    ): SearchRepository

    @Binds
    @Singleton
    abstract fun bindAddressGeocoder(
        impl: AndroidAddressGeocoder,
    ): AddressGeocoder

    @Binds
    @Singleton
    abstract fun bindDeviceLocationProvider(
        impl: AndroidDeviceLocationProvider,
    ): DeviceLocationProvider

    @Binds
    @Singleton
    abstract fun bindReviewRepository(
        impl: ReviewRepositoryImpl,
    ): ReviewRepository

    @Binds
    @Singleton
    abstract fun bindWalletRepository(
        impl: WalletRepositoryImpl,
    ): WalletRepository

    @Binds
    @Singleton
    abstract fun bindJitterSource(
        impl: SystemJitterSource,
    ): JitterSource

    @Binds
    @Singleton
    abstract fun bindWebSocketTransport(
        impl: OkHttpWebSocketTransport,
    ): WebSocketTransport

    @Binds
    @Singleton
    abstract fun bindEdgeEventSocketClient(
        impl: DefaultEdgeEventSocketClient,
    ): EdgeEventSocketClient

    @Binds
    @Singleton
    abstract fun bindTrackingRepository(
        impl: TrackingRepositoryImpl,
    ): TrackingRepository

    @Binds
    @Singleton
    abstract fun bindNotaryRepository(
        impl: NotaryRepositoryImpl,
    ): NotaryRepository

    @Binds
    @Singleton
    abstract fun bindProofDocumentExporter(
        impl: AndroidProofDocumentExporter,
    ): ProofDocumentExporter

    @Binds
    @Singleton
    abstract fun bindFcmTokenProvider(
        impl: FirebaseFcmTokenProvider,
    ): FcmTokenProvider

    @Binds
    @Singleton
    abstract fun bindNotificationDisplayer(
        impl: AndroidNotificationDisplayer,
    ): NotificationDisplayer

    @Binds
    @Singleton
    abstract fun bindPushDeviceForgetter(
        impl: DefaultPushDeviceForgetter,
    ): PushDeviceForgetter

    @Binds
    @Singleton
    abstract fun bindDeviceVerificationScheduler(
        impl: WorkManagerDeviceVerificationScheduler,
    ): DeviceVerificationScheduler

    @Binds
    @Singleton
    abstract fun bindPushDeviceCoordinator(
        impl: DefaultPushDeviceCoordinator,
    ): PushDeviceCoordinator

    @Binds
    @Singleton
    abstract fun bindPushNotificationRepository(
        impl: PushNotificationRepositoryImpl,
    ): PushNotificationRepository

    @Binds
    @Singleton
    abstract fun bindMqtt5Transport(
        impl: TlsSocketMqtt5Transport,
    ): Mqtt5Transport

    @Binds
    @Singleton
    abstract fun bindChatMqttClient(
        impl: DefaultChatMqttClient,
    ): ChatMqttClient

    @Binds
    @Singleton
    abstract fun bindChatRepository(
        impl: ChatRepositoryImpl,
    ): ChatRepository

    @Binds
    @Singleton
    abstract fun bindVoiceCallAudioEngine(
        impl: WebRtcVoiceCallAudioEngine,
    ): VoiceCallAudioEngine

    @Binds
    @Singleton
    abstract fun bindVoiceCallRepository(
        impl: VoiceCallRepositoryImpl,
    ): VoiceCallRepository
}
