package com.kinetix.shop.ui.screens.root

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.ui.theme.KinetixTheme

@Composable
fun AppRootNavigationChrome(
    isRail: Boolean,
    isSignedIn: Boolean,
    isOnHome: Boolean,
    isOnSearch: Boolean,
    isOnCart: Boolean,
    isOnProfile: Boolean,
    onSelectHome: () -> Unit,
    onSelectSearch: () -> Unit,
    onSelectCart: () -> Unit,
    onSelectProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profileLabel = if (isSignedIn) {
        stringResource(R.string.nav_profile)
    } else {
        stringResource(R.string.nav_sign_in)
    }

    if (isRail) {
        val railItemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = modifier.fillMaxHeight(),
        ) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surface,
                windowInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Start),
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                NavigationRailItem(
                    selected = isOnHome,
                    colors = railItemColors,
                    onClick = onSelectHome,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_home),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
                NavigationRailItem(
                    selected = isOnSearch,
                    colors = railItemColors,
                    onClick = onSelectSearch,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_search),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
                NavigationRailItem(
                    selected = isOnCart,
                    colors = railItemColors,
                    onClick = onSelectCart,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.ShoppingCart,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_cart),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
                NavigationRailItem(
                    selected = isOnProfile,
                    colors = railItemColors,
                    onClick = onSelectProfile,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = profileLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
            VerticalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    } else {
        val barItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier = modifier.fillMaxWidth(),
        ) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                NavigationBarItem(
                    selected = isOnHome,
                    colors = barItemColors,
                    onClick = onSelectHome,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_home),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
                NavigationBarItem(
                    selected = isOnSearch,
                    colors = barItemColors,
                    onClick = onSelectSearch,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_search),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
                NavigationBarItem(
                    selected = isOnCart,
                    colors = barItemColors,
                    onClick = onSelectCart,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.ShoppingCart,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.nav_cart),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
                NavigationBarItem(
                    selected = isOnProfile,
                    colors = barItemColors,
                    onClick = onSelectProfile,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                        )
                    },
                    label = {
                        Text(
                            text = profileLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun AppRootNavigationBarPreview() {
    KinetixTheme {
        AppRootNavigationChrome(
            isRail = false,
            isSignedIn = true,
            isOnHome = true,
            isOnSearch = false,
            isOnCart = false,
            isOnProfile = false,
            onSelectHome = {},
            onSelectSearch = {},
            onSelectCart = {},
            onSelectProfile = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210, heightDp = 360)
@Composable
private fun AppRootNavigationRailPreview() {
    KinetixTheme {
        AppRootNavigationChrome(
            isRail = true,
            isSignedIn = true,
            isOnHome = true,
            isOnSearch = false,
            isOnCart = false,
            isOnProfile = false,
            onSelectHome = {},
            onSelectSearch = {},
            onSelectCart = {},
            onSelectProfile = {},
        )
    }
}
