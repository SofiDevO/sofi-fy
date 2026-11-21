package com.sofi.music.feature.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

object AuthDestinations {
    const val AUTH_ROUTE = "auth"
    const val HOME_ROUTE = "home"
}

@Composable
fun AuthNavGraph(
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = AuthDestinations.AUTH_ROUTE,
    ) {
        composable(AuthDestinations.AUTH_ROUTE) {
            AuthScreen(
                onConnected = {
                    navController.navigate(AuthDestinations.HOME_ROUTE) {
                        popUpTo(AuthDestinations.AUTH_ROUTE) { inclusive = true }
                    }
                },
            )
        }
        composable(AuthDestinations.HOME_ROUTE) {
            HomePlaceholder()
        }
    }
}

@Composable
private fun HomePlaceholder() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text("Connected! Welcome to sofi-fy")
    }
}
