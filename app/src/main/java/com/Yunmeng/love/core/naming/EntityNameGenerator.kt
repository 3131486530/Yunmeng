package com.Yunmeng.love.core.naming

import kotlin.random.Random

/** 命名大类。 */
enum class NameCategory(val key: String) {
    Character("character"),
    Place("place"),
    Faction("faction"),
    Skill("skill"),
    Enemy("enemy"),
    ;

    companion object {
        fun ofKey(raw: String?): NameCategory = entries.firstOrNull { it.key == raw } ?: Character
    }
}

/** 地名细分。 */
enum class PlaceKind(val key: String) {
    Location("location"),
    Scene("scene"),
    Dungeon("dungeon"),
    ;

    companion object {
        fun ofKey(raw: String?): PlaceKind = entries.firstOrNull { it.key == raw } ?: Location
    }
}

/** 势力细分。 */
enum class FactionKind(val key: String) {
    Gang("gang"),
    Escort("escort"),
    Gym("gym"),
    Family("family"),
    Government("government"),
    Sect("sect"),
    Order("order"),
    HolyLand("holy_land"),
    ;

    companion object {
        fun ofKey(raw: String?): FactionKind = entries.firstOrNull { it.key == raw } ?: Gang
    }
}

/** 技能细分。 */
enum class SkillKind(val key: String) {
    Passive("passive"),
    Active("active"),
    ;

    companion object {
        fun ofKey(raw: String?): SkillKind = entries.firstOrNull { it.key == raw } ?: Active
    }
}

/** 敌人细分。 */
enum class EnemyKind(val key: String) {
    Monster("monster"),
    Demon("demon"),
    Weird("weird"),
    ;

    companion object {
        fun ofKey(raw: String?): EnemyKind = entries.firstOrNull { it.key == raw } ?: Monster
    }
}

/**
 * 地名、势力、技能、敌人的命名生成。
 *
 * 全部用「前缀 + 后缀」组合，词库分开维护，扩充时只改这里。
 */
object EntityNameGenerator {

    private val PLACE_PREFIX = listOf(
        "青云", "落霞", "幽泉", "碧落", "苍梧", "赤霄", "玄冰", "紫霄", "白鹿", "翠微",
        "望月", "听风", "断魂", "寒山", "暮云", "晓星", "烟雨", "流沙", "古道", "碧水",
        "雁回", "龙门", "凤鸣", "虎跳", "桃花", "杏花", "柳溪", "石桥", "枫林", "竹海",
        "雪原", "黑水", "青石", "金沙", "玉泉", "天池", "云梦", "浮屠", "长生", "归墟",
    )

    /** 地名按细分给不同后缀：地点是地理实体，场景是能走进去的地方，副本是能刷的地方。 */
    private val PLACE_SUFFIX: Map<PlaceKind, List<String>> = mapOf(
        PlaceKind.Location to listOf(
            "城", "镇", "村", "寨", "谷", "峰", "岭", "崖", "河", "湖",
            "海", "江", "溪", "原", "关", "渡", "平原", "森林", "群岛",
        ),
        PlaceKind.Scene to listOf(
            "客栈", "酒馆", "集市", "书院", "祠堂", "废墟", "长街", "深巷", "码头",
            "牢狱", "演武场", "药铺", "茶馆", "赌坊", "驿站", "钟楼", "广场",
        ),
        PlaceKind.Dungeon to listOf(
            "秘境", "洞窟", "试炼场", "古墓", "禁地", "遗迹", "幻境", "塔", "深渊",
            "地宫", "迷阵", "秘窟", "战场遗迹",
        ),
    )

    private val FACTION_PREFIX = listOf(
        "铁血", "青锋", "长歌", "天机", "九幽", "碧落", "寒江", "落雁", "白鹿", "赤霞",
        "玄铁", "紫电", "惊雷", "残阳", "孤星", "断水", "飞雪", "卧龙", "伏虎", "听雨",
        "踏云", "斩月", "醉仙", "问天", "凌霄", "磐石", "沧海", "孤舟", "墨羽", "金乌",
    )

