package com.kinetix.shop.ui.components

import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kinetix.shop.R
import com.kinetix.shop.models.tracking.CourierLocationUpdate
import com.kinetix.shop.ui.theme.KinetixPalette
import java.io.File
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun CourierTrackingMap(
    latestLocation: CourierLocationUpdate?,
    trailPoints: List<CourierLocationUpdate>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lifecycleOwner = LocalLifecycleOwner.current
    var followCourier by remember { mutableStateOf(true) }
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var lastCenteredEventId by remember { mutableStateOf<String?>(null) }

    val accentArgb = KinetixPalette.Accent.toArgb()
    val markerCenterArgb = KinetixPalette.TextPrimary.toArgb()
    val markerRingArgb = KinetixPalette.Canvas.toArgb()

    val courierIcon = remember(density, accentArgb, markerCenterArgb, markerRingArgb) {
        val outerSizePx = (24f * density).toInt().coerceAtLeast(24)
        val innerInsetPx = (7f * density).toInt().coerceAtLeast(6)
        val strokePx = (2f * density).toInt().coerceAtLeast(2)

        val outerCircle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accentArgb)
            setStroke(strokePx, markerRingArgb)
            setSize(outerSizePx, outerSizePx)
        }
        val innerDot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(markerCenterArgb)
        }
        LayerDrawable(arrayOf(outerCircle, innerDot)).apply {
            setLayerInset(1, innerInsetPx, innerInsetPx, innerInsetPx, innerInsetPx)
            setBounds(0, 0, outerSizePx, outerSizePx)
        }
    }

    val mapView = remember(context) {
        val config = Configuration.getInstance()
        config.userAgentValue = context.packageName
        val tileDir = File(context.cacheDir, "osmdroid")
        config.osmdroidBasePath = tileDir
        config.osmdroidTileCache = File(tileDir, "tiles")

        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(12.0)
            controller.setCenter(GeoPoint(-6.2088, 106.8456))
            addMapListener(
                object : MapListener {
                    override fun onScroll(
                        event: ScrollEvent?,
                    ): Boolean {
                        if (event != null && (event.x != 0 || event.y != 0)) {
                            followCourier = false
                        }
                        return false
                    }

                    override fun onZoom(
                        event: ZoomEvent?,
                    ): Boolean {
                        return false
                    }
                }
            )
        }
    }

    val courierMarker = remember(mapView, courierIcon) {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = courierIcon
        }
    }

    val routePolyline = remember(mapView, accentArgb) {
        Polyline(mapView).apply {
            outlinePaint.color = accentArgb
            outlinePaint.strokeWidth = 8f
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    val mapAccessibilityDescription = stringResource(R.string.tracking_map_accessibility)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(276.dp)
            .clip(MaterialTheme.shapes.medium)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = MaterialTheme.shapes.medium,
            )
            .semantics {
                contentDescription = mapAccessibilityDescription
            },
    ) {
        AndroidView(
            factory = { mapView },
            update = { view ->
                val geoTrail = trailPoints.map { point ->
                    GeoPoint(point.latitude, point.longitude)
                }
                if (geoTrail.size >= 2) {
                    routePolyline.setPoints(geoTrail)
                    if (!view.overlays.contains(routePolyline)) {
                        view.overlays.add(0, routePolyline)
                    }
                } else {
                    view.overlays.remove(routePolyline)
                }

                if (latestLocation != null) {
                    val courierPoint = GeoPoint(
                        latestLocation.latitude,
                        latestLocation.longitude,
                    )
                    courierMarker.position = courierPoint
                    val bearing = latestLocation.bearingDeg
                    if (bearing != null) {
                        courierMarker.rotation = -bearing.toFloat()
                    }
                    if (!view.overlays.contains(courierMarker)) {
                        view.overlays.add(courierMarker)
                    }

                    val shouldCenter = followCourier && lastCenteredEventId != latestLocation.eventId
                    val forcedRecenter = recenterTrigger > 0
                    if (shouldCenter || forcedRecenter) {
                        if (view.zoomLevelDouble < 15.0) {
                            view.controller.setZoom(16.0)
                        }
                        view.controller.animateTo(courierPoint)
                        lastCenteredEventId = latestLocation.eventId
                        if (forcedRecenter) {
                            recenterTrigger = 0
                        }
                    }
                } else {
                    view.overlays.remove(courierMarker)
                }
                view.invalidate()
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (latestLocation == null) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.tracking_map_waiting_overlay),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        } else {
            OutlinedButton(
                onClick = {
                    followCourier = true
                    recenterTrigger += 1
                },
                shape = MaterialTheme.shapes.extraSmall,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_recenter),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.tracking_recenter_action),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
