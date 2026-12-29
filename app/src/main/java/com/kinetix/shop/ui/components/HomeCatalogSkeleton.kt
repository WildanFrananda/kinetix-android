package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.ui.theme.KinetixTheme

private val HomeSkeletonChipWidths = listOf(64.dp, 92.dp, 84.dp, 76.dp)

@Composable
fun HomeCatalogSkeleton(
    modifier: Modifier = Modifier,
) {
    val loadingLabel = stringResource(R.string.catalog_loading_accessibility)
    SkeletonPulseScope(
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = loadingLabel },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                HomeSkeletonChipWidths.forEach { chipWidth ->
                    SkeletonBox(
                        modifier = Modifier
                            .width(chipWidth)
                            .height(32.dp),
                        shape = MaterialTheme.shapes.small,
                    )
                }
            }
            Spacer(
                modifier = Modifier.height(12.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 164.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                userScrollEnabled = false,
                modifier = Modifier.fillMaxSize(),
            ) {
                items(6) {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                        ) {
                            SkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            SkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.45f)
                                    .height(10.dp),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            SkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.7f)
                                    .height(14.dp),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            SkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.55f)
                                    .height(16.dp),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.4f)
                                    .height(10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun HomeCatalogSkeletonPreview() {
    KinetixTheme {
        HomeCatalogSkeleton(modifier = Modifier.padding(16.dp))
    }
}
