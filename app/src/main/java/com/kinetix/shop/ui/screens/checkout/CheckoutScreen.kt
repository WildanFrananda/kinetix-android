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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.kinetix.shop.ui.components.FailureMessageMapper
import com.kinetix.shop.ui.components.TurnstileChallengeDialog
import com.kinetix.shop.ui.components.ShippingTierLabel
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.checkout.CheckoutViewModel
import java.math.BigDecimal

private val CheckoutTierOptions: List<Pair<ShippingServiceTier?, Int>> = listOf(
    null to R.string.checkout_shipping_tier_auto,
    ShippingServiceTier.KINETIX_REGULAR to R.string.checkout_shipping_tier_regular,
    ShippingServiceTier.KINETIX_SAMEDAY to R.string.checkout_shipping_tier_sameday,
    ShippingServiceTier.KINETIX_INSTANT to R.string.checkout_shipping_tier_instant,
    ShippingServiceTier.KINETIX_CARGO to R.string.checkout_shipping_tier_cargo,
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CheckoutScreen(
    viewModel: CheckoutViewModel,
    onNavigateToWallet: (Long?) -> Unit,
    onViewOrder: (OrderId) -> Unit,
    onBackToCart: () -> Unit,
    onContinueShopping: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val extendedColors = LocalKinetixColors.current

    val ready = state as? CheckoutReadyUiState
    BackHandler(enabled = ready?.isSubmitting == true) {}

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
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (val current = state) {
            is CheckoutLoadingUiState -> {
                CheckoutSkeleton(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }

            is CheckoutErrorUiState -> {
                ErrorBannerBlock(
                    failure = current.failure,
                    onRetry = { viewModel.refresh() },
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(16.dp),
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
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 680.dp),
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
                val quote = current.quote
                val tierQuoteByTier = quote?.tiers?.associateBy { it.serviceTier }.orEmpty()

                PullToRefreshBox(
                    isRefreshing = current.isRefreshing,
                    onRefresh = { viewModel.refresh() },
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 680.dp)
                        .fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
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
                                    onClick = { onNavigateToWallet(current.walletShortfallRupiah) },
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
                                border = BorderStroke(1.dp, extendedColors.warning),
                                color = extendedColors.warningContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.checkout_disabled_banner),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extendedColors.warning,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                            extendedColors.success
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }

                                if (current.isWalletTopUpEnabled) {
                                    OutlinedButton(
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        onClick = { onNavigateToWallet(current.walletShortfallRupiah) },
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    border = BorderStroke(1.dp, extendedColors.warning),
                                    color = extendedColors.warningContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stringResource(R.string.cart_single_merchant_warning),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extendedColors.warning,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = current.recipientNameInput,
                                    onValueChange = { updated ->
                                        viewModel.onRecipientNameChanged(
                                            updated.take(NetworkPolicy.MAX_RECIPIENT_NAME_LENGTH),
                                        )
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
                                    value = current.recipientPhoneInput,
                                    onValueChange = { updated ->
                                        viewModel.onRecipientPhoneChanged(
                                            updated.take(NetworkPolicy.MAX_RECIPIENT_PHONE_LENGTH),
                                        )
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
                                    value = current.shippingAddressInput,
                                    onValueChange = { updated ->
                                        viewModel.onShippingAddressChanged(
                                            updated.take(NetworkPolicy.MAX_SHIPPING_ADDRESS_LENGTH),
                                        )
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

                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )

                            Column(
                                modifier = Modifier.fillMaxWidth(),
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
                                        extendedColors.warning
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CheckoutTierOptions.forEach { (tier, labelRes) ->
                                        val tierQuote = tier?.let { tierQuoteByTier[it] }
                                        val isSelected = current.selectedTier == tier
                                        val isAllowedByOverride = tier == null ||
                                            current.availableTiersOverride.isEmpty() ||
                                            tier in current.availableTiersOverride
                                        val isAllowedByQuote = tierQuote == null || tierQuote.isAvailable
                                        val isAllowed = isAllowedByOverride && isAllowedByQuote
                                        val chipEnabled = canEditForm && isAllowed

                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLow
                                            },
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    current.availableTiersOverride.isNotEmpty() && isAllowed && tier != null -> {
                                                        extendedColors.warning
                                                    }
                                                    else -> MaterialTheme.colorScheme.outlineVariant
                                                },
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .semantics { selected = isSelected }
                                                .clickable(
                                                    enabled = chipEnabled,
                                                    role = Role.RadioButton,
                                                    onClick = { viewModel.onShippingTierSelected(tier) },
                                                ),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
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
                                                        !isAllowed -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    },
                                                )
                                                if (tierQuote != null) {
                                                    val subtitle = if (!tierQuote.isAvailable) {
                                                        stringResource(R.string.checkout_quote_tier_unavailable)
                                                    } else {
                                                        val feeText = tierQuote.baseShippingFee?.let { fee ->
                                                            LocaleFormatter.formatMoney(amount = fee, currencyCode = "IDR")
                                                        }
                                                        val etaText = tierQuote.estimatedDeliveryTime
                                                        listOfNotNull(feeText, etaText).joinToString(" · ")
                                                    }
                                                    if (subtitle.isNotEmpty()) {
                                                        Text(
                                                            text = subtitle,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontFeatureSettings = "tnum",
                                                            ),
                                                            color = if (isSelected) {
                                                                MaterialTheme.colorScheme.onPrimaryContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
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
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )

                                    val cartVoucher = cart.appliedVoucherCode?.value
                                    if (cartVoucher != null && current.voucherCodeInput.isBlank()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = if (current.voucherExcluded) {
                                                    stringResource(R.string.checkout_voucher_excluded_notice)
                                                } else {
                                                    stringResource(
                                                        R.string.checkout_voucher_using_cart_format,
                                                        cartVoucher,
                                                    )
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (current.voucherExcluded) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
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
                                                    viewModel.onVoucherExcludedChanged(!current.voucherExcluded)
                                                },
                                            ) {
                                                Text(
                                                    text = if (current.voucherExcluded) {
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
                                        value = current.voucherCodeInput,
                                        onValueChange = { updated ->
                                            viewModel.onVoucherCodeChanged(
                                                updated.take(NetworkPolicy.MAX_VOUCHER_CODE_LENGTH),
                                            )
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
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )

                                    if (current.isQuoting) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.checkout_quote_loading),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            LinearProgressIndicator(
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }

                                    val quoteFailure = current.quoteFailure
                                    if (quoteFailure != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = FailureMessageMapper.resolve(quoteFailure),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extendedColors.warning,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                            )
                                            TextButton(
                                                enabled = canEditForm,
                                                onClick = { viewModel.refreshQuote() },
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.checkout_quote_refresh_action),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }

                                    if (quote != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.checkout_completed_subtotal_label),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = LocaleFormatter.formatMoney(amount = quote.subtotal, currencyCode = "IDR"),
                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }

                                        if (quote.discountAmount > BigDecimal.ZERO) {
                                            val label = if (quote.appliedVoucher != null) {
                                                "${stringResource(R.string.checkout_quote_discount_label)} (${quote.appliedVoucher.value})"
                                            } else {
                                                stringResource(R.string.checkout_quote_discount_label)
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = extendedColors.success,
                                                )
                                                Text(
                                                    text = "-${LocaleFormatter.formatMoney(amount = quote.discountAmount, currencyCode = "IDR")}",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                    color = extendedColors.success,
                                                )
                                            }
                                        }

                                        val shippingTierText = quote.selectedServiceTier?.let {
                                            ShippingTierLabel.resolve(it.wireName)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = if (shippingTierText != null) {
                                                    stringResource(R.string.checkout_completed_shipping_label_format, shippingTierText)
                                                } else {
                                                    stringResource(R.string.checkout_quote_shipping_label)
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = LocaleFormatter.formatMoney(amount = quote.finalShippingFee, currencyCode = "IDR"),
                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }

                                        if (quote.shippingDiscount > BigDecimal.ZERO) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.checkout_quote_shipping_discount_label),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = extendedColors.success,
                                                )
                                                Text(
                                                    text = "-${LocaleFormatter.formatMoney(amount = quote.shippingDiscount, currencyCode = "IDR")}",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                    color = extendedColors.success,
                                                )
                                            }
                                        }

                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.checkout_quote_final_total_label),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = LocaleFormatter.formatMoney(
                                                    amount = quote.finalTotal,
                                                    currencyCode = "IDR",
                                                ),
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }

                                        val wallet = current.wallet
                                        val isSufficient = current.isWalletSufficientForQuote
                                        if (wallet != null && isSufficient != null) {
                                            if (isSufficient) {
                                                Text(
                                                    text = stringResource(R.string.checkout_quote_wallet_sufficient),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = extendedColors.success,
                                                )
                                            } else {
                                                val shortfall = (quote.finalTotal - wallet.availableBalance).max(BigDecimal.ZERO)
                                                Text(
                                                    text = stringResource(
                                                        R.string.checkout_quote_wallet_insufficient_format,
                                                        LocaleFormatter.formatMoney(amount = shortfall, currencyCode = wallet.currency),
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                    } else {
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
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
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
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 680.dp)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (quote != null) {
                                            stringResource(R.string.checkout_quote_final_total_label)
                                        } else {
                                            stringResource(R.string.checkout_indicative_subtotal_label)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = LocaleFormatter.formatMoney(
                                            amount = quote?.finalTotal ?: cart.subtotal,
                                            currencyCode = "IDR",
                                        ),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Button(
                                    enabled = canSubmitNew,
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.placeOrder()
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
