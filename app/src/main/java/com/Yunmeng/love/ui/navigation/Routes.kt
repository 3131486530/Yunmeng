package com.Yunmeng.love.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.ui.graphics.vector.ImageVector
import com.Yunmeng.love.R

object Routes {
    const val BOOKSHELF = "bookshelf"
    const val WORKSPACE = "workspace"
    const val READER = "reader"
    const val SETTINGS = "settings"
    const val SEARCH = "search"

    const val READER_ROUTE = "reader/{novelId}"
    fun reader(novelId: Long) = "reader/$novelId"

    const val WRITER_ROUTE = "writer/{novelId}"
    fun writer(novelId: Long) = "writer/$novelId"

    const val EDITOR_ROUTE = "editor/{novelId}/{chapterId}"
    fun editor(novelId: Long, chapterId: Long) = "editor/$novelId/$chapterId"
}

enum class TopLevelDestination(
    val route: String,
    val icon: ImageVector,
    val labelResId: Int,
) {
    Bookshelf(Routes.BOOKSHELF, Icons.Filled.AutoStories, R.string.nav_bookshelf),
    Workspace(Routes.WORKSPACE, Icons.Filled.EditNote, R.string.nav_workspace),
    Reader(Routes.READER, Icons.Filled.MenuBook, R.string.nav_reader),
    Settings(Routes.SETTINGS, Icons.Filled.Settings, R.string.nav_settings),
}