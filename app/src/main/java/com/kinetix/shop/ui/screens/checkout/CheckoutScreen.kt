package com.kinetix.shop.ui.screens.checkout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.CheckoutRollbackReasonCategory
import com.kinetix.shop.core.failure.CheckoutRolledBackFailure
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.state.checkout.CheckoutCompletedUiState
import com.kinetix.shop.state.checkout.CheckoutErrorUiState
import com.kinetix.shop.state.checkout.CheckoutLoadingUiState
import com.kinetix.shop.state.checkout.CheckoutReadyUiState
import com.kinetix.shop.ui.components.CheckoutOrderPlacedContent
import com.kinetix.shop.ui.components.CheckoutSkeleton
import com.kinetix.shop.ui.components.CheckoutUnfinishedCard
import com.kinetix.shop.ui.components.CheckoutWaitingRoomCard
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.TurnstileChallengeDialog
import com.kinetix.shop.ui.theme.KinetixPalette
import com.kinetix.shop.viewmodels.checkout.CheckoutViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CheckoutScreen(
    viewModel: CheckoutViewModel,
    onNavigateToWallet: () -> Unit,
    onViewOrder: (OrderId) -> Unit,
    onBackToCart: () -> Unit,
    onContinueShopping: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    var recipientNameInput by rememberSaveable { mutableStateOf("") }
    var recipientPhoneInput by rememberSaveable { mutableStateOf("") }
    var shippingAddressInput by rememberSaveable { mutableStateOf("") }
    var selectedTierWire by rememberSaveable { mutableStateOf<String?>(null) }
    var voucherInput by rememberSaveable { mutableStateOf("") }
    var voucherExcluded by rememberSaveable { mutableStateOf(false) }
    var initializedProfileId by rememberSaveable { mutableStateOf<Long?>(null) }

    val ready = state as? CheckoutReadyUiState
    BackHandler(enabled = ready?.isSubmitting == true) {}

    val confirmedProfile = ready?.confirmedProfile
    LaunchedEffect(confirmedProfile?.id) {
        if (confirmedProfile != null && initializedProfileId != confirmedProfile.id) {
            if (recipientNameInput.isBlank()) {
                recipientNameInput = confirmedProfile.fullName
            }
            if (recipientPhoneInput.isBlank()) {
                recipientPhoneInput = confirmedProfile.phoneNumber
            }
            if (shippingAddressInput.isBlank()) {
                shippingAddressInput = listOf(
                    confirmedProfile.streetAddress,
                    confirmedProfile.city,
                    confirmedProfile.postalCode,
                ).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
            }
            initializedProfileId = confirmedProfile.id
        }
    }

    val challengeUrl = ready?.botChallengeUrl
    if (challengeUrl != null) {
        TurnstileChallengeDialog(
            challengeUrl = challengeUrl,
            onToken = { token -> viewModel.submitBotChallengeToken(token) },
            onError = { viewModel.failBotChallenge() },
            onDismiss = { viewModel.cancelBotChallenge() },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.checkout_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            if (state is CheckoutReadyUiState || state is CheckoutErrorUiState) {
                TextButton(
                    enabled = ready?.isRefreshing != true && ready?.isSubmitting != true,
                    shape = MaterialTheme.shapes.small,
                    onClick = { viewModel.refresh() },
                ) {
                    Text(
                        text = stringResource(R.string.checkout_refresh),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        when (val current = state) {
            is CheckoutLoadingUiState -> {
                CheckoutSkeleton(
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            is CheckoutErrorUiState -> {
                ErrorBannerBlock(
                    failure = current.failure,
                    onRetry = { viewModel.refresh() },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            is CheckoutCompletedUiState -> {
                CheckoutOrderPlacedContent(
                    order = current.order,
                    remainingCart = current.remainingCart,
                    cartRefreshFailed = current.cartRefreshFailed,
                    onViewOrder = { onViewOrder(current.order.id) },
                    onBackToCart = onBackToCart,
                    onContinueShopping = onContinueShopping,
                    modifier = Modifier.weight(1f),
                )
            }

            is CheckoutReadyUiState -> {
                val cart = current.cart
                val hasUnfinished = current.unfinishedAttempt != null
                val hasWaitingRoom = current.waitingRoomStatus != null
                val canEditForm = current.isCheckoutEnabled &&
                    current.ledgerUnavailableFailure == null &&
                    !hasUnfinished &&
                    !hasWaitingRoom &&
                    !current.isSubmitting
                val canSubmitNew = canEditForm &&
                    cart.items.isNotEmpty() &&
                    !cart.hasMultipleMerchants()
                val selectedTier = ShippingServiceTier.fromWire(selectedTierWire)

                val effectiveVoucherOverride = when {
                    voucherExcluded -> ""
                    voucherInput.isNotBlank() -> voucherInput.trim()
                    else -> null
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    val unfinished = current.unfinishedAttempt
                    if (unfinished != null) {
                        CheckoutUnfinishedCard(
                            attempt = unfinished,
                            isBusy = current.isSubmitting,
                            onRetrySameCheckout = { viewModel.retryUnfinishedCheckout() },
                            onDiscard = { viewModel.discardUnfinishedCheckout() },
                        )
                    }

                    val waitingRoom = current.waitingRoomStatus
                    if (waitingRoom != null) {
                        CheckoutWaitingRoomCard(
                            status = waitingRoom,
                            countdownSeconds = current.waitingRoomCountdownSeconds,
                            onCheckNow = { viewModel.checkWaitingRoomNow() },
                            onLeaveQueue = { viewModel.dismissWaitingRoom() },
                        )
                    }

                    val ledgerFailure = current.ledgerUnavailableFailure
                    if (ledgerFailure != null) {
                        ErrorBannerBlock(
                            failure = ledgerFailure,
                            onRetry = { viewModel.refresh() },
                        )
                    }

                    val actionFailure = current.actionFailure
                    if (actionFailure != null) {
                        ErrorBannerBlock(
                            failure = actionFailure,
                            onRetry = null,
                        )
                        val isEscrowShort = actionFailure is CheckoutRolledBackFailure &&
                            actionFailure.reasonCategory == CheckoutRollbackReasonCategory.ESCROW
                        if (isEscrowShort && current.isWalletTopUpEnabled) {
                            OutlinedButton(
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                onClick = onNavigateToWallet,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.checkout_escrow_topup_cta),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (!current.isCheckoutEnabled) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, KinetixPalette.WarningAmber),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.checkout_disabled_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = KinetixPalette.WarningAmber,
                                modifier = Modifier.padding(12.dp),
                            )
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.checkout_wallet_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KinetixPalette.TextMuted,
                                )
                                val wallet = current.wallet
                                Text(
                                    text = if (wallet != null) {
                                        LocaleFormatter.formatMoney(
                                            amount = wallet.availableBalance,
                                            currencyCode = wallet.currency,
                                        )
                                    } else {
                                        stringResource(R.string.checkout_wallet_unavailable)
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (wallet != null && !current.walletUnavailable) {
                                        KinetixPalette.SuccessMint
                                    } else {
                                        KinetixPalette.TextSecondary
                                    },
                                )
                            }

                            if (current.isWalletTopUpEnabled) {
                                OutlinedButton(
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    onClick = onNavigateToWallet,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.checkout_wallet_topup_action),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }

                    if (cart.items.isEmpty()) {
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
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.checkout_empty_cart_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = stringResource(R.string.checkout_empty_cart_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KinetixPalette.TextMuted,
                                    textAlign = TextAlign.Center,
                                )
                                OutlinedButton(
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    onClick = onBackToCart,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.checkout_back_to_cart),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    } else {
                        if (cart.hasMultipleMerchants()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, KinetixPalette.WarningAmber),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.cart_single_merchant_warning),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KinetixPalette.WarningAmber,
                                    modifier = Modifier.padding(12.dp),
                                )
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
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(R.string.checkout_delivery_section_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (current.confirmedProfile != null) {
                                        Text(
                                            text = stringResource(R.string.checkout_profile_prefilled_note),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = KinetixPalette.TextMuted,
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = recipientNameInput,
                                    onValueChange = { updated ->
                                        recipientNameInput = updated.take(NetworkPolicy.MAX_RECIPIENT_NAME_LENGTH)
                                        viewModel.clearActionFailure()
                                    },
                                    enabled = canEditForm,
                                    label = { Text(text = stringResource(R.string.checkout_recipient_name_label)) },
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.small,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Words,
                                        imeAction = ImeAction.Next,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { contentType = ContentType.PersonFullName },
                                )

                                OutlinedTextField(
                                    value = recipientPhoneInput,
                                    onValueChange = { updated ->
                                        recipientPhoneInput = updated.take(NetworkPolicy.MAX_RECIPIENT_PHONE_LENGTH)
                                        viewModel.clearActionFailure()
                                    },
                                    enabled = canEditForm,
                                    label = { Text(text = stringResource(R.string.checkout_recipient_phone_label)) },
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.small,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Phone,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Next,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { contentType = ContentType.PhoneNumber },
                                )

                                OutlinedTextField(
                                    value = shippingAddressInput,
                                    onValueChange = { updated ->
                                        shippingAddressInput = updated.take(NetworkPolicy.MAX_SHIPPING_ADDRESS_LENGTH)
                                        viewModel.clearActionFailure()
                                    },
                                    enabled = canEditForm,
                                    label = { Text(text = stringResource(R.string.checkout_shipping_address_label)) },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = MaterialTheme.shapes.small,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { focusManager.clearFocus() },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { contentType = ContentType.PostalAddress },
                                )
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
                                Text(
                                    text = stringResource(R.string.checkout_shipping_tier_section_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (current.availableTiersOverride.isNotEmpty()) {
                                        stringResource(R.string.checkout_available_tiers_notice)
                                    } else {
                                        stringResource(R.string.checkout_shipping_tier_hint)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (current.availableTiersOverride.isNotEmpty()) {
                                        KinetixPalette.WarningAmber
                                    } else {
                                        KinetixPalette.TextMuted
                                    },
                                )

                                val tierOptions = buildList<Pair<ShippingServiceTier?, Int>> {
                                    add(null to R.string.checkout_shipping_tier_auto)
                                    add(ShippingServiceTier.KINETIX_REGULAR to R.string.checkout_shipping_tier_regular)
                                    add(ShippingServiceTier.KINETIX_SAMEDAY to R.string.checkout_shipping_tier_sameday)
                                    add(ShippingServiceTier.KINETIX_INSTANT to R.string.checkout_shipping_tier_instant)
                                    add(ShippingServiceTier.KINETIX_CARGO to R.string.checkout_shipping_tier_cargo)
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    tierOptions.forEach { (tier, labelRes) ->
                                        val isSelected = selectedTier == tier
                                        val isAllowedByServer = tier == null ||
                                            current.availableTiersOverride.isEmpty() ||
                                            tier in current.availableTiersOverride
                                        val chipEnabled = canEditForm && isAllowedByServer

                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    current.availableTiersOverride.isNotEmpty() && isAllowedByServer && tier != null -> {
                                                        KinetixPalette.WarningAmber
                                                    }

                                                    else -> MaterialTheme.colorScheme.outline
                                                },
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .semantics { selected = isSelected }
                                                .clickable(
                                                    enabled = chipEnabled,
                                                    role = Role.RadioButton,
                                                    onClick = {
                                                        selectedTierWire = tier?.wireName
                                                        viewModel.clearActionFailure()
                                                    },
                                                ),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(labelRes),
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = if (isSelected) {
                                                            FontWeight.SemiBold
                                                        } else {
                                                            FontWeight.Medium
                                                        },
                                                    ),
                                                    color = when {
                                                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                                        !isAllowedByServer -> KinetixPalette.Muted
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    },
                                                )
                                            }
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
                                Text(
                                    text = stringResource(R.string.checkout_order_summary_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )

                                cart.items.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.checkout_item_quantity_format,
                                                item.quantity,
                                                item.productTitle,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 10.dp),
                                        )
                                        Text(
                                            text = LocaleFormatter.formatMoney(
                                                amount = item.lineTotal,
                                                currencyCode = "IDR",
                                            ),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = KinetixPalette.TextSecondary,
                                        )
                                    }
                                }

                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outline,
                                )

                                val cartVoucher = cart.appliedVoucherCode?.value
                                if (cartVoucher != null && voucherInput.isBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (voucherExcluded) {
                                                stringResource(R.string.checkout_voucher_excluded_notice)
                                            } else {
                                                stringResource(
                                                    R.string.checkout_voucher_using_cart_format,
                                                    cartVoucher,
                                                )
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (voucherExcluded) {
                                                KinetixPalette.TextMuted
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp),
                                        )
                                        TextButton(
                                            enabled = canEditForm,
                                            onClick = {
                                                voucherExcluded = !voucherExcluded
                                                viewModel.clearActionFailure()
                                            },
                                        ) {
                                            Text(
                                                text = if (voucherExcluded) {
                                                    stringResource(R.string.checkout_voucher_restore_action)
                                                } else {
                                                    stringResource(R.string.checkout_voucher_remove_action)
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = voucherInput,
                                    onValueChange = { updated ->
                                        voucherInput = updated.take(NetworkPolicy.MAX_VOUCHER_CODE_LENGTH)
                                        if (voucherInput.isNotBlank()) {
                                            voucherExcluded = false
                                        }
                                        viewModel.clearActionFailure()
                                    },
                                    enabled = canEditForm,
                                    label = { Text(text = stringResource(R.string.checkout_voucher_label)) },
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.small,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Characters,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { focusManager.clearFocus() },
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outline,
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.checkout_indicative_subtotal_label),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = LocaleFormatter.formatMoney(
                                            amount = cart.subtotal,
                                            currencyCode = "IDR",
                                        ),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }

                                Text(
                                    text = stringResource(R.string.checkout_settlement_disclosure),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KinetixPalette.TextMuted,
                                )
                            }
                        }
                    }
                }

                if (cart.items.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outline,
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.checkout_indicative_subtotal_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = KinetixPalette.TextSecondary,
                                    )
                                    Text(
                                        text = LocaleFormatter.formatMoney(
                                            amount = cart.subtotal,
                                            currencyCode = "IDR",
                                        ),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }

                                Button(
                                    enabled = canSubmitNew,
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        viewModel.placeOrder(
                                            shippingAddress = shippingAddressInput,
                                            recipientName = recipientNameInput,
                                            recipientPhone = recipientPhoneInput,
                                            shippingServiceTier = selectedTier,
                                            voucherCode = effectiveVoucherOverride,
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        text = if (current.isSubmitting) {
                                            stringResource(R.string.checkout_place_order_submitting)
                                        } else {
                                            stringResource(R.string.checkout_place_order_idle)
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
