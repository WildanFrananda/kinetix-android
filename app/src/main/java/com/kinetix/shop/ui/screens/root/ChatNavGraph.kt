package com.kinetix.shop.ui.screens.root

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.kinetix.shop.models.auth.SessionRestoring
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionSignedOut
import com.kinetix.shop.models.auth.SessionUnreadable
import com.kinetix.shop.routes.ChatInboxRoute
import com.kinetix.shop.routes.ChatThreadRoute
import com.kinetix.shop.routes.VoiceCallRoute
import com.kinetix.shop.ui.components.ChatInboxSkeleton
import com.kinetix.shop.ui.components.ChatThreadSkeleton
import com.kinetix.shop.ui.screens.call.VoiceCallScreen
import com.kinetix.shop.ui.screens.chat.ChatInboxScreen
import com.kinetix.shop.ui.screens.chat.ChatThreadScreen
import com.kinetix.shop.viewmodels.call.VoiceCallViewModel
import com.kinetix.shop.viewmodels.chat.ChatInboxViewModel
import com.kinetix.shop.viewmodels.chat.ChatThreadViewModel

object ChatNavGraph {
    fun register(
        builder: NavGraphBuilder,
        navController: NavHostController,
        callbacks: RootNavCallbacks,
    ) {
        builder.composable<ChatInboxRoute> {
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> ChatInboxSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = { callbacks.onRequireSignInForTarget("chat_inbox") },
                )
                is SessionSignedIn -> {
                    val inboxViewModel: ChatInboxViewModel = hiltViewModel()
                    val lifecycleOwner = LocalLifecycleOwner.current
                    DisposableEffect(lifecycleOwner, inboxViewModel) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_START -> inboxViewModel.onScreenStarted()
                                Lifecycle.Event.ON_STOP -> inboxViewModel.onScreenStopped()
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            inboxViewModel.onScreenStopped()
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }
                    ChatInboxScreen(
                        viewModel = inboxViewModel,
                        onSelectConversation = { conversation ->
                            callbacks.onNavigateToChatThread(
                                conversation.id.value,
                                conversation.counterpart.value,
                                conversation.orderNumber?.value,
                                "PARTICIPANT",
                                conversation.counterpartOnline,
                            )
                        },
                    )
                }
                is SessionSignedOut -> Unit
            }
        }

        builder.composable<ChatThreadRoute> { entry ->
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> ChatThreadSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = {
                        val route = entry.toRoute<ChatThreadRoute>()
                        val encoded = listOf(
                            route.conversationId,
                            route.counterpartPrincipalId,
                            route.orderNumber.orEmpty(),
                            route.counterpartRole,
                        ).joinToString("|")
                        callbacks.onRequireSignInForTarget("chat_thread:$encoded")
                    },
                )
                is SessionSignedIn -> {
                    val threadViewModel: ChatThreadViewModel = hiltViewModel()
                    val lifecycleOwner = LocalLifecycleOwner.current
                    DisposableEffect(lifecycleOwner, threadViewModel) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_START -> threadViewModel.onScreenStarted()
                                Lifecycle.Event.ON_STOP -> threadViewModel.onScreenStopped()
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            threadViewModel.onScreenStopped()
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }
                    ChatThreadScreen(
                        viewModel = threadViewModel,
                        onStartVoiceCall = { convId, counterpart, orderNumber, role ->
                            callbacks.onNavigateToVoiceCall(
                                convId,
                                "",
                                counterpart,
                                orderNumber,
                                role,
                                false,
                            )
                        },
                    )
                }
                is SessionSignedOut -> Unit
            }
        }

        builder.composable<VoiceCallRoute> { entry ->
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> ChatThreadSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = {
                        val route = entry.toRoute<VoiceCallRoute>()
                        val encoded = listOf(
                            route.conversationId,
                            route.callId,
                            route.counterpartPrincipalId,
                            route.orderNumber,
                            route.counterpartRole,
                            route.isIncoming.toString(),
                        ).joinToString("|")
                        callbacks.onRequireSignInForTarget("voice_call:$encoded")
                    },
                )
                is SessionSignedIn -> {
                    val callViewModel: VoiceCallViewModel = hiltViewModel()
                    val lifecycleOwner = LocalLifecycleOwner.current
                    DisposableEffect(lifecycleOwner, callViewModel) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_START -> callViewModel.onScreenStarted()
                                Lifecycle.Event.ON_STOP -> callViewModel.onScreenStopped()
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            callViewModel.onScreenStopped()
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }
                    VoiceCallScreen(
                        viewModel = callViewModel,
                        onCloseScreen = { navController.popBackStack() },
                    )
                }
                is SessionSignedOut -> Unit
            }
        }
    }
}
