package com.kinetix.shop.ui.screens.profile

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.models.common.DataOrigin
import com.kinetix.shop.state.profile.ProfileErrorUiState
import com.kinetix.shop.state.profile.ProfileLoadedUiState
import com.kinetix.shop.state.profile.ProfileLoadingUiState
import com.kinetix.shop.state.profile.ProfileSavingUiState
import com.kinetix.shop.ui.components.DeliveryMapPicker
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.FailureMessageMapper
import com.kinetix.shop.ui.components.ProfileSkeleton
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.profile.ProfileViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryAddressScreen(
    viewModel: ProfileViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val extendedColors = LocalKinetixColors.current

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.onUseCurrentLocation()
        } else {
            viewModel.onLocationPermissionDenied()
        }
    }

    val loadedState = state as? ProfileLoadedUiState

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        PullToRefreshBox(
            isRefreshing = loadedState?.isRefreshing == true,
            onRefresh = { viewModel.refreshProfile() },
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (val current = state) {
                    is ProfileLoadingUiState -> {
                        ProfileSkeleton()
                    }
                    is ProfileErrorUiState -> {
                        ErrorBannerBlock(
                            failure = current.failure,
                            onRetry = { viewModel.refreshProfile() },
                        )
                    }
                    is ProfileLoadedUiState,
                    is ProfileSavingUiState -> {
                        val isSaving = current is ProfileSavingUiState
                        val loaded = current as? ProfileLoadedUiState
                        val currentProfile = loaded?.profile ?: (current as? ProfileSavingUiState)?.currentProfile

                        if (currentProfile == null) {
                            Text(
                                text = stringResource(R.string.profile_not_created_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (loaded?.savedBanner == true) {
                            Text(
                                text = stringResource(R.string.profile_saved_banner),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }

                        if (loaded?.queuedOfflineBanner == true) {
                            Text(
                                text = stringResource(R.string.profile_queued_offline_banner),
                                style = MaterialTheme.typography.labelMedium,
                                color = extendedColors.warning,
                            )
                        } else if (currentProfile?.dataOrigin == DataOrigin.CACHE) {
                            Text(
                                text = stringResource(R.string.data_cached_banner),
                                style = MaterialTheme.typography.labelMedium,
                                color = extendedColors.warning,
                            )
                        }

                        val errorFailure = loaded?.errorFailure
                        if (errorFailure != null) {
                            Text(
                                text = FailureMessageMapper.resolve(errorFailure),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        DeliveryMapPicker(
                            latitude = loaded?.selectedLatitude ?: currentProfile?.latitude,
                            longitude = loaded?.selectedLongitude ?: currentProfile?.longitude,
                            isGeocoding = loaded?.isGeocodingMap == true,
                            statusNotice = loaded?.mapStatusNotice,
                            enabled = !isSaving,
                            onSelectCoordinates = { lat, lng ->
                                viewModel.onMapLocationSelected(lat, lng)
                            },
                            onRequestCurrentLocation = {
                                val hasFine = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                ) == PackageManager.PERMISSION_GRANTED
                                val hasCoarse = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasFine || hasCoarse) {
                                    viewModel.onUseCurrentLocation()
                                } else {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                        )
                                    )
                                }
                            },
                        )

                        OutlinedTextField(
                            value = loaded?.fullNameInput ?: currentProfile?.fullName.orEmpty(),
                            onValueChange = { viewModel.onFullNameChanged(it) },
                            enabled = !isSaving,
                            label = { Text(text = stringResource(R.string.profile_field_full_name)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.PersonFullName },
                        )
                        OutlinedTextField(
                            value = loaded?.phoneNumberInput ?: currentProfile?.phoneNumber.orEmpty(),
                            onValueChange = { viewModel.onPhoneNumberChanged(it) },
                            enabled = !isSaving,
                            label = { Text(text = stringResource(R.string.profile_field_phone)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.PhoneNumber },
                        )
                        OutlinedTextField(
                            value = loaded?.streetAddressInput ?: currentProfile?.streetAddress.orEmpty(),
                            onValueChange = { viewModel.onStreetAddressChanged(it) },
                            enabled = !isSaving,
                            label = { Text(text = stringResource(R.string.profile_field_street)) },
                            shape = MaterialTheme.shapes.small,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.AddressStreet },
                        )
                        OutlinedTextField(
                            value = loaded?.cityInput ?: currentProfile?.city.orEmpty(),
                            onValueChange = { viewModel.onCityChanged(it) },
                            enabled = !isSaving,
                            label = { Text(text = stringResource(R.string.profile_field_city)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.AddressLocality },
                        )
                        OutlinedTextField(
                            value = loaded?.postalCodeInput ?: currentProfile?.postalCode.orEmpty(),
                            onValueChange = { viewModel.onPostalCodeChanged(it) },
                            enabled = !isSaving,
                            label = { Text(text = stringResource(R.string.profile_field_postal_code)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Done,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.PostalCode },
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Button(
                            shape = MaterialTheme.shapes.small,
                            onClick = { viewModel.saveProfile() },
                            enabled = !isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = if (isSaving) {
                                    stringResource(R.string.profile_save_button_saving)
                                } else {
                                    stringResource(R.string.profile_save_button_idle)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
