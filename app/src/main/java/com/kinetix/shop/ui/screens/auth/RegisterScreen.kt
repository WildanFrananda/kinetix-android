package com.kinetix.shop.ui.screens.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.state.common.FormAuthenticatedUiState
import com.kinetix.shop.state.common.FormBotChallengeRequiredUiState
import com.kinetix.shop.state.common.FormChallengeExpiredUiState
import com.kinetix.shop.state.common.FormDelayedUiState
import com.kinetix.shop.state.common.FormErrorUiState
import com.kinetix.shop.state.common.FormIdleUiState
import com.kinetix.shop.state.common.FormMfaChallengeUiState
import com.kinetix.shop.state.common.FormSubmittingUiState
import com.kinetix.shop.ui.components.FailureMessageMapper
import com.kinetix.shop.ui.components.TurnstileChallengeDialog
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.auth.RegisterViewModel

@Composable
fun RegisterScreen(
    viewModel: RegisterViewModel,
    onNavigateToSignIn: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = LocalKinetixColors.current
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    val controlsEnabled = state is FormIdleUiState || state is FormErrorUiState

    val challengeState = state as? FormBotChallengeRequiredUiState
    if (challengeState != null) {
        TurnstileChallengeDialog(
            challengeUrl = challengeState.challengeUrl,
            onToken = { token ->
                viewModel.register(
                    email = email,
                    password = password,
                    turnstileToken = token,
                )
            },
            onError = { viewModel.failBotChallenge() },
            onDismiss = { viewModel.cancelBotChallenge() },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_kinetix_mark),
                contentDescription = stringResource(R.string.brand_wordmark),
                modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.register_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.register_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                enabled = controlsEnabled,
                label = { Text(text = stringResource(R.string.field_email)) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.EmailAddress + ContentType.NewUsername },
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                enabled = controlsEnabled,
                label = { Text(text = stringResource(R.string.field_password)) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (controlsEnabled) {
                            viewModel.register(
                                email = email,
                                password = password,
                            )
                        }
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.NewPassword },
            )
            Spacer(modifier = Modifier.height(16.dp))

            when (val current = state) {
                is FormErrorUiState -> {
                    Text(
                        text = FailureMessageMapper.resolve(current.failure),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                is FormDelayedUiState -> {
                    Text(
                        text = stringResource(
                            R.string.register_delayed_banner,
                            current.secondsRemaining,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = extendedColors.warning,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                is FormIdleUiState,
                is FormSubmittingUiState,
                is FormAuthenticatedUiState,
                is FormMfaChallengeUiState,
                is FormChallengeExpiredUiState,
                is FormBotChallengeRequiredUiState -> Unit
            }

            Button(
                shape = MaterialTheme.shapes.small,
                onClick = {
                    viewModel.register(
                        email = email,
                        password = password,
                    )
                },
                enabled = controlsEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                val buttonLabel = when (val current = state) {
                    is FormSubmittingUiState -> stringResource(R.string.register_button_submitting)
                    is FormDelayedUiState -> stringResource(
                        R.string.register_button_delayed,
                        current.secondsRemaining,
                    )
                    is FormIdleUiState,
                    is FormErrorUiState,
                    is FormAuthenticatedUiState,
                    is FormMfaChallengeUiState,
                    is FormChallengeExpiredUiState,
                    is FormBotChallengeRequiredUiState -> stringResource(R.string.register_button_idle)
                }
                Text(text = buttonLabel)
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                shape = MaterialTheme.shapes.small,
                onClick = onNavigateToSignIn,
                enabled = controlsEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.register_switch_to_sign_in),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}
