package com.kinetix.shop.ui.screens.tracking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.tracking.TrackingConnectionStatus
import com.kinetix.shop.state.tracking.LiveTrackingActiveUiState
import com.kinetix.shop.state.tracking.LiveTrackingDisabledUiState
import com.kinetix.shop.state.tracking.LiveTrackingErrorUiState
import com.kinetix.shop.state.tracking.LiveTrackingLoadingUiState
import com.kinetix.shop.ui.components.CourierTrackingMap
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.LiveTrackingSkeleton
import com.kinetix.shop.ui.components.OrderStatusBadge
import com.kinetix.shop.ui.components.TrackingConnectionBadge
import com.kinetix.shop.ui.theme.KinetixPalette
import com.kinetix.shop.viewmodels.tracking.LiveTrackingViewModel

@Composable
fun LiveTrackingScreen(
    viewModel: LiveTrackingViewModel,
    onBackToOrder: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val active = state as? LiveTrackingActiveUiState

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.tracking_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            if (state !is LiveTrackingLoadingUiState) {
                TextButton(
                    enabled = active?.isRefreshingOrder != true,
                    shape = MaterialTheme.shapes.small,
                    onClick = { viewModel.refresh() },
                ) {
                    Text(
                        text = stringResource(R.string.orders_refresh),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        when (val current = state) {
            is LiveTrackingLoadingUiState -> {
                LiveTrackingSkeleton(
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            is LiveTrackingDisabledUiState -> {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.tracking_disabled_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.tracking_disabled_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = KinetixPalette.TextSecondary,
                        )
                        OutlinedButton(
                            onClick = onBackToOrder,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Text(
                                text = stringResource(R.string.tracking_back_to_order_action),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            is LiveTrackingErrorUiState -> {
                ErrorBannerBlock(
                    failure = current.failure,
                    onRetry = { viewModel.refresh() },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            is LiveTrackingActiveUiState -> {
                val order = current.order
                val location = current.latestLocation

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    val displayedFailure = current.orderRefreshFailure ?: current.streamFailure
                    if (displayedFailure != null) {
                        ErrorBannerBlock(
                            failure = displayedFailure,
                            onRetry = { viewModel.refresh() },
                        )
                    }

                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = order.orderNumber.value,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp),
                                )
                                OrderStatusBadge(status = order.status)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TrackingConnectionBadge(
                                    status = current.connectionStatus,
                                )

                                val syncedMillis = current.lastSyncedEpochMillis
                                if (syncedMillis != null) {
                                    Text(
                                        text = stringResource(
                                            R.string.tracking_synced_time_format,
                                            LocaleFormatter.formatEpochMillisTime(syncedMillis),
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = KinetixPalette.TextMuted,
                                    )
                                }
                            }
                        }
                    }

                    if (current.connectionStatus == TrackingConnectionStatus.SUSPENDED_ORDER_INACTIVE) {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.tracking_inactive_order_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.tracking_inactive_order_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KinetixPalette.TextSecondary,
                                )
                                OutlinedButton(
                                    onClick = onBackToOrder,
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                ) {
                                    Text(
                                        text = stringResource(R.string.tracking_back_to_order_action),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    } else {
                        CourierTrackingMap(
                            latestLocation = location,
                            trailPoints = current.trailPoints,
                        )
                    }

                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.tracking_telemetry_section_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )

                            if (location != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.tracking_speed_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = KinetixPalette.TextMuted,
                                            )
                                            Text(
                                                text = if (location.speedKmh != null) {
                                                    LocaleFormatter.formatSpeedKmh(location.speedKmh)
                                                } else {
                                                    stringResource(R.string.tracking_metric_unavailable)
                                                },
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.tracking_heading_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = KinetixPalette.TextMuted,
                                            )
                                            Text(
                                                text = if (location.bearingDeg != null) {
                                                    LocaleFormatter.formatHeadingDegrees(location.bearingDeg)
                                                } else {
                                                    stringResource(R.string.tracking_metric_unavailable)
                                                },
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.tracking_coordinates_label),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = KinetixPalette.TextMuted,
                                    )
                                    Text(
                                        text = LocaleFormatter.formatCoordinates(
                                            latitude = location.latitude,
                                            longitude = location.longitude,
                                        ),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = KinetixPalette.TextSecondary,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.tracking_last_ping_label),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = KinetixPalette.TextMuted,
                                    )
                                    Text(
                                        text = LocaleFormatter.formatIsoTimestamp(location.recordedAt),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = KinetixPalette.TextSecondary,
                                    )
                                }
                            } else {
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.tracking_waiting_position_title),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = stringResource(R.string.tracking_waiting_position_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = KinetixPalette.TextSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.tracking_destination_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KinetixPalette.TextMuted,
                                )
                                Text(
                                    text = order.shippingAddress,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.order_detail_tier_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KinetixPalette.TextMuted,
                                )
                                Text(
                                    text = order.shippingServiceTier,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = KinetixPalette.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
