package com.Yunmeng.love.feature.kakuyomu

import com.Yunmeng.love.core.kakuyomu.KakuyomuFavorite
import com.Yunmeng.love.core.kakuyomu.KakuyomuProgress

/** 收藏排列方式，与旧版一致：最近收藏 / 最近更新 / 按标题 / 最近阅读。 */
enum class KakuyomuFavoritesSort(val key: String) {
    SavedDesc("savedDesc"),
    UpdatedDesc("updatedDesc"),
    TitleAsc("titleAsc"),
    ReadDesc("readDesc"),
    ;

    companion object {
        fun fromKey(raw: String?): KakuyomuFavoritesSort =
            entries.firstOrNull { it.key == raw } ?: SavedDesc
    }
}

/** 收藏页的一行：收藏快照 + 本地进度 + 站点是否有更新。 */
data class KakuyomuFavoriteEntry(
    val favorite: KakuyomuFavorite,
    val progress: KakuyomuProgress?,
    val updatedAtMillis: Long?,
    val hasUpdate: Boolean,
)

data class KakuyomuFavoritesUiState(
    val loaded: Boolean = false,
    val refreshing: Boolean = false,
    val sort: KakuyomuFavoritesSort = KakuyomuFavoritesSort.SavedDesc,
    val onlyUpdated: Boolean = false,
    val query: String = "",
    val entries: List<KakuyomuFavoriteEntry> = emptyList(),
    val visible: List<KakuyomuFavoriteEntry> = emptyList(),
    val updateCount: Int = 0,
) {
    val total: Int get() = entries.size

    /** 收藏条数够多才值得占一行放搜索框。 */
    val showSearch: Boolean get() = total >= SEARCH_VISIBLE_THRESHOLD

    /** 搜索框收起时旧关键词不能继续生效，否则列表会莫名其妙变空。 */
    val effectiveQuery: String get() = if (showSearch) query else ""

    companion object {
        const val SEARCH_VISIBLE_THRESHOLD = 4
    }
}

/** 收藏页的一次性动作结果，交给界面弹提示条。 */
sealed interface KakuyomuFavoritesEvent {
    data class Removed(val title: String) : KakuyomuFavoritesEvent

    data class Cleared(val count: Int) : KakuyomuFavoritesEvent

    data object NoReadingHistory : KakuyomuFavoritesEvent
}