    private val FACTION_SUFFIX: Map<FactionKind, List<String>> = mapOf(
        FactionKind.Gang to listOf("帮", "会", "盟", "堂"),
        FactionKind.Escort to listOf("镖局", "镖行", "镖号"),
        FactionKind.Gym to listOf("武馆", "拳馆", "演武堂"),
        FactionKind.Family to listOf("家", "世家", "府"),
        FactionKind.Government to listOf("府衙", "巡检司", "镇抚司", "提刑司"),
        FactionKind.Sect to listOf("派", "门", "教"),
        FactionKind.Order to listOf("宗", "殿", "阁"),
        FactionKind.HolyLand to listOf("圣地", "禁地", "秘境"),
    )

    private val SKILL_PREFIX = listOf(
        "太玄", "九霄", "裂空", "焚天", "寒冰", "紫雷", "回风", "落英", "断岳", "沉渊",
        "无相", "般若", "混元", "紫府", "青莲", "破军", "流云", "惊鸿", "碎星", "归元",
        "踏雪", "摘星", "揽月", "听涛", "斩龙", "逐日", "冰心", "赤炎", "骸骨", "血河",
    )

    private val SKILL_SUFFIX: Map<SkillKind, List<String>> = mapOf(
        SkillKind.Passive to listOf("诀", "经", "体", "心法", "真意", "神通", "秘录"),
        SkillKind.Active to listOf("掌", "拳", "腿法", "指", "剑法", "刀法", "枪法", "身法", "步法", "爪"),
    )

    private val ENEMY_PREFIX = listOf(
        "黑鳞", "赤目", "腐骨", "血口", "幽影", "青面", "九头", "双翼", "无面", "白骨",
        "食尸", "裂齿", "残魂", "夜行", "沉沦", "灰烬", "寂静", "低语", "深渊", "空壳",
        "碎镜", "长眠", "枯井", "旧宅", "荒祠",
    )

    private val ENEMY_SUFFIX: Map<EnemyKind, List<String>> = mapOf(
        EnemyKind.Monster to listOf("兽", "蛛", "蛇", "狼", "虎", "蝎", "蟒", "虫", "猿", "鸦"),
        EnemyKind.Demon to listOf("妖", "妖王", "魔", "鬼将", "邪祟", "魍魉"),
        EnemyKind.Weird to listOf("诡", "怨", "魇", "影", "咒", "童", "新娘", "回声"),
    )

    /**
     * 生成一批名字。
     *
     * @param category 大类；人物走 [NameGenerator]，其余走这里的词库
     */
    fun generate(
        category: NameCategory,
        count: Int,
        exclude: Set<String> = emptySet(),
        place: PlaceKind = PlaceKind.Location,
        faction: FactionKind = FactionKind.Gang,
        skill: SkillKind = SkillKind.Active,
        enemy: EnemyKind = EnemyKind.Monster,
        random: Random = Random.Default,
    ): List<String> {
        if (count <= 0) return emptyList()
        val (prefixes, suffixes) = when (category) {
            NameCategory.Place -> PLACE_PREFIX to PLACE_SUFFIX.getValue(place)
            NameCategory.Faction -> FACTION_PREFIX to FACTION_SUFFIX.getValue(faction)
            NameCategory.Skill -> SKILL_PREFIX to SKILL_SUFFIX.getValue(skill)
            NameCategory.Enemy -> ENEMY_PREFIX to ENEMY_SUFFIX.getValue(enemy)
            NameCategory.Character -> return emptyList()
        }
        val picked = LinkedHashSet<String>()
        var attempts = 0
        val limit = count * 40
        while (picked.size < count && attempts < limit) {
            attempts++
            val name = prefixes[random.nextInt(prefixes.size)] + suffixes[random.nextInt(suffixes.size)]
            if (name in exclude || picked.contains(name)) continue
            picked.add(name)
        }
        return picked.toList()
    }
}