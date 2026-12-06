package com.nusadigital.museholder.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nusadigital.museholder.viewmodel.MainViewModel
import com.nusadigital.museholder.viewmodel.WorkspaceViewModel

object Routes {
    const val HOME = "home"
    const val LOGIN = "login"
    const val OPEN = "open/{accountId}"
    const val WORKSPACE = "workspace"

    fun open(accountId: Long) = "open/$accountId"
}

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val mainVm: MainViewModel = viewModel()
    val workspaceVm: WorkspaceViewModel = viewModel()

    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            MainScreen(
                viewModel = mainVm,
                onAddAccount = { navController.navigate(Routes.LOGIN) },
                onOpenAccount = { id -> navController.navigate(Routes.open(id)) },
                onOpenWorkspace = { navController.navigate(Routes.WORKSPACE) }
            )
        }
        composable(Routes.LOGIN) {
            LoginScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.OPEN,
            arguments = listOf(navArgument("accountId") { type = NavType.LongType })
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getLong("accountId") ?: 0L
            OpenAccountScreen(
                accountId = id,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.WORKSPACE) {
            WorkspaceScreen(
                viewModel = workspaceVm,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
