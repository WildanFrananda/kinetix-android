package com.kinetix.shop.ui.components

import android.content.Context
import org.osmdroid.tileprovider.MapTileProviderBase

interface OsmdroidTileProviderFactory {
    suspend fun createTileProvider(
        context: Context,
    ): MapTileProviderBase
}
