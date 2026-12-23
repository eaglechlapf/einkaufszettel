package de.einkaufszettel.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }

@Composable
fun AppRoot(vm: AppViewModel) {
    val auth by vm.auth.collectAsStateWithLifecycle()
    val stack by vm.stack.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        Box(Modifier.fillMaxSize()) {
            when (val a = auth) {
                AuthState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is AuthState.LoggedOut -> LoginScreen(vm, a.serverUrl)
                is AuthState.LoggedIn -> {
                    BackHandler(enabled = stack.size > 1) { vm.back() }
                    val screen = stack.last()
                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = {
                            val forward = targetState !is Screen.Lists
                            if (forward) (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut()
                            else fadeIn() togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
                        },
                        label = "screen",
                    ) { s ->
                        when (s) {
                            Screen.Lists -> ListsScreen(vm, a.user)
                            is Screen.ListDetail -> ListScreen(vm, s.listId, a.user)
                            Screen.Invitations -> InvitationsScreen(vm, a.user)
                            Screen.Account -> AccountScreen(vm, a.user)
                        }
                    }
                }
            }
            LocalNetworkPrompt(vm)
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}
