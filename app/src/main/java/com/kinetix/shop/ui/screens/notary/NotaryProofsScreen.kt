package com.kinetix.shop.ui.screens.notary

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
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
import com.kinetix.shop.models.notary.RawProofBytes
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.state.notary.NotaryExportNoticeKind
import com.kinetix.shop.state.notary.NotaryProofTab
import com.kinetix.shop.state.notification.NotificationPermissionStatus
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.NotaryEvidenceProofCard
import com.kinetix.shop.ui.components.NotaryLiabilityProofCard
import com.kinetix.shop.ui.components.NotaryProofTabSwitcher
import com.kinetix.shop.ui.components.NotaryProofsSkeleton
import com.kinetix.shop.ui.components.NotificationPermissionBannerCard
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.notary.NotaryProofsViewModel
import com.kinetix.shop.viewmodels.notification.NotificationSettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotaryProofsScreen(
    viewModel: NotaryProofsViewModel,
    modifier: Modifier = Modifier,
    notificationSettingsViewModel: NotificationSettingsViewModel? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val notificationState = notificationSettingsViewModel?.uiState?.collectAsStateWithLifecycle()?.value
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

    fun refreshNotificationPermission() {
        val notifVm = notificationSettingsViewModel ?: return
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
        notifVm.syncPermissionStatus(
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

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val notifVm = notificationSettingsViewModel ?: return@rememberLauncherForActivityResult
        val areEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val activity = findHostActivity(context)
        val shouldShowRationale = if (requiresRuntimePermission && activity != null) {
            ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        } else {
            false
        }
        notifVm.onPermissionRequestResult(
            granted = granted,
            areSystemNotificationsEnabled = areEnabled,
            shouldShowRationale = shouldShowRationale,
        )
    }

    DisposableEffect(lifecycleOwner, notificationSettingsViewModel) {
        refreshNotificationPermission()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshNotificationPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.completeExportToUri(uri.toString())
        } else {
            viewModel.cancelPendingExport()
        }
    }

    fun startByteExactExport(
        fileName: String,
        rawBytes: RawProofBytes,
    ) {
        viewModel.prepareExport(
            suggestedFileName = fileName,
            rawBytes = rawBytes,
        )
        createDocumentLauncher.launch(fileName)
    }

    fun copyRawJsonToClipboard(
        rawBytes: RawProofBytes,
    ) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(
            ClipData.newPlainText(
                "kinetix-notary-proof",
                rawBytes.utf8Text(),
            )
        )
        viewModel.recordRawJsonCopied(rawBytes.size)
    }

    val isActiveTabRefreshing = when (state.selectedTab) {
        NotaryProofTab.BALANCE -> state.isLoadingLiability && state.liabilityBundle != null
        NotaryProofTab.ORDERS -> state.isLoadingOrderEvidence && state.orderEvidenceBundle != null
        NotaryProofTab.REVIEWS -> state.isLoadingReviewEvidence && state.reviewEvidenceBundle != null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        PullToRefreshBox(
            isRefreshing = isActiveTabRefreshing,
            onRefresh = { viewModel.refreshActiveTab() },
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                NotaryProofTabSwitcher(
                    selectedTab = state.selectedTab,
                    onSelectTab = { tab -> viewModel.selectTab(tab) },
                )

                val exportNotice = state.exportNotice
                if (exportNotice != null) {
                    when (exportNotice.kind) {
                        NotaryExportNoticeKind.EXPORTED,
                        NotaryExportNoticeKind.COPIED -> {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, extendedColors.success),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (exportNotice.kind == NotaryExportNoticeKind.EXPORTED) {
                                            pluralStringResource(
                                                R.plurals.notary_exported_bytes_banner,
                                                exportNotice.byteCount,
                                                exportNotice.byteCount,
                                            )
                                        } else {
                                            pluralStringResource(
                                                R.plurals.notary_copied_bytes_banner,
                                                exportNotice.byteCount,
                                                exportNotice.byteCount,
                                            )
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extendedColors.success,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                    )
                                    TextButton(
                                        onClick = { viewModel.dismissExportNotice() },
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notary_dismiss_notice_action),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }

                        NotaryExportNoticeKind.FAILED -> {
                            val exportFailure = exportNotice.failure
                            if (exportFailure != null) {
                                ErrorBannerBlock(
                                    failure = exportFailure,
                                    onRetry = null,
                                )
                            }
                        }
                    }
                }

                when (state.selectedTab) {
                    NotaryProofTab.BALANCE -> {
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
                                        text = stringResource(R.string.notary_epoch_label),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (state.epochInput.trim() == "latest") {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                        ),
                                        modifier = Modifier.clickable(
                                            enabled = !state.isLoadingLiability,
                                            onClick = { viewModel.selectLatestEpoch() },
                                        ),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notary_epoch_latest_chip),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = if (state.epochInput.trim() == "latest") {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = state.epochInput,
                                        onValueChange = { viewModel.onEpochInputChanged(it) },
                                        singleLine = true,
                                        enabled = !state.isLoadingLiability,
                                        placeholder = {
                                            Text(
                                                text = stringResource(R.string.notary_epoch_placeholder),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = extendedColors.textMuted,
                                            )
                                        },
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = { viewModel.fetchLiabilityProofs() },
                                        ),
                                        shape = MaterialTheme.shapes.extraSmall,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        enabled = !state.isLoadingLiability,
                                        onClick = { viewModel.fetchLiabilityProofs() },
                                        shape = MaterialTheme.shapes.extraSmall,
                                        modifier = Modifier.heightIn(min = 52.dp),
                                    ) {
                                        Text(
                                            text = if (state.isLoadingLiability) {
                                                stringResource(R.string.notary_fetching_label)
                                            } else {
                                                stringResource(R.string.notary_fetch_action)
                                            },
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                        val liabilityFailure = state.liabilityFailure
                        if (liabilityFailure != null) {
                            ErrorBannerBlock(
                                failure = liabilityFailure,
                                onRetry = { viewModel.fetchLiabilityProofs() },
                            )
                        }

                        val bundle = state.liabilityBundle
                        if (state.isLoadingLiability && bundle == null) {
                            NotaryProofsSkeleton()
                        } else if (bundle != null) {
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
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.notary_epoch_heading_format,
                                                bundle.epoch,
                                            ),
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Surface(
                                            shape = MaterialTheme.shapes.extraSmall,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, extendedColors.success),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.notary_status_anchored),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = extendedColors.success,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notary_meta_as_of),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extendedColors.textMuted,
                                        )
                                        Text(
                                            text = LocaleFormatter.formatIsoTimestamp(bundle.asOf),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notary_meta_chain_id),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extendedColors.textMuted,
                                        )
                                        Text(
                                            text = bundle.ledger.chainId,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notary_meta_ledger),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extendedColors.textMuted,
                                        )
                                        Text(
                                            text = LocaleFormatter.formatCompactHex(
                                                value = bundle.ledger.address,
                                                prefixLength = 6,
                                                suffixLength = 4,
                                            ),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notary_meta_digest),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extendedColors.textMuted,
                                        )
                                        Text(
                                            text = LocaleFormatter.formatCompactHex(
                                                value = bundle.digest,
                                                prefixLength = 8,
                                                suffixLength = 4,
                                            ),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    if (bundle.proofs.size > 1) {
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                        OutlinedButton(
                                            enabled = !state.isExporting,
                                            onClick = {
                                                startByteExactExport(
                                                    fileName = bundle.suggestedBundleFileName,
                                                    rawBytes = bundle.rawBundleBytes,
                                                )
                                            },
                                            shape = MaterialTheme.shapes.extraSmall,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 44.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.notary_export_bundle_action),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }

                            if (bundle.proofs.isEmpty()) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.notary_liability_empty_title),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = stringResource(R.string.notary_liability_empty_message),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extendedColors.textMuted,
                                        )
                                    }
                                }
                            } else {
                                bundle.proofs.forEach { proofDocument ->
                                    NotaryLiabilityProofCard(
                                        document = proofDocument,
                                        isExporting = state.isExporting,
                                        onExportJson = {
                                            startByteExactExport(
                                                fileName = proofDocument.suggestedFileName,
                                                rawBytes = proofDocument.rawBytes,
                                            )
                                        },
                                        onCopyRawJson = {
                                            copyRawJsonToClipboard(proofDocument.rawBytes)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    NotaryProofTab.ORDERS -> {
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
                                Text(
                                    text = stringResource(R.string.notary_order_reference_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = state.orderNumberInput,
                                        onValueChange = { viewModel.onOrderNumberInputChanged(it) },
                                        singleLine = true,
                                        enabled = !state.isLoadingOrderEvidence,
                                        placeholder = {
                                            Text(
                                                text = stringResource(R.string.notary_order_reference_placeholder),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = extendedColors.textMuted,
                                            )
                                        },
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = { viewModel.fetchOrderEvidence() },
                                        ),
                                        shape = MaterialTheme.shapes.extraSmall,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        enabled = !state.isLoadingOrderEvidence,
                                        onClick = { viewModel.fetchOrderEvidence() },
                                        shape = MaterialTheme.shapes.extraSmall,
                                        modifier = Modifier.heightIn(min = 52.dp),
                                    ) {
                                        Text(
                                            text = if (state.isLoadingOrderEvidence) {
                                                stringResource(R.string.notary_fetching_label)
                                            } else {
                                                stringResource(R.string.notary_fetch_action)
                                            },
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                        val orderFailure = state.orderEvidenceFailure
                        if (orderFailure != null) {
                            ErrorBannerBlock(
                                failure = orderFailure,
                                onRetry = { viewModel.fetchOrderEvidence() },
                            )
                        }

                        val orderBundle = state.orderEvidenceBundle
                        if (state.isLoadingOrderEvidence && orderBundle == null) {
                            NotaryProofsSkeleton()
                        } else if (orderBundle == null && orderFailure == null) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.notary_order_idle_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extendedColors.textMuted,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        } else if (orderBundle != null) {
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
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = orderBundle.reference,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp),
                                        )
                                        val isPendingOnly = orderBundle.pendingCount > 0 && orderBundle.proofs.isEmpty()
                                        val badgeColor = if (isPendingOnly) {
                                            extendedColors.warning
                                        } else {
                                            extendedColors.success
                                        }
                                        Surface(
                                            shape = MaterialTheme.shapes.extraSmall,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, badgeColor),
                                        ) {
                                            Text(
                                                text = if (isPendingOnly) {
                                                    stringResource(R.string.notary_status_pending)
                                                } else {
                                                    stringResource(R.string.notary_status_anchored)
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }

                                    if (orderBundle.pendingCount > 0) {
                                        Text(
                                            text = pluralStringResource(
                                                R.plurals.notary_pending_records_message,
                                                orderBundle.pendingCount,
                                                orderBundle.pendingCount,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extendedColors.warning,
                                        )
                                    }

                                    if (orderBundle.proofs.size > 1) {
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                        OutlinedButton(
                                            enabled = !state.isExporting,
                                            onClick = {
                                                startByteExactExport(
                                                    fileName = orderBundle.suggestedBundleFileName,
                                                    rawBytes = orderBundle.rawBundleBytes,
                                                )
                                            },
                                            shape = MaterialTheme.shapes.extraSmall,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 44.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.notary_export_bundle_action),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }

                            orderBundle.proofs.forEach { proofDocument ->
                                NotaryEvidenceProofCard(
                                    document = proofDocument,
                                    isExporting = state.isExporting,
                                    onExportJson = {
                                        startByteExactExport(
                                            fileName = proofDocument.suggestedFileName,
                                            rawBytes = proofDocument.rawBytes,
                                        )
                                    },
                                    onCopyRawJson = {
                                        copyRawJsonToClipboard(proofDocument.rawBytes)
                                    },
                                )
                            }
                        }
                    }

                    NotaryProofTab.REVIEWS -> {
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
                                Text(
                                    text = stringResource(R.string.notary_review_reference_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                if (state.savedConfirmedReviews.isNotEmpty()) {
                                    Text(
                                        text = stringResource(R.string.notary_saved_reviews_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extendedColors.textMuted,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                    ) {
                                        state.savedConfirmedReviews.forEach { saved ->
                                            val savedReviewId = saved.reviewId?.value.orEmpty()
                                            if (savedReviewId.isNotEmpty()) {
                                                val isSelected = state.reviewIdInput.trim() == savedReviewId
                                                val chipLabel = when (saved.targetType) {
                                                    ReviewTargetType.PRODUCT_REVIEW -> stringResource(
                                                        R.string.notary_saved_review_product_chip_format,
                                                        saved.productSku?.value ?: LocaleFormatter.formatCompactHex(savedReviewId, 6, 4),
                                                    )
                                                    ReviewTargetType.DRIVER_RATING -> stringResource(
                                                        R.string.notary_saved_review_courier_chip,
                                                    )
                                                }
                                                Surface(
                                                    shape = MaterialTheme.shapes.extraSmall,
                                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                                    border = BorderStroke(
                                                        width = 1.dp,
                                                        color = if (isSelected) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.outline
                                                        },
                                                    ),
                                                    modifier = Modifier.clickable(
                                                        enabled = !state.isLoadingReviewEvidence,
                                                        onClick = { viewModel.selectSavedReviewId(savedReviewId) },
                                                    ),
                                                ) {
                                                    Text(
                                                        text = chipLabel,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (isSelected) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        },
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = state.reviewIdInput,
                                        onValueChange = { viewModel.onReviewIdInputChanged(it) },
                                        singleLine = true,
                                        enabled = !state.isLoadingReviewEvidence,
                                        placeholder = {
                                            Text(
                                                text = stringResource(R.string.notary_review_reference_placeholder),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = extendedColors.textMuted,
                                            )
                                        },
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = { viewModel.fetchReviewEvidence() },
                                        ),
                                        shape = MaterialTheme.shapes.extraSmall,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        enabled = !state.isLoadingReviewEvidence,
                                        onClick = { viewModel.fetchReviewEvidence() },
                                        shape = MaterialTheme.shapes.extraSmall,
                                        modifier = Modifier.heightIn(min = 52.dp),
                                    ) {
                                        Text(
                                            text = if (state.isLoadingReviewEvidence) {
                                                stringResource(R.string.notary_fetching_label)
                                            } else {
                                                stringResource(R.string.notary_fetch_action)
                                            },
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                        val reviewFailure = state.reviewEvidenceFailure
                        if (reviewFailure != null) {
                            ErrorBannerBlock(
                                failure = reviewFailure,
                                onRetry = { viewModel.fetchReviewEvidence() },
                            )
                        }

                        val reviewBundle = state.reviewEvidenceBundle
                        if (state.isLoadingReviewEvidence && reviewBundle == null) {
                            NotaryProofsSkeleton()
                        } else if (reviewBundle == null && reviewFailure == null) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.notary_review_idle_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extendedColors.textMuted,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        } else if (reviewBundle != null) {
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
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = LocaleFormatter.formatCompactHex(
                                                value = reviewBundle.reference,
                                                prefixLength = 10,
                                                suffixLength = 6,
                                            ),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp),
                                        )
                                        val isPendingOnly = reviewBundle.pendingCount > 0 && reviewBundle.proofs.isEmpty()
                                        val badgeColor = if (isPendingOnly) {
                                            extendedColors.warning
                                        } else {
                                            extendedColors.success
                                        }
                                        Surface(
                                            shape = MaterialTheme.shapes.extraSmall,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, badgeColor),
                                        ) {
                                            Text(
                                                text = if (isPendingOnly) {
                                                    stringResource(R.string.notary_status_pending)
                                                } else {
                                                    stringResource(R.string.notary_status_anchored)
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }

                                    if (reviewBundle.pendingCount > 0) {
                                        Text(
                                            text = pluralStringResource(
                                                R.plurals.notary_pending_records_message,
                                                reviewBundle.pendingCount,
                                                reviewBundle.pendingCount,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extendedColors.warning,
                                        )
                                    }
                                }
                            }

                            reviewBundle.proofs.forEach { proofDocument ->
                                NotaryEvidenceProofCard(
                                    document = proofDocument,
                                    isExporting = state.isExporting,
                                    onExportJson = {
                                        startByteExactExport(
                                            fileName = proofDocument.suggestedFileName,
                                            rawBytes = proofDocument.rawBytes,
                                        )
                                    },
                                    onCopyRawJson = {
                                        copyRawJsonToClipboard(proofDocument.rawBytes)
                                    },
                                )
                            }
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
                        text = stringResource(R.string.notary_verification_footer),
                        style = MaterialTheme.typography.bodySmall,
                        color = extendedColors.textMuted,
                        modifier = Modifier.padding(14.dp),
                    )
                }

                if (notificationState != null &&
                    notificationState.permissionStatus != NotificationPermissionStatus.GRANTED
                ) {
                    NotificationPermissionBannerCard(
                        permissionStatus = notificationState.permissionStatus,
                        onRequestPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openSystemNotificationSettings()
                            }
                        },
                        onOpenSystemSettings = { openSystemNotificationSettings() },
                    )
                }
            }
        }
    }
}
