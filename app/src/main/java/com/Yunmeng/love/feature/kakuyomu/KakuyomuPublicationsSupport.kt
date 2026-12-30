package com.Yunmeng.love.feature.kakuyomu

import com.Yunmeng.love.core.kakuyomu.KakuyomuPublication

/** 翻页偶尔会把上一页末尾再给一次，按 slug 去重免得同一本书出现两回。 */
internal fun mergePublications(
    current: List<KakuyomuPublication>,
    next: List<KakuyomuPublication>,
): List<KakuyomuPublication> {
    if (next.isEmpty()) return current
    val seen = current.mapTo(mutableSetOf()) { it.slug }
    val added = next.filter { seen.add(it.slug) }
    return current + added
}
