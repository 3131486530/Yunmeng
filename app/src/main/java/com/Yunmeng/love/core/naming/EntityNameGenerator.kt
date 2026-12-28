package com.Yunmeng.love.core.naming

import kotlin.random.Random

/** 游戏素材大类。 */
enum class NameCategory(val key: String) {
    Character("character"),
    Place("place"),
    Enemy("enemy"),
    Warrior("warrior"),
    Gym("gym"),
    Medicine("medicine"),
    Herb("herb"),
    Material("material"),
    Equipment("equipment"),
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
    Faction("faction"),
    ActiveSkill("active_skill"),
    PassiveSkill("passive_skill"),
    ;

    companion object {
        fun ofKey(raw: String?): PlaceKind = entries.firstOrNull { it.key == raw } ?: Location
    }
}

/** 敌人细分。 */
enum class EnemyKind(val key: String) {
    GameMonster("game_monster"),
    EvilSpirit("evil_spirit"),
    ;

    companion object {
        fun ofKey(raw: String?): EnemyKind = entries.firstOrNull { it.key == raw } ?: GameMonster
    }
}

/** 武者细分。 */
enum class WarriorKind(val key: String) {
    Realm("realm"),
    External("external"),
    Internal("internal"),
    Movement("movement"),
    Combat("combat"),
    Saber("saber"),
    Sword("sword"),
    Spear("spear"),
    Staff("staff"),
    Hammer("hammer"),
    Whip("whip"),
    Hidden("hidden"),
    Palm("palm"),
    Fist("fist"),
    Leg("leg"),
    ;

    companion object {
        fun ofKey(raw: String?): WarriorKind = entries.firstOrNull { it.key == raw } ?: Realm
    }
}

/**
 * 游戏素材命名。
 *
 * 统一用「前缀 + 后缀」组合；境界这类本身是完整词的走固定池。
 */
object EntityNameGenerator {

    private val PREFIX = listOf(
        "青云", "落霞", "幽泉", "碧落", "苍梧", "赤霄", "玄冰", "紫霄", "白鹿", "翠微",
        "望月", "听风", "断魂", "寒山", "暮云", "晓星", "烟雨", "流沙", "古道", "碧水",
        "雁回", "龙门", "凤鸣", "虎跳", "桃花", "杏花", "柳溪", "石桥", "枫林", "竹海",
        "雪原", "黑水", "青石", "金沙", "玉泉", "天池", "云梦", "浮屠", "长生", "归墟",
    )

