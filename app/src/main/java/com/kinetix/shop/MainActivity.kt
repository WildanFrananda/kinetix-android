package com.kinetix.shop

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.kinetix.shop.core.config.AppConfigCheckResult
import com.kinetix.shop.core.config.AppConfigInvalid
import com.kinetix.shop.core.config.AppConfigValid
import com.kinetix.shop.services.notification.DefaultPushMessageHandler
import com.kinetix.shop.services.notification.PushMessageHandler
import com.kinetix.shop.ui.screens.config.ConfigErrorScreen
import com.kinetix.shop.ui.screens.root.AppRootScreen
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.viewmodels.root.AppRootViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var configCheckResult: AppConfigCheckResult

    @Inject
    lateinit var pushMessageHandler: PushMessageHandler

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handlePushOrderIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            KinetixTheme {
                when (val result = configCheckResult) {
                    is AppConfigInvalid -> {
                        ConfigErrorScreen(
                            reasons = result.problems,
                        )
                    }
                    is AppConfigValid -> {
                        val rootViewModel: AppRootViewModel = hiltViewModel()
                        AppRootScreen(
                            viewModel = rootViewModel,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePushOrderIntent(intent)
    }

    private fun handlePushOrderIntent(
        intent: Intent?,
    ) {
        val rawOrderId = intent?.getStringExtra(DefaultPushMessageHandler.KEY_ORDER_ID)
        pushMessageHandler.onNotificationOrderDeepLink(rawOrderId)

        val callId = intent?.getStringExtra(DefaultPushMessageHandler.KEY_CALL_ID).orEmpty().trim()
        if (callId.isNotEmpty()) {
            val wakeup = DefaultPushMessageHandler.parseIncomingCallWakeup(
                mapOf(
                    DefaultPushMessageHandler.KEY_KIND to DefaultPushMessageHandler.KIND_CALL_INCOMING,
                    DefaultPushMessageHandler.KEY_CALL_ID to callId,
                    DefaultPushMessageHandler.KEY_CONVERSATION_ID to
                        intent?.getStringExtra(DefaultPushMessageHandler.KEY_CONVERSATION_ID).orEmpty(),
                    DefaultPushMessageHandler.KEY_ORDER_NUMBER to
                        intent?.getStringExtra(DefaultPushMessageHandler.KEY_ORDER_NUMBER).orEmpty(),
                    DefaultPushMessageHandler.KEY_CALLER_PRINCIPAL_ID to
                        intent?.getStringExtra(DefaultPushMessageHandler.KEY_CALLER_PRINCIPAL_ID).orEmpty(),
                    DefaultPushMessageHandler.KEY_EXPIRES_AT_MS to
                        intent?.getStringExtra(DefaultPushMessageHandler.KEY_EXPIRES_AT_MS).orEmpty(),
                ),
            )
            pushMessageHandler.onIncomingCallDeepLink(wakeup)
        }
    }
}
