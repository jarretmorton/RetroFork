package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.swordfish.lemuroid.common.AppMessages
import kotlinx.coroutines.flow.collectLatest

/**
 * Where a screen shows its [AppMessages]. Place it above whatever a clip-on pad covers.
 *
 * Collects only while the screen is in front, so a message sent by a screen that is closing waits
 * for the one behind it. A newer message replaces the one on show rather than queueing after it.
 */
@Composable
fun AppMessageHost(modifier: Modifier = Modifier) {
    val activity = LocalContext.current.findActivity() ?: return
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember { SnackbarHostState() }

    DisposableEffect(activity) {
        AppMessages.register(activity)
        onDispose { AppMessages.unregister(activity) }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            AppMessages.messages.collectLatest { state.showSnackbar(it) }
        }
    }

    SnackbarHost(hostState = state, modifier = modifier)
}
