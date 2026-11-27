package com.famlink.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.famlink.AppContainer
import com.famlink.ui.screens.AddFamilyScreen
import com.famlink.ui.screens.ContactScreen
import com.famlink.ui.screens.ConversationScreen
import com.famlink.ui.screens.HomeScreen
import com.famlink.ui.screens.ProfileScreen
import kotlinx.coroutines.flow.MutableStateFlow

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val PROFILE = "profile"
    const val ADD = "add?scan={scan}"
    const val CHAT = "chat/{uid}"
    const val CONTACT = "contact/{uid}"
    fun add(scan: Boolean = false) = "add?scan=$scan"
    fun chat(uid: String) = "chat/$uid"
    fun contact(uid: String) = "contact/$uid"
}

@Composable
fun FamNavHost(container: AppContainer, openChat: MutableStateFlow<String?>) {
    val nav = rememberNavController()
    val start = remember { if (container.isOnboarded) Routes.HOME else Routes.ONBOARDING }

    // Tapped a notification -> jump into that conversation.
    LaunchedEffect(Unit) {
        openChat.collect { uid ->
            if (uid != null && container.isOnboarded) {
                nav.navigate(Routes.chat(uid)) { launchSingleTop = true }
                openChat.value = null
            }
        }
    }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.ONBOARDING) {
            ProfileScreen(container, firstRun = true, onDone = {
                nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        composable(Routes.PROFILE) {
            ProfileScreen(container, firstRun = false, onDone = { nav.popBackStack() })
        }
        composable(Routes.HOME) {
            HomeScreen(
                container,
                openChat = { nav.navigate(Routes.chat(it)) },
                openContact = { nav.navigate(Routes.contact(it)) },
                addFamily = { scan -> nav.navigate(Routes.add(scan)) },
                editProfile = { nav.navigate(Routes.PROFILE) },
            )
        }
        composable(
            Routes.ADD,
            arguments = listOf(navArgument("scan") { type = NavType.BoolType; defaultValue = false }),
        ) { entry ->
            AddFamilyScreen(
                container,
                startOnScan = entry.arguments?.getBoolean("scan") ?: false,
                onClose = { nav.popBackStack() },
                openChat = { uid -> nav.navigate(Routes.chat(uid)) { popUpTo(Routes.HOME) } },
            )
        }
        composable(Routes.CHAT) { entry ->
            val uid = entry.arguments?.getString("uid").orEmpty()
            ConversationScreen(
                container, uid,
                onBack = { nav.popBackStack() },
                openContact = { nav.navigate(Routes.contact(uid)) },
            )
        }
        composable(Routes.CONTACT) { entry ->
            val uid = entry.arguments?.getString("uid").orEmpty()
            ContactScreen(
                container, uid,
                onBack = { nav.popBackStack() },
                onRemoved = { nav.popBackStack(Routes.HOME, inclusive = false) },
            )
        }
    }
}
