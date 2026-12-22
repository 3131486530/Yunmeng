package com.Yunmeng.love.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.Yunmeng.love.feature.bookshelf.BookshelfScreen
import com.Yunmeng.love.feature.reader.ReaderScreen
import com.Yunmeng.love.feature.reader.ReadingScreen
import com.Yunmeng.love.feature.settings.SettingsScreen
import com.Yunmeng.love.feature.workspace.WorkspaceScreen
import com.Yunmeng.love.ui.navigation.Routes
import com.Yunmeng.love.ui.navigation.TopLevelDestination

@Composable
fun YunmengApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentRoute?.substringBefore('/') == destination.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = null,
                            )
                        },
                        label = { Text(text = stringResource(destination.labelResId)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.BOOKSHELF,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.BOOKSHELF) {
                BookshelfScreen(
                    onOpenNovel = { novelId -> navController.navigate(Routes.reader(novelId)) },
                )
            }
            composable(Routes.WORKSPACE) {
                WorkspaceScreen(
                    onGoBookshelf = {
                        navController.navigate(Routes.BOOKSHELF) {
                            launchSingleTop = true
                        }
                    },
                    onGoReader = {
                        navController.navigate(Routes.READER) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(Routes.READER) {
                ReaderScreen(
                    onOpenNovel = { novelId -> navController.navigate(Routes.reader(novelId)) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen()
            }
            composable(
                route = Routes.READER_ROUTE,
                arguments = listOf(navArgument("novelId") { type = NavType.LongType }),
            ) { entry ->
                val novelId = entry.arguments?.getLong("novelId") ?: 0L
                ReadingScreen(
                    novelId = novelId,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}