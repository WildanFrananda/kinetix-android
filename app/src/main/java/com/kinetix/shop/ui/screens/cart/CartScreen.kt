package com.kinetix.shop.ui.screens.cart

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.pricing.DiscountType
import com.kinetix.shop.state.cart.CartErrorUiState
import com.kinetix.shop.state.cart.CartLoadedUiState
import com.kinetix.shop.state.cart.CartLoadingUiState
import com.kinetix.shop.ui.components.CartSkeleton
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.ProductImageBox
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.cart.CartViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartScreen(
    viewModel: CartViewModel,
    onProceedToCheckout: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = LocalKinetixColors.current
    var voucherInput by rememberSaveable { mutableStateOf("") }
    var voucherExpanded by rememberSaveable { mutableStateOf(false) }
    var showClearCartDialog by rememberSaveable { mutableStateOf(false) }

    val loaded = state as? CartLoadedUiState
    val decreaseDescription = stringResource(R.string.cart_decrease_quantity_accessibility)
    val increaseDescription = stringResource(R.string.cart_increase_quantity_accessibility)

    if (showClearCartDialog) {
        AlertDialog(
            onDismissRequest = { showClearCartDialog = false },
            title = { Text(text = stringResource(R.string.cart_clear_dialog_title)) },
            text = { Text(text = stringResource(R.string.cart_clear_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCartDialog = false
                        viewModel.clearCart()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.cart_clear_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearCartDialog = false },
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.cart_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (loaded != null && loaded.totalItemCount > 0) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.cart_item_count_format,
                            loaded.totalItemCount,
                            loaded.totalItemCount,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (loaded != null && loaded.cart.items.isNotEmpty()) {
                TextButton(
                    enabled = !loaded.isMutating,
                    onClick = { showClearCartDialog = true },
                ) {
                    Text(
                        text = stringResource(R.string.cart_clear_action),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = loaded?.isRefreshing == true,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 720.dp)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (val current = state) {
                    is CartLoadingUiState -> {
                        CartSkeleton()
                    }
                    is CartErrorUiState -> {
                        ErrorBannerBlock(
                            failure = current.failure,
                            onRetry = { viewModel.refresh() },
                        )
                    }
                    is CartLoadedUiState -> {
                        val cart = current.cart
                        val controlsEnabled = !current.isMutating

                        val actionFailure = current.actionFailure
                        if (actionFailure != null) {
                            ErrorBannerBlock(
                                failure = actionFailure,
                                onRetry = { viewModel.refresh() },
                            )
                        }

                        if (cart.hasMultipleMerchants()) {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, extendedColors.warning),
                                colors = CardDefaults.cardColors(
                                    containerColor = extendedColors.warningContainer,
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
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

                        if (cart.items.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 56.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.size(64.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ShoppingCart,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.cart_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = stringResource(R.string.cart_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            cart.items.forEach { item ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        ProductImageBox(
                                            imageUrl = item.imageUrl,
                                            contentDescription = item.productTitle,
                                            modifier = Modifier.size(72.dp),
                                        )

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 4.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Text(
                                                        text = item.productTitle,
                                                        style = MaterialTheme.typography.titleSmall.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val storeName = item.merchantStoreName
                                                    if (!storeName.isNullOrBlank()) {
                                                        Text(
                                                            text = storeName,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    enabled = controlsEnabled,
                                                    onClick = { viewModel.removeItem(item.productId) },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = stringResource(R.string.cart_remove_item),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }

                                            Text(
                                                text = stringResource(
                                                    R.string.cart_item_unit_price_format,
                                                    LocaleFormatter.formatMoney(
                                                        amountString = item.unitPrice.toPlainString(),
                                                        currencyCode = "IDR",
                                                    ),
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Surface(
                                                    shape = MaterialTheme.shapes.small,
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        IconButton(
                                                            enabled = controlsEnabled,
                                                            onClick = {
                                                                viewModel.updateItemQuantity(
                                                                    sku = item.productId,
                                                                    quantity = item.quantity - 1,
                                                                )
                                                            },
                                                            modifier = Modifier
                                                                .size(48.dp)
                                                                .semantics { contentDescription = decreaseDescription },
                                                        ) {
                                                            Text(
                                                                text = "-",
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                            )
                                                        }
                                                        Text(
                                                            text = item.quantity.toString(),
                                                            style = MaterialTheme.typography.labelLarge.copy(
                                                                fontWeight = FontWeight.SemiBold,
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(horizontal = 8.dp),
                                                        )
                                                        IconButton(
                                                            enabled = controlsEnabled && item.quantity < 999,
                                                            onClick = {
                                                                viewModel.updateItemQuantity(
                                                                    sku = item.productId,
                                                                    quantity = item.quantity + 1,
                                                                )
                                                            },
                                                            modifier = Modifier
                                                                .size(48.dp)
                                                                .semantics { contentDescription = increaseDescription },
                                                        ) {
                                                            Text(
                                                                text = "+",
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                            )
                                                        }
                                                    }
                                                }

                                                Text(
                                                    text = LocaleFormatter.formatMoney(
                                                        amountString = item.lineTotal.toPlainString(),
                                                        currencyCode = "IDR",
                                                    ),
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontWeight = FontWeight.Bold,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val appliedCode = cart.appliedVoucherCode
                            if (appliedCode != null) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.cart_voucher_applied_format,
                                                    appliedCode.value,
                                                ),
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                            TextButton(
                                                enabled = controlsEnabled,
                                                onClick = { viewModel.removeVoucher() },
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.cart_voucher_remove),
                                                    color = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }

                                        val terms = current.voucherTerms
                                        if (terms != null) {
                                            val benefitText = when (terms.discountType) {
                                                DiscountType.PERCENTAGE -> stringResource(
                                                    R.string.cart_voucher_terms_percentage,
                                                    terms.value.stripTrailingZeros().toPlainString(),
                                                    LocaleFormatter.formatMoney(
                                                        amountString = terms.minSpend.toPlainString(),
                                                        currencyCode = "IDR",
                                                    ),
                                                )
                                                DiscountType.FIXED -> stringResource(
                                                    R.string.cart_voucher_terms_fixed,
                                                    LocaleFormatter.formatMoney(
                                                        amountString = terms.value.toPlainString(),
                                                        currencyCode = "IDR",
                                                    ),
                                                    LocaleFormatter.formatMoney(
                                                        amountString = terms.minSpend.toPlainString(),
                                                        currencyCode = "IDR",
                                                    ),
                                                )
                                                DiscountType.UNKNOWN -> null
                                            }
                                            if (benefitText != null) {
                                                Text(
                                                    text = benefitText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                )
                                            }
                                        }

                                        if (current.voucherPreviewRejected) {
                                            Text(
                                                text = stringResource(R.string.cart_voucher_preview_not_applicable),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extendedColors.warning,
                                            )
                                        } else if (current.voucherPreviewAccepted) {
                                            Text(
                                                text = stringResource(R.string.cart_voucher_preview_caveat),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            } else {
                                val showVoucherField = voucherExpanded || voucherInput.isNotEmpty() || current.voucherPreviewRejected
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { voucherExpanded = !showVoucherField }
                                                .padding(horizontal = 14.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.cart_voucher_toggle),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Icon(
                                                imageVector = if (showVoucherField) {
                                                    Icons.Filled.KeyboardArrowUp
                                                } else {
                                                    Icons.Filled.KeyboardArrowDown
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }

                                        AnimatedVisibility(visible = showVoucherField) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                OutlinedTextField(
                                                    value = voucherInput,
                                                    onValueChange = { voucherInput = it },
                                                    enabled = controlsEnabled,
                                                    label = { Text(text = stringResource(R.string.cart_voucher_field_label)) },
                                                    singleLine = true,
                                                    shape = MaterialTheme.shapes.small,
                                                    keyboardOptions = KeyboardOptions(
                                                        capitalization = KeyboardCapitalization.Characters,
                                                        autoCorrectEnabled = false,
                                                        imeAction = ImeAction.Done,
                                                    ),
                                                    keyboardActions = KeyboardActions(
                                                        onDone = {
                                                            if (controlsEnabled) {
                                                                viewModel.applyVoucher(voucherInput)
                                                            }
                                                        },
                                                    ),
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Button(
                                                    shape = MaterialTheme.shapes.small,
                                                    enabled = controlsEnabled,
                                                    onClick = { viewModel.applyVoucher(voucherInput) },
                                                    modifier = Modifier
                                                        .padding(top = 6.dp)
                                                        .height(54.dp),
                                                ) {
                                                    Text(text = stringResource(R.string.cart_voucher_apply))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        if (loaded != null && loaded.cart.items.isNotEmpty()) {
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
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.cart_subtotal_indication_label),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.cart_subtotal_indication_note),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = LocaleFormatter.formatMoney(
                                    amountString = loaded.cart.subtotal.toPlainString(),
                                    currencyCode = "IDR",
                                ),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Button(
                            enabled = !loaded.isMutating && !loaded.cart.hasMultipleMerchants(),
                            shape = MaterialTheme.shapes.small,
                            onClick = onProceedToCheckout,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                                .height(48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.cart_proceed_to_checkout),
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
