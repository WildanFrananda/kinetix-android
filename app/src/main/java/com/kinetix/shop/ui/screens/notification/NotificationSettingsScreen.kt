package com.kinetix.shop.ui.screens.notification

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.notification.PushRegistrationStatus
import com.kinetix.shop.state.notification.NotificationPermissionStatus
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.notification.NotificationSettingsViewModel

@Composable
fun NotificationSettingsScreen(
    viewModel: NotificationSettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extendedColors = LocalKinetixColors.current
    val requiresRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun findHostActivity(
        source: Context,
    ): Activity? {
        var current: Context? = source
        while (current is ContextWrapper) {
            if (current is Activity) {
                return current
            }
            current = current.baseContext
        }
        return null
    }

    fun refreshPermissionSnapshot() {
        val areEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val isGranted = !requiresRuntimePermission || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        val activity = findHostActivity(context)
        val shouldShowRationale = requiresRuntimePermission && activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        viewModel.syncPermissionStatus(
            isRuntimePermissionRequired = requiresRuntimePermission,
            isGranted = isGranted,
            areSystemNotificationsEnabled = areEnabled,
            shouldShowRationale = shouldShowRationale,
        )
    }

    fun openSystemNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val areEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val activity = findHostActivity(context)
        val shouldShowRationale = requiresRuntimePermission && activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        viewModel.onPermissionRequestResult(
            granted = granted,
            areSystemNotificationsEnabled = areEnabled,
            shouldShowRationale = shouldShowRationale,
        )
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        refreshPermissionSnapshot()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissionSnapshot()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val (permBadgeRes, permBadgeColor) = when (state.permissionStatus) {
        NotificationPermissionStatus.GRANTED ->
            R.string.notification_status_on_badge to extendedColors.success
        NotificationPermissionStatus.NOT_REQUESTED,
        NotificationPermissionStatus.DENIED_CAN_ASK ->
            R.string.notification_status_off_badge to extendedColors.warning
        NotificationPermissionStatus.PERMANENTLY_DENIED ->
            R.string.notification_status_blocked_badge to MaterialTheme.colorScheme.error
    }

    val (regBadgeRes, regBadgeColor) = when (state.registration.status) {
        PushRegistrationStatus.REGISTERED ->
            R.string.notification_device_registered_badge to extendedColors.success
        PushRegistrationStatus.VERIFICATION_PENDING ->
            R.string.notification_device_verifying_badge to extendedColors.warning
        PushRegistrationStatus.RATE_LIMITED ->
            R.string.notification_device_rate_limited_badge to extendedColors.warning
        PushRegistrationStatus.REJECTED ->
            R.string.notification_device_rejected_badge to MaterialTheme.colorScheme.error
        PushRegistrationStatus.UNAVAILABLE ->
            R.string.notification_device_unavailable_badge to MaterialTheme.colorScheme.error
        PushRegistrationStatus.NOT_CONFIGURED ->
            R.string.notification_device_not_configured_badge to extendedColors.textMuted
        PushRegistrationStatus.UNREGISTERED ->
            R.string.notification_device_unregistered_badge to extendedColors.textMuted
    }

    val ownershipLabelRes = when (state.registration.status) {
        PushRegistrationStatus.REGISTERED -> R.string.notification_ownership_verified
        PushRegistrationStatus.VERIFICATION_PENDING -> R.string.notification_ownership_pending
        PushRegistrationStatus.NOT_CONFIGURED -> R.string.notification_ownership_not_configured
        PushRegistrationStatus.RATE_LIMITED -> R.string.notification_ownership_rate_limited
        PushRegistrationStatus.REJECTED -> R.string.notification_ownership_rejected
        PushRegistrationStatus.UNAVAILABLE,
        PushRegistrationStatus.UNREGISTERED -> R.string.notification_ownership_unregistered
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
                            text = stringResource(R.string.notification_permission_card_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, permBadgeColor),
                        ) {
                            Text(
                                text = stringResource(permBadgeRes),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = permBadgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Text(
                        text = when (state.permissionStatus) {
                            NotificationPermissionStatus.GRANTED ->
                                stringResource(R.string.notification_permission_granted_body)
                            NotificationPermissionStatus.PERMANENTLY_DENIED ->
                                stringResource(R.string.notification_permission_permanently_denied_body)
                            NotificationPermissionStatus.DENIED_CAN_ASK ->
                                stringResource(R.string.notification_permission_denied_body)
                            NotificationPermissionStatus.NOT_REQUESTED ->
                                stringResource(R.string.notification_permission_prompt_body)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = extendedColors.textMuted,
                    )

                    when (state.permissionStatus) {
                        NotificationPermissionStatus.NOT_REQUESTED,
                        NotificationPermissionStatus.DENIED_CAN_ASK -> {
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        openSystemNotificationSettings()
                                    }
                                },
                                shape = MaterialTheme.shapes.extraSmall,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.notification_allow_action),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                        }

                        NotificationPermissionStatus.PERMANENTLY_DENIED -> {
                            OutlinedButton(
                                onClick = { openSystemNotificationSettings() },
                                shape = MaterialTheme.shapes.extraSmall,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.notification_open_settings_action),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        NotificationPermissionStatus.GRANTED -> Unit
                    }
                }
            }

            Card(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.notification_device_card_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, regBadgeColor),
                        ) {
                            Text(
                                text = stringResource(regBadgeRes),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = regBadgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.notification_meta_platform),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extendedColors.textMuted,
                                )
                                Text(
                                    text = "ANDROID",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.notification_meta_token),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extendedColors.textMuted,
                                )
                                Text(
                                    text = state.registration.currentToken?.let { token ->
                                        LocaleFormatter.formatCompactHex(
                                            value = token,
                                            prefixLength = 8,
                                            suffixLength = 6,
                                        )
                                    } ?: stringResource(R.string.notification_token_unavailable),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.notification_meta_ownership),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extendedColors.textMuted,
                                )
                                Text(
                                    text = stringResource(ownershipLabelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    val syncFailure = state.syncFailure
                    if (syncFailure != null) {
                        ErrorBannerBlock(
                            failure = syncFailure,
                            onRetry = { viewModel.syncDeviceRegistration() },
                        )
                    } else if (state.syncCompletedNotice) {
                        Text(
                            text = stringResource(R.string.notification_sync_completed_notice),
                            style = MaterialTheme.typography.labelMedium,
                            color = extendedColors.success,
                        )
                    }

                    OutlinedButton(
                        enabled = !state.isSyncing && state.registration.isPushConfigured,
                        onClick = { viewModel.syncDeviceRegistration() },
                        shape = MaterialTheme.shapes.extraSmall,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = if (state.isSyncing) {
                                stringResource(R.string.notification_syncing_label)
                            } else {
                                stringResource(R.string.notification_sync_device_action)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Card(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
                        text = stringResource(R.string.notification_channels_section_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.notification_channel_general_name),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.notification_channel_general_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = extendedColors.textMuted,
                        )
                    }

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.notification_channel_orders_name),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.notification_channel_orders_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = extendedColors.textMuted,
                        )
                    }

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.notification_channel_calls_name),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.notification_channel_calls_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = extendedColors.textMuted,
                        )
                    }

                    OutlinedButton(
                        onClick = { openSystemNotificationSettings() },
                        shape = MaterialTheme.shapes.extraSmall,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.notification_open_settings_action),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.notification_sign_out_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.textMuted,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
    }
}
