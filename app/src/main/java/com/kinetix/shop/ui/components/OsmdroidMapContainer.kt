package com.kinetix.shop.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kinetix.shop.ui.theme.LocalIoDispatcher
import java.io.File
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.config.DefaultConfigurationProvider
import org.osmdroid.tileprovider.MapTileProviderBase
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.views.MapView

@Composable
fun OsmdroidMapContainer(
    factory: (Context, MapTileProviderBase) -> MapView,
    update: (MapView) -> Unit,
    modifier: Modifier = Modifier,
    onRelease: (MapView) -> Unit = {},
) {
    val context = LocalContext.current
    val ioDispatcher = LocalIoDispatcher.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mountedMapView by remember { mutableStateOf<MapView?>(null) }

    val tileProvider by produceState<MapTileProviderBase?>(
        initialValue = null,
        key1 = context,
        key2 = ioDispatcher,
    ) {
        if (ioDispatcher == null) {
            value = null
            return@produceState
        }
        value = withContext(ioDispatcher) {
            val appContext = context.applicationContext
            val tileDir = File(appContext.cacheDir, "osmdroid")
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
            provider.userAgentValue = appContext.packageName
            provider.osmdroidBasePath = tileDir
            provider.osmdroidTileCache = tileCacheDir
            Configuration.setConfigurationProvider(provider)
            MapTileProviderBasic(appContext, TileSourceFactory.MAPNIK)
        }
    }

    DisposableEffect(lifecycleOwner, mountedMapView) {
        val currentMapView = mountedMapView
        if (currentMapView == null) {
            onDispose {}
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> currentMapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> currentMapView.onPause()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    Box(modifier = modifier) {
        val readyTileProvider = tileProvider
        if (readyTileProvider == null) {
            SkeletonBox(
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
            )
        } else {
            AndroidView(
                factory = { viewContext ->
                    factory(viewContext, readyTileProvider).also { created ->
                        mountedMapView = created
                    }
                },
                update = update,
                onRelease = { view ->
                    if (mountedMapView === view) {
                        mountedMapView = null
                    }
                    onRelease(view)
                    view.onDetach()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
