package com.kinetix.shop.ui.screens.root

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.ui.theme.KinetixTheme

@Composable
fun SessionUnreadableBlock(
    onSignInAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.session_unreadable_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            shape = MaterialTheme.shapes.small,
            onClick = onSignInAgain,
        ) {
            Text(text = stringResource(R.string.session_unreadable_sign_in_action))
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun SessionUnreadableBlockPreview() {
    KinetixTheme {
        SessionUnreadableBlock(onSignInAgain = {})
    }
}
