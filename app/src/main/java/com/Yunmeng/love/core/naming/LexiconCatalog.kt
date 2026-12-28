package com.Yunmeng.love.core.naming

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 一个可编辑的分类。
 *
 * - [parent] 为空表示一级分类；非空表示挂在某一级下的子分类。
 * - 容器分类（如「地名」）自身没有词库，只有子分类。
 */
@Serializable
data class LexiconCategory(
    val id: String,
    val title: String,
    val parent: String? = null,
    val prefixes: List<String> = emptyList(),
    val suffixes: List<String> = emptyList(),
)

/** 分类表的读写与默认值。 */
object LexiconCatalog {

    /** 词库编辑用的临时作品标题，书架里要过滤掉。 */
    const val DRAFT_NOVEL_TITLE = "词库草稿"


    private val json = Json { ignoreUnknownKeys = true }

    /** 容器分类的标题，供面板显示一级名。 */
    val CONTAINER_TITLES = mapOf("place" to "地名")

    /**
     * 默认分类表，顺序即面板与编辑器的显示顺序。
     *
     * 词库内容先用内置的前后缀填满，用户在编辑器里改的就是这份内容。
     */
    fun defaults(): List<LexiconCategory> {
        val list = mutableListOf<LexiconCategory>()

        // 人物按风格拆成子分类，风格选哪个就是哪个分类，词库也各自独立
        list += LexiconCategory(id = "character", title = "人物")
        for ((id, title, style) in listOf(
            Triple("character_medieval", "中世纪", NameStyle.Medieval),
            Triple("character_near_modern", "近现代", NameStyle.NearModern),
            Triple("character_japanese", "日式", NameStyle.Japanese),
        )) {
            val pool = NameGenerator.builtinCharacterPool(style)
            list += LexiconCategory(
                id = id,
                title = title,
                parent = "character",
                prefixes = pool.second,
                suffixes = pool.third,
            )
        }

        list += LexiconCategory(id = "place", title = "地名")
        for (kind in PlaceKind.entries) {
            val pool = EntityNameGenerator.builtinPool(NameCategory.Place, kind)
            list += LexiconCategory(
                id = "place_${kind.key}",
                title = kind.defaultTitle(),
                parent = "place",
                prefixes = pool.first,
                suffixes = pool.second,
            )
        }

        list += LexiconCategory(
            id = "realm",
            title = "境界",
            prefixes = EntityNameGenerator.builtinPool(NameCategory.Realm, PlaceKind.Location).first,
        )

        for ((id, title, category) in listOf(
            Triple("medicine", "药品", NameCategory.Medicine),
            Triple("herb", "药材", NameCategory.Herb),
            Triple("material", "材料", NameCategory.Material),
            Triple("equipment", "装备", NameCategory.Equipment),
        )) {
            val pool = EntityNameGenerator.builtinPool(category, PlaceKind.Location)
            list += LexiconCategory(
                id = id,
                title = title,
                prefixes = pool.first,
                suffixes = pool.second,
            )
        }
        return list
    }

    fun encode(categories: List<LexiconCategory>): String =
        json.encodeToString(categories)

    fun decode(raw: String?): List<LexiconCategory> {
        if (raw.isNullOrBlank()) return defaults()
        return runCatching { json.decodeFromString<List<LexiconCategory>>(raw) }
            .getOrElse { defaults() }
    }

    private fun PlaceKind.defaultTitle(): String = when (this) {
        PlaceKind.Location -> "地点"
        PlaceKind.Scene -> "场景"
        PlaceKind.Dungeon -> "副本"
        PlaceKind.Faction -> "势力"
        PlaceKind.Skill -> "技能"
        PlaceKind.Aura -> "光环"
        PlaceKind.Monster -> "魔物"
    }
}

/** 面板一级分类的展示项。 */
data class TopCategory(
    val id: String,
    val title: String,
    val children: List<LexiconCategory>,
) {
    val isContainer: Boolean get() = children.isNotEmpty()
}

/** 把分类表整理成一级视图：容器带子分类，叶子自成一项，顺序按表内出现位置。 */
fun List<LexiconCategory>.toTopCategories(): List<TopCategory> {
    val childrenByParent = groupBy { it.parent }
    val result = mutableListOf<TopCategory>()
    val emitted = mutableSetOf<String>()
    forEach { category ->
        val parent = category.parent
        if (parent == null) {
            if (emitted.add(category.id)) {
                result += TopCategory(
                    id = category.id,
                    title = category.title,
                    children = childrenByParent[category.id].orEmpty(),
                )
            }
        } else if (emitted.add(parent)) {
            val children = childrenByParent[parent].orEmpty()
            if (children.isNotEmpty()) {
                result += TopCategory(
                    id = parent,
                    title = LexiconCatalog.CONTAINER_TITLES[parent] ?: parent,
                    children = children,
                )
            }
        }
    }
    return result
}
