package com.Yunmeng.love.feature.kakuyomu

import com.Yunmeng.love.core.kakuyomu.KakuyomuFavorite
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

internal fun matches(entry: KakuyomuFavoriteEntry, query: String): Boolean {
    val favorite = entry.favorite
    return favorite.title.lowercase().contains(query) ||
        favorite.authorName.lowercase().contains(query) ||
        favorite.workId.contains(query)
}


internal fun sortEntries(
    entries: List<KakuyomuFavoriteEntry>,
    sort: KakuyomuFavoritesSort,
): List<KakuyomuFavoriteEntry> = when (sort) {
    KakuyomuFavoritesSort.SavedDesc ->
        entries.sortedByDescending { it.favorite.savedAt }

    KakuyomuFavoritesSort.UpdatedDesc ->
        entries.sortedWith(
            compareBy<KakuyomuFavoriteEntry> { it.updatedAtMillis == null }
                .thenByDescending { it.updatedAtMillis ?: 0L }
                .thenByDescending { it.favorite.savedAt },
        )

    KakuyomuFavoritesSort.TitleAsc ->
        entries.sortedWith(
            compareBy<KakuyomuFavoriteEntry> { it.favorite.title.lowercase() }
                .thenByDescending { it.favorite.savedAt },
        )

    KakuyomuFavoritesSort.ReadDesc ->
        entries.sortedWith(
            compareBy<KakuyomuFavoriteEntry> { it.progress == null }
                .thenByDescending { it.progress?.readAt ?: 0L }
                .thenByDescending { it.favorite.savedAt },
        )
}

/** 列表与提示条上显示的标题，暂时就是站点原文标题（译文链路未接入）。 */
fun displayTitleOf(favorite: KakuyomuFavorite): String =
    favorite.title.trim().ifEmpty { favorite.workId }

/** 站点时间字符串转毫秒，认不出来返回 null（不影响其它字段展示）。 */
fun parseKakuyomuTimestamp(raw: String?): Long? {
    if (raw.isNullOrBlank()) return null
    val text = raw.trim()
    return runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        .recoverCatching { Instant.parse(text).toEpochMilli() }
        .recoverCatching {
            LocalDateTime.parse(text).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        .recoverCatching {
            LocalDate.parse(text.substringBefore('T')).atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli()
        }
        .getOrNull()
}
