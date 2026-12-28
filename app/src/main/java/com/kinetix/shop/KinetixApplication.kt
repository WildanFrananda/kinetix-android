package com.kinetix.shop

import android.app.Application
import android.content.Context
import android.os.StrictMode
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.kinetix.shop.core.concurrency.ApplicationScope
import com.kinetix.shop.core.concurrency.IoDispatcher
import com.kinetix.shop.core.config.NetworkPolicy
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.osmdroid.config.Configuration as OsmConfiguration
import org.osmdroid.config.DefaultConfigurationProvider

@HiltAndroidApp
class KinetixApplication : Application(), Configuration.Provider, SingletonImageLoader.Factory {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun newImageLoader(
        context: PlatformContext,
    ): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = {
                            OkHttpClient.Builder()
                                .connectTimeout(NetworkPolicy.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                                .readTimeout(NetworkPolicy.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                                .callTimeout(NetworkPolicy.CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                                .build()
                        }
                    )
                )
            }
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build()
            )
        }
        applicationScope.launch(ioDispatcher) {
            val tileDir = File(cacheDir, "osmdroid")
            val tileCacheDir = File(tileDir, "tiles")
            tileCacheDir.mkdirs()
            val provider = object : DefaultConfigurationProvider() {
                override fun getOsmdroidBasePath(): File {
                    return tileDir
                }

                override fun getOsmdroidBasePath(
                    context: Context?,
                ): File {
                    return tileDir
                }

                override fun getOsmdroidTileCache(): File {
                    return tileCacheDir
                }

                override fun getOsmdroidTileCache(
                    context: Context?,
                ): File {
                    return tileCacheDir
                }
            }
            provider.userAgentValue = packageName
            provider.osmdroidBasePath = tileDir
            provider.osmdroidTileCache = tileCacheDir
            OsmConfiguration.setConfigurationProvider(provider)
        }
    }
}
