package com.kinetix.shop.ui.screens.root

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.kinetix.shop.routes.HomeRoute
import com.kinetix.shop.routes.ProductDetailRoute
import com.kinetix.shop.routes.SearchRoute
import com.kinetix.shop.routes.SignInRoute
import com.kinetix.shop.ui.screens.catalog.HomeScreen
import com.kinetix.shop.ui.screens.catalog.ProductDetailScreen
import com.kinetix.shop.ui.screens.search.SearchScreen
import com.kinetix.shop.viewmodels.catalog.HomeCatalogViewModel
import com.kinetix.shop.viewmodels.catalog.ProductDetailViewModel
import com.kinetix.shop.viewmodels.search.SearchViewModel

object CatalogNavGraph {
    fun register(
        builder: NavGraphBuilder,
        navController: NavHostController,
        callbacks: RootNavCallbacks,
    ) {
        builder.composable<HomeRoute> {
            val homeViewModel: HomeCatalogViewModel = hiltViewModel()
            HomeScreen(
                viewModel = homeViewModel,
                onSelectProduct = { sku ->
                    navController.navigate(ProductDetailRoute(sku = sku.value))
                },
            )
        }
        builder.composable<SearchRoute> { entry ->
            val route = entry.toRoute<SearchRoute>()
            val searchViewModel: SearchViewModel = hiltViewModel()
            SearchScreen(
                initialQuery = route.initialQuery,
                viewModel = searchViewModel,
                onSelectProduct = { sku ->
                    navController.navigate(ProductDetailRoute(sku = sku.value))
                },
            )
        }
        builder.composable<ProductDetailRoute> {
            val productDetailViewModel: ProductDetailViewModel = hiltViewModel()
            ProductDetailScreen(
                viewModel = productDetailViewModel,
                isSignedIn = callbacks.isSignedInProvider(),
                onRequireSignIn = {
                    navController.navigate(SignInRoute) { launchSingleTop = true }
                },
            )
        }
    }
}
