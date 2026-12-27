package com.kinetix.shop.ui.components

import android.webkit.JavascriptInterface

class TurnstileJsBridge(
    private val onTokenReceived: (String) -> Unit,
    private val onChallengeFailed: () -> Unit,
) {
    @JavascriptInterface
    fun onToken(token: String) {
        val clean = token.trim()
        if (clean.isNotEmpty()) {
            onTokenReceived(clean)
        }
    }

    @JavascriptInterface
    fun onError(code: String) {
        onChallengeFailed()
    }
}