    private val MARTIAL_PREFIX = listOf(
        "太玄", "九霄", "裂空", "焚天", "寒冰", "紫雷", "回风", "落英", "断岳", "沉渊",
        "无相", "般若", "混元", "青莲", "破军", "流云", "惊鸿", "碎星", "归元", "踏雪",
        "摘星", "揽月", "听涛", "斩龙", "逐日", "冰心", "赤炎", "血河", "裂山", "奔雷",
    )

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
        PlaceKind.Faction to listOf("帮", "会", "盟", "派", "门", "宗", "殿", "阁", "教", "堂"),
        PlaceKind.ActiveSkill to listOf(
            "掌", "拳", "腿法", "指", "剑法", "刀法", "枪法", "身法", "步法", "爪",
        ),
        PlaceKind.PassiveSkill to listOf("诀", "经", "体", "心法", "真意", "神通", "秘录"),
    )

    private val ENEMY_SUFFIX: Map<EnemyKind, List<String>> = mapOf(
        EnemyKind.GameMonster to listOf(
            "兽", "蛛", "蛇", "狼", "虎", "蝎", "蟒", "虫", "猿", "鸦", "熊", "蜥",
        ),
        EnemyKind.EvilSpirit to listOf(
            "诡", "怨", "魇", "影", "咒", "鬼将", "邪祟", "魍魉", "阴魂", "童灵",
        ),
    )

    /** 境界是完整词，不拆前后缀。 */
    private val WARRIOR_REALM = listOf(
        "淬体境", "开脉境", "凝血境", "先天境", "宗师境", "大宗师境",
        "化罡境", "凝神境", "返虚境", "归元境", "通玄境", "渡劫境",
        "炼骨境", "洗髓境", "易筋境", "筑基境", "金丹境", "元婴境",
    )

    private val WARRIOR_SUFFIX: Map<WarriorKind, List<String>> = mapOf(
        WarriorKind.External to listOf("铁布衫", "金钟罩", "横练功", "铁骨功", "铜皮功", "罗汉体"),
        WarriorKind.Internal to listOf("心法", "真经", "内功", "真气诀", "内景图", "息法"),
        WarriorKind.Movement to listOf("身法", "步法", "轻功", "游身步", "踏虚步", "闪身法"),
        WarriorKind.Combat to listOf("拳法", "掌法", "指法", "打法", "格斗术", "擒拿手"),
        WarriorKind.Saber to listOf("刀法", "刀诀", "斩法", "刀势"),
        WarriorKind.Sword to listOf("剑法", "剑诀", "剑意", "剑势"),
        WarriorKind.Spear to listOf("枪法", "枪诀", "枪势"),
        WarriorKind.Staff to listOf("棍法", "棍诀", "棍势"),
        WarriorKind.Hammer to listOf("锤法", "锤诀", "锤势"),
        WarriorKind.Whip to listOf("鞭法", "鞭诀", "软鞭术"),
        WarriorKind.Hidden to listOf("飞针", "袖箭", "飞镖", "暗器术", "梅花针"),
        WarriorKind.Palm to listOf("掌法", "掌诀", "绵掌", "劈空掌"),
        WarriorKind.Fist to listOf("拳法", "拳诀", "崩拳", "通臂拳"),
        WarriorKind.Leg to listOf("腿法", "腿诀", "鞭腿", "扫腿"),
    )

    private val GYM_SUFFIX = listOf("武馆", "拳馆", "道场", "演武堂", "武社", "镖武堂")

    private val MEDICINE_SUFFIX = listOf("丹", "散", "丸", "膏", "液", "汤", "露")

    private val HERB_SUFFIX = listOf("草", "参", "花", "根", "果", "芝", "藤", "叶", "菌")

    private val MATERIAL_SUFFIX = listOf("铁", "晶", "石", "骨", "皮", "丝", "木", "砂", "玉")

    private val EQUIPMENT_SUFFIX = listOf("剑", "刀", "枪", "铠", "甲", "靴", "护腕", "腰带", "弓")

    private val GYM_PREFIX = listOf(
        "威远", "镇岳", "振武", "鸿飞", "磐石", "长风", "破云", "铁鹰", "雄风", "青锋",
        "定海", "镇南", "靖武", "龙腾", "虎啸", "精武", "尚武", "弘武",
    )

    private val ITEM_PREFIX = listOf(
        "回气", "破障", "养元", "凝血", "清心", "玄元", "九转", "百草", "赤阳", "冰心",
        "龙涎", "紫芝", "千年", "五行", "聚灵", "固本", "洗髓", "续命", "九幽", "赤霞",
        "天罡", "玄铁", "金乌", "月华", "寒玉", "火浣", "沉水", "紫檀", "白虹", "青纹",
    )

    /**
     * 生成一批素材名。
     *
     * @param category 大类；人物走 [NameGenerator]
     */
    fun generate(
        category: NameCategory,
        count: Int,
        exclude: Set<String> = emptySet(),
        place: PlaceKind = PlaceKind.Location,
        enemy: EnemyKind = EnemyKind.GameMonster,
        warrior: WarriorKind = WarriorKind.Realm,
        random: Random = Random.Default,
    ): List<String> {
        if (count <= 0) return emptyList()

        if (category == NameCategory.Warrior && warrior == WarriorKind.Realm) {
            return pickFrom(WARRIOR_REALM, count, exclude, random)
        }

        val (prefixes, suffixes) = when (category) {
            NameCategory.Place -> PREFIX to PLACE_SUFFIX.getValue(place)
            NameCategory.Enemy -> PREFIX to ENEMY_SUFFIX.getValue(enemy)
            NameCategory.Warrior -> MARTIAL_PREFIX to WARRIOR_SUFFIX.getValue(warrior)
            NameCategory.Gym -> GYM_PREFIX to GYM_SUFFIX
            NameCategory.Medicine -> ITEM_PREFIX to MEDICINE_SUFFIX
            NameCategory.Herb -> ITEM_PREFIX to HERB_SUFFIX
            NameCategory.Material -> ITEM_PREFIX to MATERIAL_SUFFIX
            NameCategory.Equipment -> ITEM_PREFIX to EQUIPMENT_SUFFIX
            NameCategory.Character -> return emptyList()
        }
        return pickCombined(prefixes, suffixes, count, exclude, random)
    }

    private fun pickFrom(
        pool: List<String>,
        count: Int,
        exclude: Set<String>,
        random: Random,
    ): List<String> {
        val picked = LinkedHashSet<String>()
        var attempts = 0
        val limit = count * 40
        while (picked.size < count && attempts < limit) {
            attempts++
            val name = pool[random.nextInt(pool.size)]
            if (name in exclude || picked.contains(name)) continue
            picked.add(name)
        }
        return picked.toList()
    }

    private fun pickCombined(
        prefixes: List<String>,
        suffixes: List<String>,
        count: Int,
        exclude: Set<String>,
        random: Random,
    ): List<String> {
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