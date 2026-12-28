package com.kinetix.shop.ui.components

import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.models.profile.ProfileMapStatusNotice
import com.kinetix.shop.ui.theme.LocalKinetixColors
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

@Composable
fun DeliveryMapPicker(
    latitude: Double?,
    longitude: Double?,
    isGeocoding: Boolean,
    statusNotice: ProfileMapStatusNotice?,
    enabled: Boolean,
    onSelectCoordinates: (Double, Double) -> Unit,
    onRequestCurrentLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val density = LocalDensity.current.density
    val latestOnSelect by rememberUpdatedState(onSelectCoordinates)
    val latestEnabled by rememberUpdatedState(enabled)
    val markerRef = remember { arrayOfNulls<Marker>(1) }

    val pinAccentArgb = MaterialTheme.colorScheme.primary.toArgb()
    val pinCenterArgb = MaterialTheme.colorScheme.onSurface.toArgb()
    val pinRingArgb = MaterialTheme.colorScheme.background.toArgb()

    val pinDrawable = remember(density, pinAccentArgb, pinCenterArgb, pinRingArgb) {
        val outerSizePx = (26f * density).toInt().coerceAtLeast(26)
        val innerInsetPx = (8f * density).toInt().coerceAtLeast(7)
        val strokePx = (2f * density).toInt().coerceAtLeast(2)

        val outerCircle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(pinAccentArgb)
            setStroke(strokePx, pinRingArgb)
            setSize(outerSizePx, outerSizePx)
        }
        val innerDot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(pinCenterArgb)
        }
        LayerDrawable(arrayOf(outerCircle, innerDot)).apply {
            setLayerInset(1, innerInsetPx, innerInsetPx, innerInsetPx, innerInsetPx)
            setBounds(0, 0, outerSizePx, outerSizePx)
        }
    }

    val coordinatesLabel = if (latitude != null && longitude != null) {
        stringResource(
            R.string.profile_map_coordinates_format,
            latitude,
            longitude,
        )
    } else {
        stringResource(R.string.profile_map_no_pin)
    }
    val mapContentDescription = stringResource(R.string.profile_map_accessibility, coordinatesLabel)

    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.profile_map_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = coordinatesLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            Text(
                text = stringResource(R.string.profile_map_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(MaterialTheme.shapes.small)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = MaterialTheme.shapes.small,
                    )
                    .semantics {
                        contentDescription = mapContentDescription
                    },
            ) {
                OsmdroidMapContainer(
                    factory = { viewContext, tileProvider ->
                        MapView(viewContext, tileProvider).apply {
                            setTileSource(TileSourceFactory.MAPNIK)
                            setMultiTouchControls(true)
                            controller.setZoom(if (latitude != null && longitude != null) 16.0 else 12.0)
                            controller.setCenter(
                                GeoPoint(
                                    latitude ?: -6.2088,
                                    longitude ?: 106.8456,
                                )
                            )
                            markerRef[0] = Marker(this).apply {
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                icon = pinDrawable
                            }
                            overlays.add(
                                MapEventsOverlay(
                                    object : MapEventsReceiver {
                                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                                            if (latestEnabled && p != null) {
                                                latestOnSelect(p.latitude, p.longitude)
                                                return true
                                            }
                                            return false
                                        }

                                        override fun longPressHelper(p: GeoPoint?): Boolean {
                                            return false
                                        }
                                    }
                                )
                            )
                        }
                    },
                    update = { view ->
                        val marker = markerRef[0]
                        if (marker != null) {
                            marker.icon = pinDrawable
                            if (latitude != null && longitude != null) {
                                val point = GeoPoint(latitude, longitude)
                                marker.position = point
                                if (!view.overlays.contains(marker)) {
                                    view.overlays.add(marker)
                                }
                                if (view.zoomLevelDouble < 15.0) {
                                    view.controller.setZoom(16.0)
                                }
                                view.controller.animateTo(point)
                            } else {
                                view.overlays.remove(marker)
                            }
                        }
                        view.invalidate()
                    },
                    onRelease = {
                        markerRef[0] = null
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (isGeocoding) {
                Text(
                    text = stringResource(R.string.profile_map_geocoding),
                    style = MaterialTheme.typography.labelSmall,
                    color = extendedColors.warning,
                )
            } else if (statusNotice != null) {
                val noticeText = when (statusNotice) {
                    ProfileMapStatusNotice.PIN_UPDATED_FROM_ADDRESS ->
                        stringResource(R.string.profile_map_notice_pin_updated)
                    ProfileMapStatusNotice.ADDRESS_UPDATED_FROM_PIN ->
                        stringResource(R.string.profile_map_notice_address_updated)
                    ProfileMapStatusNotice.LOCATION_UNAVAILABLE ->
                        stringResource(R.string.profile_map_notice_location_unavailable)
                    ProfileMapStatusNotice.PERMISSION_DENIED ->
                        stringResource(R.string.profile_map_notice_permission_denied)
                }
                val noticeColor = when (statusNotice) {
                    ProfileMapStatusNotice.PIN_UPDATED_FROM_ADDRESS,
                    ProfileMapStatusNotice.ADDRESS_UPDATED_FROM_PIN -> MaterialTheme.colorScheme.tertiary
                    ProfileMapStatusNotice.LOCATION_UNAVAILABLE,
                    ProfileMapStatusNotice.PERMISSION_DENIED -> extendedColors.warning
                }
                Text(
                    text = noticeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = noticeColor,
                )
            }

            OutlinedButton(
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                onClick = onRequestCurrentLocation,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(18.dp),
                )
                Text(
                    text = stringResource(R.string.profile_map_use_current_location),
                )
            }
        }
    }
}
