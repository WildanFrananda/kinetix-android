package com.kinetix.shop.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.state.auth.TwoFactorSettingsCompletedUiState
import com.kinetix.shop.state.auth.TwoFactorSettingsDelayedUiState
import com.kinetix.shop.state.auth.TwoFactorSettingsErrorUiState
import com.kinetix.shop.state.auth.TwoFactorSettingsIdleUiState
import com.kinetix.shop.state.auth.TwoFactorSettingsSecretReadyUiState
import com.kinetix.shop.state.auth.TwoFactorSettingsSubmittingUiState
import com.kinetix.shop.ui.components.FailureMessageMapper
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.auth.TwoFactorSettingsViewModel

@Composable
fun TwoFactorSettingsScreen(
    viewModel: TwoFactorSettingsViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isTwoFactorEnabled by viewModel.isTwoFactorEnabled.collectAsStateWithLifecycle()
    val isLoadingStatus by viewModel.isLoadingStatus.collectAsStateWithLifecycle()
    val extendedColors = LocalKinetixColors.current
    var password by remember { mutableStateOf("") }
    var totpCode by remember { mutableStateOf("") }
    var showDisableDialog by remember { mutableStateOf(false) }

    val controlsEnabled =
        state !is TwoFactorSettingsSubmittingUiState && state !is TwoFactorSettingsDelayedUiState

    if (showDisableDialog) {
        AlertDialog(
            onDismissRequest = { showDisableDialog = false },
            title = { Text(text = stringResource(R.string.two_factor_disable_dialog_title)) },
            text = { Text(text = stringResource(R.string.two_factor_disable_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDisableDialog = false
                        viewModel.disableTwoFactor(
                            code = totpCode,
                            password = password,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.two_factor_disable_button),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDisableDialog = false },
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.two_factor_settings_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                )
                val statusLabel = when {
                    isLoadingStatus && isTwoFactorEnabled == null -> stringResource(R.string.two_factor_status_loading)
                    isTwoFactorEnabled == true -> stringResource(R.string.two_factor_status_enabled)
                    isTwoFactorEnabled == false -> stringResource(R.string.two_factor_status_disabled)
                    else -> null
                }
                if (statusLabel != null) {
                    val statusTint = when (isTwoFactorEnabled) {
                        true -> extendedColors.success
                        false -> extendedColors.warning
                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val statusBg = when (isTwoFactorEnabled) {
                        true -> extendedColors.successContainer
                        false -> extendedColors.warningContainer
                        null -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = statusBg,
                        border = BorderStroke(1.dp, statusTint),
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = statusTint,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                enabled = controlsEnabled,
                label = { Text(text = stringResource(R.string.field_account_password)) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.Password },
            )

            val showCodeField = isTwoFactorEnabled != false || state is TwoFactorSettingsSecretReadyUiState
            if (showCodeField) {
                OutlinedTextField(
                    value = totpCode,
                    onValueChange = { input ->
                        totpCode = input.filter { it.isDigit() }.take(6)
                    },
                    enabled = controlsEnabled,
                    label = { Text(text = stringResource(R.string.field_authenticator_code)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentType = ContentType.SmsOtpCode },
                )
            }

            when (val current = state) {
                is TwoFactorSettingsErrorUiState -> {
                    Text(
                        text = FailureMessageMapper.resolve(current.failure),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                is TwoFactorSettingsDelayedUiState -> {
                    Text(
                        text = stringResource(
                            R.string.two_factor_delayed_banner,
                            current.secondsRemaining,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = extendedColors.warning,
                    )
                }
                is TwoFactorSettingsCompletedUiState -> {
                    Text(
                        text = if (current.enabled) {
                            stringResource(R.string.two_factor_completed_enabled)
                        } else {
                            stringResource(R.string.two_factor_completed_disabled)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = extendedColors.success,
                    )
                }
                is TwoFactorSettingsSecretReadyUiState -> {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.two_factor_secret_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = current.secret.secret,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(
                                    R.string.two_factor_uri_label,
                                    current.secret.qrCodeUrl,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                is TwoFactorSettingsIdleUiState,
                is TwoFactorSettingsSubmittingUiState -> Unit
            }

            Spacer(modifier = Modifier.height(4.dp))

            val showEnableFlow = isTwoFactorEnabled != true
            val showDisableFlow = isTwoFactorEnabled != false

            if (showEnableFlow) {
                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = {
                        viewModel.requestSetupSecret(password = password)
                    },
                    enabled = controlsEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.two_factor_generate_secret_button),
                    )
                }

                if (state is TwoFactorSettingsSecretReadyUiState || isTwoFactorEnabled == null) {
                    Button(
                        shape = MaterialTheme.shapes.small,
                        onClick = {
                            viewModel.enableTwoFactor(
                                code = totpCode,
                                password = password,
                            )
                        },
                        enabled = controlsEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.two_factor_enable_button),
                        )
                    }
                }
            }

            if (showDisableFlow) {
                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    onClick = { showDisableDialog = true },
                    enabled = controlsEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.two_factor_disable_button),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
