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
import com.Yunmeng.love.feature.editor.EditorScreen
import com.Yunmeng.love.feature.reader.ReaderScreen
import com.Yunmeng.love.feature.search.SearchScreen
import com.Yunmeng.love.feature.reader.ReadingScreen
import com.Yunmeng.love.feature.settings.SettingsScreen
import com.Yunmeng.love.feature.workspace.WorkspaceScreen
import com.Yunmeng.love.feature.workspace.WriterScreen
import com.Yunmeng.love.ui.navigation.Routes
import com.Yunmeng.love.ui.navigation.TopLevelDestination

@Composable
fun YunmengApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentBaseRoute = currentRoute?.substringBefore('/')
    val showBottomBar = TopLevelDestination.entries.any { it.route == currentBaseRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentBaseRoute == destination.route,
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
                                Icon(imageVector = destination.icon, contentDescription = null)
                            },
                            label = {
                                Text(text = stringResource(destination.labelResId))
                            },
                        )
                    }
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
                    onSearch = { navController.navigate(Routes.SEARCH) },
                )
            }
            composable(Routes.SEARCH) {
                SearchScreen(
                    onBack = { navController.popBackStack() },
                    onOpenChapter = { novelId, chapterId ->
                        navController.navigate(Routes.editor(novelId = novelId, chapterId = chapterId))
                    },
                )
            }
            composable(Routes.WORKSPACE) {
                WorkspaceScreen(onOpenNovel = { novelId -> navController.navigate(Routes.writer(novelId)) })
            }
            composable(Routes.READER) {
                ReaderScreen(onOpenNovel = { novelId -> navController.navigate(Routes.reader(novelId)) })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen()
            }
            composable(
                route = Routes.READER_ROUTE,
                arguments = listOf(navArgument("novelId") { type = NavType.LongType }),
            ) { entry ->
                ReadingScreen(
                    novelId = entry.arguments?.getLong("novelId") ?: 0L,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = Routes.WRITER_ROUTE,
                arguments = listOf(navArgument("novelId") { type = NavType.LongType }),
            ) { entry ->
                WriterScreen(
                    novelId = entry.arguments?.getLong("novelId") ?: 0L,
                    onBack = { navController.popBackStack() },
                    onOpenChapter = { chapterId ->
                        navController.navigate(
                            Routes.editor(
                                novelId = entry.arguments?.getLong("novelId") ?: 0L,
                                chapterId = chapterId,
                            ),
                        )
                    },
                )
            }
            composable(
                route = Routes.EDITOR_ROUTE,
                arguments = listOf(
                    navArgument("novelId") { type = NavType.LongType },
                    navArgument("chapterId") { type = NavType.LongType },
                ),
            ) { entry ->
                EditorScreen(
                    novelId = entry.arguments?.getLong("novelId") ?: 0L,
                    chapterId = entry.arguments?.getLong("chapterId") ?: 0L,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}