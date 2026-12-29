package com.kinetix.shop.ui.screens.call

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallIceTransportPolicy
import com.kinetix.shop.models.call.VoiceCallMediaState
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.chat.ChatCounterpartRole
import com.kinetix.shop.state.call.VoiceCallPhase
import com.kinetix.shop.ui.components.ChatConnectionBadge
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.call.VoiceCallViewModel
import java.util.Locale

@Composable
fun VoiceCallScreen(
    viewModel: VoiceCallViewModel,
    onCloseScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val extendedColors = LocalKinetixColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun findHostActivity(
        baseContext: Context,
    ): Activity? {
        var current: Context? = baseContext
        while (current is ContextWrapper) {
            if (current is Activity) {
                return current
            }
            current = current.baseContext
        }
        return null
    }

    fun syncMicState() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val activity = findHostActivity(context)
        val showRationale = !granted && activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.RECORD_AUDIO,
        )
        viewModel.syncMicrophonePermission(
            isGranted = granted,
            shouldShowRationale = showRationale,
        )
    }

    fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val activity = findHostActivity(context)
        val showRationale = !granted && activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.RECORD_AUDIO,
        )
        viewModel.onMicrophonePermissionResult(
            granted = granted,
            shouldShowRationale = showRationale,
        )
    }

    LaunchedEffect(Unit) {
        syncMicState()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                syncMicState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val roleLabelRes = when (state.counterpartRole) {
        ChatCounterpartRole.SELLER -> R.string.chat_role_seller
        ChatCounterpartRole.COURIER -> R.string.chat_role_courier
        ChatCounterpartRole.PARTICIPANT -> R.string.chat_role_participant
    }
    val roleLabel = stringResource(roleLabelRes)
    val monogram = roleLabel.firstOrNull()?.uppercaseChar()?.toString() ?: "K"
    val compactCounterpart = LocaleFormatter.formatCompactHex(
        value = state.counterpartPrincipalId.value,
        prefixLength = 8,
        suffixLength = 4,
    )

    val formattedTimer = when (state.phase) {
        VoiceCallPhase.ACTIVE -> {
            val mins = state.elapsedSeconds / 60
            val secs = state.elapsedSeconds % 60
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
        VoiceCallPhase.OUTGOING_RINGING,
        VoiceCallPhase.INCOMING_RINGING -> {
            String.format(Locale.US, "00:%02d", state.remainingRingSeconds.coerceAtLeast(0))
        }
        else -> "--:--"
    }

    val statusText = when {
        state.answeredElsewhere -> stringResource(R.string.voice_call_status_answered_elsewhere)
        state.phase == VoiceCallPhase.PERMISSION_REQUIRED -> stringResource(R.string.voice_call_status_mic_needed)
        state.phase == VoiceCallPhase.PREPARING -> stringResource(R.string.voice_call_status_preparing)
        state.phase == VoiceCallPhase.OUTGOING_DIALING -> stringResource(R.string.voice_call_status_dialing)
        state.phase == VoiceCallPhase.OUTGOING_RINGING -> stringResource(R.string.voice_call_status_ringing)
        state.phase == VoiceCallPhase.INCOMING_RINGING -> stringResource(R.string.voice_call_status_incoming)
        state.phase == VoiceCallPhase.CONNECTING -> stringResource(R.string.voice_call_status_connecting)
        state.phase == VoiceCallPhase.ACTIVE -> when (state.mediaState) {
            VoiceCallMediaState.CONNECTED -> stringResource(R.string.voice_call_status_connected_audio)
            VoiceCallMediaState.RECONNECTING -> stringResource(R.string.voice_call_status_reconnecting_audio)
            else -> stringResource(R.string.voice_call_status_connecting)
        }
        state.callState == VoiceCallState.BUSY || state.endReason == VoiceCallEndReason.BUSY -> {
            stringResource(R.string.voice_call_status_busy)
        }
        state.callState == VoiceCallState.REJECTED || state.endReason == VoiceCallEndReason.REJECTED -> {
            stringResource(R.string.voice_call_status_declined)
        }
        state.callState == VoiceCallState.CANCELLED || state.endReason == VoiceCallEndReason.CANCELLED -> {
            stringResource(R.string.voice_call_status_cancelled)
        }
        state.callState == VoiceCallState.MISSED || state.endReason == VoiceCallEndReason.MISSED -> {
            stringResource(R.string.voice_call_status_missed)
        }
        state.endReason == VoiceCallEndReason.MAX_DURATION -> {
            stringResource(R.string.voice_call_status_max_duration)
        }
        state.callState == VoiceCallState.FAILED -> {
            stringResource(R.string.voice_call_status_failed)
        }
        else -> stringResource(R.string.voice_call_status_ended)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val relayLabel = if (state.transportPolicy == VoiceCallIceTransportPolicy.RELAY) {
                        stringResource(R.string.voice_call_badge_relay)
                    } else {
                        stringResource(R.string.voice_call_badge_direct)
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = extendedColors.successContainer,
                        border = BorderStroke(1.dp, extendedColors.success),
                    ) {
                        Text(
                            text = relayLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = extendedColors.success,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    ChatConnectionBadge(status = state.connectionStatus)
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
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = MaterialTheme.shapes.large,
                                ),
                        ) {
                            Text(
                                text = monogram,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }

                        Text(
                            text = roleLabel,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        if (compactCounterpart.isNotBlank()) {
                            Text(
                                text = compactCounterpart,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        val orderNum = state.orderNumber?.value
                        if (!orderNum.isNullOrBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Text(
                                    text = orderNum,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.size(6.dp))

                        Text(
                            text = formattedTimer,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = if (state.phase == VoiceCallPhase.ACTIVE) {
                                extendedColors.success
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.voice_call_privacy_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }

                if (state.phase == VoiceCallPhase.PERMISSION_REQUIRED) {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.voice_call_mic_permission_title),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (state.isPermissionPermanentlyDenied) {
                                    stringResource(R.string.voice_call_mic_permission_settings_body)
                                } else {
                                    stringResource(R.string.voice_call_mic_permission_body)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (state.isPermissionPermanentlyDenied) {
                                OutlinedButton(
                                    onClick = { openAppSettings() },
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.voice_call_open_settings_action),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            } else {
                                Button(
                                    onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text(text = stringResource(R.string.voice_call_allow_mic_action))
                                }
                            }
                        }
                    }
                }

                val activeFailure = state.failure
                if (activeFailure != null && state.phase != VoiceCallPhase.PERMISSION_REQUIRED) {
                    ErrorBannerBlock(
                        failure = activeFailure,
                        onRetry = {
                            if (state.isMicrophonePermissionGranted) {
                                viewModel.startOutgoingCall()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                    )
                }

                if (state.phase == VoiceCallPhase.ENDED && state.recentCalls.isNotEmpty()) {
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
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.voice_call_recent_history_title),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            state.recentCalls.take(5).forEachIndexed { index, record ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = LocaleFormatter.formatEpochMillisDateTime(record.startedAtEpochMillis),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val stateLabelRes = when (record.state) {
                                        VoiceCallState.ACTIVE -> R.string.voice_call_status_connected_audio
                                        VoiceCallState.REJECTED -> R.string.voice_call_status_declined
                                        VoiceCallState.CANCELLED -> R.string.voice_call_status_cancelled
                                        VoiceCallState.MISSED -> R.string.voice_call_status_missed
                                        VoiceCallState.BUSY -> R.string.voice_call_status_busy
                                        VoiceCallState.FAILED -> R.string.voice_call_status_failed
                                        VoiceCallState.RINGING -> R.string.voice_call_status_ringing
                                        VoiceCallState.INITIATED -> R.string.voice_call_status_dialing
                                        else -> R.string.voice_call_status_ended
                                    }
                                    val stateLabel = stringResource(stateLabelRes)
                                    val durationLabel = String.format(
                                        Locale.US,
                                        "%02d:%02d",
                                        record.durationSeconds / 60,
                                        record.durationSeconds % 60,
                                    )
                                    Text(
                                        text = "$stateLabel · $durationLabel",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (state.phase) {
                            VoiceCallPhase.INCOMING_RINGING -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Button(
                                        onClick = { viewModel.declineIncomingCall() },
                                        shape = MaterialTheme.shapes.small,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 52.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.voice_call_decline_action),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            if (state.isMicrophonePermissionGranted) {
                                                viewModel.acceptIncomingCall()
                                            } else {
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        shape = MaterialTheme.shapes.small,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = extendedColors.success,
                                            contentColor = MaterialTheme.colorScheme.onTertiary,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 52.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.voice_call_accept_action),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                    }
                                }
                            }

                            VoiceCallPhase.PREPARING,
                            VoiceCallPhase.OUTGOING_DIALING,
                            VoiceCallPhase.OUTGOING_RINGING,
                            VoiceCallPhase.CONNECTING,
                            VoiceCallPhase.ACTIVE -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = if (state.isMuted) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (state.isMuted) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 56.dp)
                                            .clickable { viewModel.toggleMute() },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_mic_off),
                                                contentDescription = null,
                                                tint = if (state.isMuted) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(modifier = Modifier.size(8.dp))
                                            Text(
                                                text = stringResource(
                                                    if (state.isMuted) {
                                                        R.string.voice_call_muted_label
                                                    } else {
                                                        R.string.voice_call_mute_label
                                                    },
                                                ),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (state.isMuted) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = if (state.isSpeakerEnabled) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (state.isSpeakerEnabled) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 56.dp)
                                            .clickable { viewModel.toggleSpeaker() },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_volume_up),
                                                contentDescription = null,
                                                tint = if (state.isSpeakerEnabled) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(modifier = Modifier.size(8.dp))
                                            Text(
                                                text = stringResource(R.string.voice_call_speaker_label),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (state.isSpeakerEnabled) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = { viewModel.endOrCancelCall() },
                                    shape = MaterialTheme.shapes.small,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.voice_call_end_action),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                }
                            }

                            VoiceCallPhase.PERMISSION_REQUIRED,
                            VoiceCallPhase.ENDED -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = onCloseScreen,
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.voice_call_close_action),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    if (state.orderNumber != null && state.isMicrophonePermissionGranted) {
                                        Button(
                                            onClick = { viewModel.startOutgoingCall() },
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp),
                                        ) {
                                            Text(text = stringResource(R.string.voice_call_call_again_action))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
